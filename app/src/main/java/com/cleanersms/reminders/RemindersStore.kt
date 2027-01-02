package com.cleanersms.reminders

import android.app.Application
import android.content.Context
import android.provider.Telephony
import android.util.Log
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleanersms.CategoryClassifier
import com.cleanersms.SenderBrands
import com.cleanersms.ThreadDetailActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** One important date found in a message, ready to show in the Reminders timeline. */
data class Reminder(
    val id: String,
    val kind: ReminderKind,
    val dueAt: Long,
    val title: String,
    /** Short purpose line ("Payment due", "Delivery expected" …). */
    val detail: String,
    val amountPaise: Long?,
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val messageAt: Long,
)

/**
 * Every important date in the inbox (bills, deliveries, expiries, bookings), newest rules first.
 * Reads only from the SMS provider; nothing is sent anywhere. Scans the latest messages so a reload
 * stays quick even on a full inbox.
 */
object ReminderLedger {
    private const val MAX_MESSAGES = 1500
    private const val MAX_MESSAGE_AGE_DAYS = 180L

    /** Blocking; call off the main thread. Throws SecurityException without READ_SMS. */
    fun load(
        context: Context,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Reminder> {
        val app = context.applicationContext
        val oldestMessageAt = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .minusDays(MAX_MESSAGE_AGE_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
        val found = mutableListOf<Reminder>()
        val seen = HashSet<String>()
        var rows = 0
        app.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.BODY,
            ),
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            val id = c.getColumnIndex(Telephony.Sms._ID)
            val thread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
            val address = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val date = c.getColumnIndex(Telephony.Sms.DATE)
            val body = c.getColumnIndex(Telephony.Sms.BODY)
            if (listOf(id, thread, address, date, body).any { it < 0 }) return emptyList()
            while (c.moveToNext() && rows < MAX_MESSAGES) {
                rows++
                val messageId = c.getLong(id)
                val messageAt = c.getLong(date)
                if (messageAt <= 0L || messageAt < oldestMessageAt) break // newest first: the rest are older
                val from = c.getString(address)?.trim().orEmpty()
                val text = c.getString(body).orEmpty()
                if (text.isBlank()) continue
                val parsed = ReminderParser.parse(text, messageAt, now, zone)
                if (parsed.isEmpty()) continue
                val title = SenderBrands.displayName(app, from) ?: from.ifEmpty { "Message" }
                for (item in parsed) {
                    // Repeated bill/reminder SMS for the same date collapse to the newest one
                    val key = "${item.kind}|${item.dueAt}|$from"
                    if (!seen.add(key)) continue
                    found += Reminder(
                        id = "$messageId:${item.kind.name}:${item.dueAt}",
                        kind = item.kind,
                        dueAt = item.dueAt,
                        title = title,
                        detail = item.detail,
                        amountPaise = item.amountPaise,
                        messageId = messageId,
                        threadId = c.getLong(thread),
                        address = from,
                        messageAt = messageAt,
                    )
                }
            }
        }
        return found.sortedWith(compareBy<Reminder> { it.dueAt }.thenBy { it.title.lowercase() })
    }
}

/** Done reminders are local to the phone: a set of reminder ids inside the app's private preferences. */
internal object ReminderDone {
    private const val PREFS = "reminders"
    private const val KEY_DONE = "done_ids"

    fun read(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_DONE, emptySet()).orEmpty().toSet()

    fun write(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_DONE, ids).apply()
    }
}

/** Process-wide reminders, like the inbox: survives tab switches, re-read on demand. */
object RemindersStore {
    var reminders by mutableStateOf<List<Reminder>?>(null)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var doneIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Goes up on every refresh, so the shell can bring a hidden bar back when the list reloads. */
    var reloadCount by mutableIntStateOf(0)
        private set
    private var doneLoaded = false
    private val lock = Mutex()

    suspend fun refresh(context: Context) = lock.withLock {
        reloadCount++
        val app = context.applicationContext
        if (!doneLoaded) {
            doneIds = withContext(Dispatchers.IO) { ReminderDone.read(app) }
            doneLoaded = true
        }
        try {
            reminders = withContext(Dispatchers.IO) { ReminderLedger.load(app) }
            loadFailed = false
        } catch (e: SecurityException) {
            Log.w("Reminders", "Can't read SMS for Reminders")
            loadFailed = true
        }
    }

    fun toggleDone(context: Context, id: String) {
        val next = if (id in doneIds) doneIds - id else doneIds + id
        doneIds = next
        ReminderDone.write(context.applicationContext, next)
    }
}

/** Reminders state for the Reminders tab, backed by [RemindersStore]. */
class RemindersViewModel(application: Application) : AndroidViewModel(application) {
    val reminders: List<Reminder>? get() = RemindersStore.reminders
    val doneIds: Set<String> get() = RemindersStore.doneIds
    val loadFailed: Boolean get() = RemindersStore.loadFailed
    val reloadCount: Int get() = RemindersStore.reloadCount

    fun reload() {
        viewModelScope.launch { RemindersStore.refresh(getApplication()) }
    }

    fun toggleDone(reminder: Reminder) {
        RemindersStore.toggleDone(getApplication(), reminder.id)
    }

    /** Opens the message the reminder came from, scrolled to and highlighted at that message. */
    fun openSource(reminder: Reminder, start: (Intent) -> Unit) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            start(
                withContext(Dispatchers.IO) {
                    ThreadDetailActivity.intent(
                        context = app,
                        threadId = reminder.threadId,
                        address = reminder.address,
                        contactName = null,
                        photoUri = SenderBrands.logoUri(app, reminder.address),
                        lookupUri = null,
                        category = CategoryClassifier.categorizeAddress(reminder.address),
                        targetMessageId = reminder.messageId,
                    )
                },
            )
        }
    }
}
