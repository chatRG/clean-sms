package com.cleanersms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Telephony
import android.telephony.SmsMessage
import android.text.format.DateFormat
import android.telephony.SubscriptionManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.TaskStackBuilder
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import java.io.IOException
import java.util.Date
import kotlin.math.absoluteValue
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        Log.d(TAG, "SMS_DELIVER received")

        if (!DefaultSmsHelper.isDefaultSmsApp(context)) {
            Log.d(TAG, "Not default SMS app; ignoring deliver action")
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return
        val incoming = IncomingSms.from(intent, messages) ?: return

        // Provider writes, contact lookups and bitmap decoding must not run on the main thread.
        // goAsync keeps the process alive until finish() (system limit ~10s).
        val pending = goAsync()
        val appContext = context.applicationContext
        scope.launch {
            var released = false
            try {
                // Write the row first so apps that query the provider from SMS_RECEIVED find it.
                val messageId = store(appContext, incoming)
                released = true
                // Do not call abortBroadcast(): SMS_DELIVER carries FLAG_RECEIVER_NO_ABORT, and
                // once this ordered broadcast finishes the framework re-dispatches SMS_RECEIVED
                // to other apps (Play services SMS Retriever, bank verification receivers).
                // Finishing here, before notification work, keeps that fan-out prompt.
                pending.finish()
                notifyMessage(appContext, incoming, messageId)
                // Warm the local spam-suggestion cache for the new message (off the main thread).
                if (messageId != null) {
                    com.cleanersms.classifier.SuspectedSpam.prefetch(appContext, incoming.address, incoming.body)
                }
            } finally {
                if (!released) pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SmsDeliver"
        // Top-level boundary for background delivery: log instead of crashing the process.
        private val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
                Log.e(TAG, "Delivery failed: ${e.javaClass.simpleName}")
            },
        )

        /** Stores the message and notifies. Blocking: call off the main thread. */
        internal fun deliver(context: Context, message: IncomingSms) {
            notifyMessage(context, message, store(context, message))
        }

        /** Address/body entry point, kept for callers that don't have the deliver intent extras. */
        internal fun deliver(context: Context, address: String, body: String) {
            val now = System.currentTimeMillis()
            deliver(
                context,
                IncomingSms(
                    address = address,
                    body = body,
                    date = now,
                    dateSent = now,
                    subscriptionId = null,
                    protocol = 0,
                    replyPathPresent = false,
                    serviceCenter = null,
                    subject = null,
                    errorCode = -1,
                ),
            )
        }

        private fun store(context: Context, message: IncomingSms): Long? = try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, message.address)
                put(Telephony.Sms.BODY, message.body)
                put(Telephony.Sms.DATE, message.date)
                put(Telephony.Sms.DATE_SENT, message.dateSent)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                put(Telephony.Sms.PROTOCOL, message.protocol)
                put(Telephony.Sms.REPLY_PATH_PRESENT, if (message.replyPathPresent) 1 else 0)
                put(Telephony.Sms.ERROR_CODE, message.errorCode)
                // Without this the provider falls back to the default SMS subscription, which
                // can be the other SIM on a dual-SIM phone.
                message.subscriptionId?.let { put(Telephony.Sms.SUBSCRIPTION_ID, it) }
                message.serviceCenter?.let { put(Telephony.Sms.SERVICE_CENTER, it) }
                message.subject?.let { put(Telephony.Sms.SUBJECT, it) }
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed inserting SMS: ${e.javaClass.simpleName}")
            null
        } catch (e: SQLiteException) {
            Log.e(TAG, "Failed inserting SMS: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Failed inserting SMS: ${e.javaClass.simpleName}")
            null
        }

        private fun notifyMessage(context: Context, message: IncomingSms, messageId: Long?) {
            val address = message.address
            val body = message.body
            val otpCode = CategoryClassifier.extractHighPrecisionOtp(body)
            // Set the auto-delete alarm for it, if the user opted in
            if (otpCode != null && AppSettings.getOtpAutoDeleteAfter(context).isPositive()) {
                OtpCleanupReceiver.run(context)
            }
            // Stored like any other, but only the Blocked screen shows it
            val rules = SenderRules.of(context, address)
            if (SenderRule.BLOCKED in rules) return
            // OTPs always come through, as with muted promotions: the user is likely waiting for the code
            if (SenderRule.MUTED in rules && otpCode == null) return
            val enriched = ContactDirectory.enrich(context, address)
            val threadId = findOrCreateThreadId(context, address)
            postNotification(
                context = context,
                threadId = threadId,
                messageId = messageId,
                address = address,
                title = enriched?.name ?: address,
                body = body,
                // Contact photos only. Brand logos stay out of notifications on purpose: a wrong or
                // look-alike logo could make someone trust (and share) an OTP; text makes them read.
                photoUri = enriched?.photoUri,
                lookupUri = enriched?.lookupUri,
                category = CategoryStorage.getCategoryOrCompute(context, address, threadId),
                otpCode = otpCode,
            )
        }

        private fun postNotification(
            context: Context,
            threadId: Long,
            messageId: Long?, // null if it couldn't be stored
            address: String,
            title: String,
            body: String,
            photoUri: String?,
            lookupUri: String?,
            category: MessageCategory,
            otpCode: String?,
        ) {
            val isOtp = !otpCode.isNullOrEmpty()

            // Honor the "Promotional notifications" preference. The SMS is already in
            // the provider — this only suppresses the system notification. OTP detections
            // still fire regardless of category so users never miss a code.
            if (!isOtp && category == MessageCategory.PROMOTIONAL &&
                !AppSettings.getPromoNotificationsEnabled(context)
            ) {
                return
            }

            ensureChannels(context)
            val channelId = if (isOtp) CHANNEL_OTP else CHANNEL_SMS
            val notificationId = address.hashCode()

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .addExtras(Bundle().apply { putLong(MarkReadReceiver.EXTRA_THREAD_ID, threadId) })
                .setContentIntent(createThreadDetailPendingIntent(context, threadId, address, title, photoUri, category, lookupUri))
            if (!isOtp) {
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
            }

            val markReadPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId,
                Intent(context, MarkReadReceiver::class.java)
                    .putExtra(MarkReadReceiver.EXTRA_THREAD_ID, threadId)
                    .putExtra(MarkReadReceiver.EXTRA_NOTIFICATION_ID, notificationId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val deletePendingIntent = messageId?.let { id ->
                PendingIntent.getBroadcast(
                    context,
                    id.toInt(),
                    Intent(context, DeleteMessageReceiver::class.java)
                        .putExtra(DeleteMessageReceiver.EXTRA_MESSAGE_ID, id)
                        .putExtra(MarkReadReceiver.EXTRA_NOTIFICATION_ID, notificationId),
                    // One per message, not per sender: a tap can then never delete a newer message than the one shown
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

            if (isOtp) {
                // Set high priority for OTP notifications to show as heads-up
                builder.setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    // Android adds its own "copy code" chip for detected codes; ours is already there
                    .setAllowSystemGeneratedContextualActions(false)

                val copyPendingIntent = PendingIntent.getBroadcast(
                    context,
                    (otpCode.hashCode() xor address.hashCode()).absoluteValue,
                    OtpCopyReceiver.intent(context, otpCode, notificationId, threadId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val verified = SenderBrands.brandFor(context, address) != null
                val brandLabel = SenderBrands.displayName(context, address) ?: title
                val time = "\u2022 " + DateFormat.getTimeFormat(context).format(Date())
                // No DecoratedCustomViewStyle: it wraps the layout in the system header with the
                // app icon, app name and time. The OTP card carries its own content already.
                val remoteViewsSmall = RemoteViews(context.packageName, R.layout.notification_otp).apply {
                    setTextViewText(R.id.notification_otp_text, otpCode)
                    setTextViewText(R.id.notification_sender_text, title)
                    setTextViewText(R.id.notification_subtitle, context.getString(R.string.notification_otp_for, brandLabel))
                    setTextViewText(R.id.notification_time_text, time)
                    setViewVisibility(R.id.notification_verified, if (verified) View.VISIBLE else View.GONE)
                    setOnClickPendingIntent(R.id.notification_copy_button, copyPendingIntent)
                }
                val remoteViewsBig = RemoteViews(context.packageName, R.layout.notification_otp_big).apply {
                    setTextViewText(R.id.notification_otp_text, otpCode)
                    setTextViewText(R.id.notification_sender_text, title)
                    setTextViewText(R.id.notification_subtitle, context.getString(R.string.notification_your_otp, brandLabel))
                    setTextViewText(R.id.notification_time_text, time)
                    setTextViewText(R.id.notification_body_text, body)
                    setViewVisibility(R.id.notification_verified, if (verified) View.VISIBLE else View.GONE)
                    setOnClickPendingIntent(R.id.notification_copy_button, copyPendingIntent)
                    setOnClickPendingIntent(R.id.notification_mark_read, markReadPendingIntent)
                    if (deletePendingIntent != null) {
                        setOnClickPendingIntent(R.id.notification_delete, deletePendingIntent)
                    } else {
                        setViewVisibility(R.id.notification_delete, View.GONE)
                    }
                }
                builder.setCustomContentView(remoteViewsSmall)
                    .setCustomBigContentView(remoteViewsBig)
            } else {
                builder.addAction(
                    R.drawable.ic_mark_read,
                    context.getString(R.string.notification_mark_read),
                    markReadPendingIntent,
                )
                if (deletePendingIntent != null) {
                    builder.addAction(R.drawable.ic_delete, context.getString(R.string.thread_delete), deletePendingIntent)
                }
            }
            loadBitmap(context, photoUri)?.let(builder::setLargeIcon)
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }

        private fun ensureChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_OTP) == null) {
                // HIGH importance for heads-up display
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_OTP,
                        context.getString(R.string.notification_channel_otp_name),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = context.getString(R.string.notification_channel_otp_description)
                        enableVibration(true)
                        setShowBadge(true)
                    },
                )
            }
            if (nm.getNotificationChannel(CHANNEL_SMS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_SMS,
                        context.getString(R.string.notification_channel_sms_name),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = context.getString(R.string.notification_channel_sms_description)
                    },
                )
            }
        }

        private fun createThreadDetailPendingIntent(
            context: Context,
            threadId: Long,
            address: String,
            displayName: String?,
            photoUri: String?,
            category: MessageCategory,
            lookupUri: String?,
        ): PendingIntent {
            val detailIntent = ThreadDetailActivity.intent(context, threadId, address, displayName, photoUri, lookupUri, category)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val requestCode = (threadId xor address.hashCode().toLong()).toInt()
            return TaskStackBuilder.create(context)
                .addNextIntent(Intent(context, MainActivity::class.java))
                .addNextIntent(detailIntent)
                .getPendingIntent(requestCode, flags)
                ?: PendingIntent.getActivity(context, requestCode, detailIntent, flags)
        }

        private fun findOrCreateThreadId(context: Context, address: String): Long {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("thread_id"),
                "address = ?",
                arrayOf(address),
                "date DESC LIMIT 1",
            )?.use { cursor ->
                val idx = cursor.getColumnIndex("thread_id")
                if (idx >= 0 && cursor.moveToFirst()) {
                    val threadId = cursor.getLong(idx)
                    if (threadId > 0) return threadId
                }
            }
            return Telephony.Threads.getOrCreateThreadId(context, setOf(address))
        }

        private fun loadBitmap(context: Context, uriString: String?): Bitmap? {
            if (uriString.isNullOrBlank()) return null
            return try {
                // A notification's large icon is 64dp; a contact photo can be several megapixels
                ScaledBitmaps.decode(context, uriString.toUri(), context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width))
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }

        internal const val CHANNEL_OTP = "otp_sms"
        internal const val CHANNEL_SMS = "incoming_sms"
    }
}

