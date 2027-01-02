package com.cleanersms

import android.app.Notification
import android.app.NotificationManager
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsDeliveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        shell("cmd role add-role-holder android.app.role.SMS ${context.packageName} 0")
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        notifications.cancelAll()
        cleanUp()
    }

    @After
    fun cleanUp() {
        AppSettings.setPromoNotificationsEnabled(context, true)
        SenderRule.entries.forEach { SenderRules.set(context, it, ADDRESSES, on = false) }
        notifications.cancelAll()
        ADDRESSES.forEach { address ->
            context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(address))
        }
    }

    @Test
    fun otpIsStoredUnreadAndPostedOnTheOtpChannel() {
        SmsDeliverReceiver.deliver(context, OTP_SENDER, "Your OTP is 482913. Do not share it.")

        assertEquals(0, storedReadFlag(OTP_SENDER, "Your OTP is 482913. Do not share it."))
        val posted = postedFor(OTP_SENDER)
        assertNotNull(posted)
        assertEquals(SmsDeliverReceiver.CHANNEL_OTP, posted!!.notification.channelId)
        assertFalse("system copy-code chip would duplicate ours", posted.notification.allowSystemGeneratedContextualActions)
    }

    @Test
    fun otpNotificationLooksLikeANormalMessageWithOnlyACopyCodeAction() {
        val body = "Your OTP is 482913. Do not share it."
        SmsDeliverReceiver.deliver(context, OTP_SENDER, body)

        val notification = postedFor(OTP_SENDER)!!.notification
        assertEquals(Notification.PRIORITY_HIGH, notification.priority)
        assertEquals(Notification.CATEGORY_MESSAGE, notification.category)
        assertEquals(OTP_SENDER, notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(body, notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(body, notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString())
        assertNull("no custom content view", notification.contentView)
        assertNull("no custom expanded view", notification.bigContentView)
        assertNull("no brand or contact icon", notification.getLargeIcon())

        val actions = notification.actions.orEmpty()
        assertEquals("only the Copy code action", 1, actions.size)
        val copy = actions.single()
        assertEquals("Copy 482913", copy.title.toString())
        assertEquals(R.drawable.ic_copy, copy.getIcon()?.resId)
        assertNull(actions.firstOrNull { it.title == context.getString(R.string.notification_mark_read) })
        assertNull(actions.firstOrNull { it.title == context.getString(R.string.thread_delete) })
    }

    @Test
    fun personalMessageIsPostedOnTheRegularChannel() {
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "See you at 7")

        assertEquals(0, storedReadFlag(PERSONAL_SENDER, "See you at 7"))
        assertEquals(SmsDeliverReceiver.CHANNEL_SMS, postedFor(PERSONAL_SENDER)?.notification?.channelId)
    }

    @Test
    fun mutedPromotionsAreStoredButNotNotifiedWhileOtpsStillAre() {
        AppSettings.setPromoNotificationsEnabled(context, false)

        SmsDeliverReceiver.deliver(context, PROMO_SENDER, "Flat 50% off this weekend only")
        assertEquals(0, storedReadFlag(PROMO_SENDER, "Flat 50% off this weekend only"))
        assertNull(postedFor(PROMO_SENDER))

        SmsDeliverReceiver.deliver(context, PROMO_SENDER, "Your OTP is 771204 for checkout")
        assertEquals(SmsDeliverReceiver.CHANNEL_OTP, postedFor(PROMO_SENDER)?.notification?.channelId)
    }

    @Test
    fun mutedSendersNotifyOnlyForOtps() {
        SenderRules.set(context, SenderRule.MUTED, listOf(PROMO_SENDER), on = true)

        SmsDeliverReceiver.deliver(context, PROMO_SENDER, "Flat 50% off this weekend only")
        assertEquals(0, storedReadFlag(PROMO_SENDER, "Flat 50% off this weekend only"))
        assertNull(postedFor(PROMO_SENDER))

        SmsDeliverReceiver.deliver(context, PROMO_SENDER, "Your OTP is 771204 for checkout")
        assertNotNull(postedFor(PROMO_SENDER))
    }

    @Test
    fun blockingASenderIdNeverNotifiesForItButItsVariantsStillDo() {
        SenderRules.set(context, SenderRule.BLOCKED, listOf(PROMO_SENDER), on = true)

        SmsDeliverReceiver.deliver(context, PROMO_SENDER, "Your OTP is 771204 for checkout")
        assertEquals("still stored", 0, storedReadFlag(PROMO_SENDER, "Your OTP is 771204 for checkout"))
        assertNull(postedFor(PROMO_SENDER))

        SmsDeliverReceiver.deliver(context, ALERT_SENDER, "Your order is out for delivery")
        assertNotNull("only the chosen sender ID is blocked", postedFor(ALERT_SENDER))
    }

    @Test
    fun notificationsNeverCarryBrandLogos() {
        AppSettings.setShowSenderLogos(context, true)
        SmsDeliverReceiver.deliver(context, BRAND_SENDER, "Your OTP is 517403 for checkout. Do not share it.")

        val posted = postedFor(BRAND_SENDER)
        assertNotNull(posted)
        assertNull("brand logo must not appear in notifications", posted!!.notification.getLargeIcon())
    }

    @Test
    fun markAsReadOnAPersonalNotificationMarksTheThreadReadAndDismissesIt() {
        // An earlier unread message from the same sender is read too: the notification stands for the thread.
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "Are you coming?")
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "See you at 7")

        val action = postedFor(PERSONAL_SENDER)!!.notification.actions.orEmpty()
            .single { it.title == context.getString(R.string.notification_mark_read) }
        action.actionIntent.send()

        val bodies = listOf("Are you coming?", "See you at 7")
        val deadline = android.os.SystemClock.uptimeMillis() + 5_000
        while (bodies.any { storedReadFlag(PERSONAL_SENDER, it) != 1 } && android.os.SystemClock.uptimeMillis() < deadline) {
            android.os.SystemClock.sleep(100)
        }
        bodies.forEach { assertEquals("$PERSONAL_SENDER: $it", 1, storedReadFlag(PERSONAL_SENDER, it)) }
        assertNull("$PERSONAL_SENDER notification still shown", notifications.activeNotifications.firstOrNull { it.id == PERSONAL_SENDER.hashCode() })
    }

    @Test
    fun deleteOnANonOtpNotificationMovesOnlyTheMessageItShowsToTrash() {
        val promo = "Flat 50% off this weekend only"
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "Are you coming?")
        val olderDelete = deleteAction(PERSONAL_SENDER)
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "See you at 7")
        SmsDeliverReceiver.deliver(context, PROMO_SENDER, promo)
        assertNotEquals("each message needs its own action", olderDelete, deleteAction(PERSONAL_SENDER))

        try {
            listOf(PERSONAL_SENDER to "See you at 7", PROMO_SENDER to promo).forEach { (address, body) ->
                deleteAction(address).send()

                assertTrue("$address notification still shown", dismissed(address))
                assertNull("$address message still there", storedReadFlag(address, body))
                assertEquals(listOf(body), trashed(address).map { it.snippet })
            }
            assertEquals("the earlier message stays, unread", 0, storedReadFlag(PERSONAL_SENDER, "Are you coming?"))
        } finally {
            Trash.deleteForever(context, ADDRESSES.flatMap(::trashed).map { it.id })
        }
    }

    private fun trashed(address: String) = Trash.entries(context).filter { it.address == address }

    private fun deleteAction(address: String): android.app.PendingIntent =
        postedFor(address)!!.notification.actions.orEmpty().single { it.title == context.getString(R.string.thread_delete) }.actionIntent

    @Test
    fun copyingTheOtpFromItsNotificationMarksTheThreadReadAndDismissesIt() {
        val body = "Your OTP is 482913. Do not share it."
        SmsDeliverReceiver.deliver(context, OTP_SENDER, body)
        val posted = postedFor(OTP_SENDER)
        assertNotNull(posted)

        val copy = posted!!.notification.actions.orEmpty()
            .single { it.title == context.getString(R.string.notification_copy_otp_code, "482913") }
        copy.actionIntent.send()

        val deadline = android.os.SystemClock.uptimeMillis() + 5_000
        while (storedReadFlag(OTP_SENDER, body) != 1 && android.os.SystemClock.uptimeMillis() < deadline) {
            android.os.SystemClock.sleep(100)
        }
        assertEquals(1, storedReadFlag(OTP_SENDER, body))
        assertTrue("notification still shown", dismissed(OTP_SENDER))
    }

    @Test
    fun readingOrDeletingInTheAppDismissesOnlyThatThreadsNotification() {
        SmsDeliverReceiver.deliver(context, PERSONAL_SENDER, "See you at 7")
        SmsDeliverReceiver.deliver(context, OTP_SENDER, "Your OTP is 482913. Do not share it.")
        assertNotNull(postedFor(PERSONAL_SENDER))
        assertNotNull(postedFor(OTP_SENDER))

        // Opening the thread in the app marks it read the same way
        MarkReadReceiver.markThreadRead(context, Telephony.Threads.getOrCreateThreadId(context, PERSONAL_SENDER))
        assertTrue("read thread still notified", dismissed(PERSONAL_SENDER))
        assertNotNull("unread thread lost its notification", postedFor(OTP_SENDER))

        context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(OTP_SENDER))
        MarkReadReceiver.dismissSettledNotifications(context)
        assertTrue("deleted thread still notified", dismissed(OTP_SENDER))
    }

    private fun storedReadFlag(address: String, body: String): Int? =
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.READ),
            "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.BODY} = ?",
            arrayOf(address, body),
            null,
        )?.use { if (it.moveToFirst()) it.getInt(0) else null }

    /** notify() is enqueued asynchronously by the system, so give a posted notification a moment to appear. */
    private fun postedFor(address: String): android.service.notification.StatusBarNotification? {
        val deadline = android.os.SystemClock.uptimeMillis() + 2_000
        while (true) {
            notifications.activeNotifications.firstOrNull { it.id == address.hashCode() }?.let { return it }
            if (android.os.SystemClock.uptimeMillis() > deadline) return null
            android.os.SystemClock.sleep(100)
        }
    }

    /** cancel() is enqueued asynchronously too. */
    private fun dismissed(address: String): Boolean {
        val deadline = android.os.SystemClock.uptimeMillis() + 2_000
        while (notifications.activeNotifications.any { it.id == address.hashCode() }) {
            if (android.os.SystemClock.uptimeMillis() > deadline) return false
            android.os.SystemClock.sleep(100)
        }
        return true
    }

    private fun shell(command: String) {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    private companion object {
        const val OTP_SENDER = "+15550100001"
        const val PERSONAL_SENDER = "+15550100002"
        const val PROMO_SENDER = "VM-TSTSAL-P"
        const val ALERT_SENDER = "VM-TSTSAL-S"
        const val BRAND_SENDER = "VK-YESBNK-T"
        val ADDRESSES = listOf(OTP_SENDER, PERSONAL_SENDER, PROMO_SENDER, ALERT_SENDER, BRAND_SENDER)
    }
}