/**
 * Everything the SMS provider row needs, captured from the SMS_DELIVER intent before the
 * ordered broadcast is released. Mirrors what the stock SMS app persists.
 */
internal data class IncomingSms(
    val address: String,
    val body: String,
    val date: Long,
    val dateSent: Long,
    val subscriptionId: Int?,
    val protocol: Int,
    val replyPathPresent: Boolean,
    val serviceCenter: String?,
    val subject: String?,
    val errorCode: Int,
) {
    companion object {
        private const val EXTRA_LEGACY_SUBSCRIPTION = "subscription"
        private const val EXTRA_ERROR_CODE = "errorCode"
        private const val NO_ERROR_CODE = -1

        fun from(intent: Intent, messages: Array<SmsMessage>): IncomingSms? {
            val first = messages.firstOrNull() ?: return null
            val address = IncomingSmsFields.address(first.displayOriginatingAddress, first.originatingAddress)
                ?: return null
            val subscriptionId = IncomingSmsFields.subscriptionId(
                primary = intent.getIntExtra(
                    SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                ),
                legacy = intent.getIntExtra(EXTRA_LEGACY_SUBSCRIPTION, SubscriptionManager.INVALID_SUBSCRIPTION_ID),
                isValid = { SubscriptionManager.isValidSubscriptionId(it) },
            )
            return IncomingSms(
                address = address,
                body = IncomingSmsFields.body(messages.map { it.displayMessageBody ?: it.messageBody }),
                date = System.currentTimeMillis(),
                dateSent = first.timestampMillis,
                subscriptionId = subscriptionId,
                protocol = first.protocolIdentifier,
                replyPathPresent = first.isReplyPathPresent,
                serviceCenter = first.serviceCenterAddress,
                subject = first.pseudoSubject?.takeIf { it.isNotEmpty() },
                errorCode = intent.getIntExtra(EXTRA_ERROR_CODE, NO_ERROR_CODE),
            )
        }
    }
}

/** Pure field selection, kept free of Android types so it can be unit tested on the JVM. */
internal object IncomingSmsFields {
    fun address(displayOriginatingAddress: String?, originatingAddress: String?): String? =
        displayOriginatingAddress?.takeIf { it.isNotBlank() }
            ?: originatingAddress?.takeIf { it.isNotBlank() }

    fun body(parts: List<String?>): String =
        parts.joinToString(separator = "") { it.orEmpty() }.replace('\u000C', '\n')

    /**
     * The subscription that received the message: the public deliver-intent extra first, then
     * the legacy "subscription" key. Null when neither is valid, so the provider keeps its default.
     */
    fun subscriptionId(primary: Int, legacy: Int, isValid: (Int) -> Boolean): Int? = when {
        isValid(primary) -> primary
        isValid(legacy) -> legacy
        else -> null
    }
}
