package com.cleanersms

import com.cleanersms.ui.useSlideTransitions
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SubscriptionInfo
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.cleanersms.classifier.SpamWarning
import com.cleanersms.classifier.SuspectedSpam
import com.cleanersms.ui.theme.CleanSmsTheme
import com.cleanersms.ui.thread.ThreadDetailScreen

class ThreadDetailActivity : AppCompatActivity() {
    private var threadId = -1L
    /** More than [threadId] only while a business's sender IDs are grouped. */
    private var threadIds = emptySet<Long>()
    private var messages by mutableStateOf<List<Message>>(emptyList())
    private var messageText by mutableStateOf("")
    private var contactName by mutableStateOf<String?>(null)
    private var brandName by mutableStateOf<String?>(null)
    private var contactAddress: String? = null
    private var contactPhotoUri by mutableStateOf<String?>(null)
    private var contactLookupUri: String? = null
    private var messageCategory = MessageCategory.UNKNOWN
    private var spamWarnings by mutableStateOf<Map<Long, SpamWarning>>(emptyMap())
    private var targetMessageId: Long? = null
    private var highlightedMessageId by mutableStateOf<Long?>(null)
    private var scrollRequest by mutableIntStateOf(0)
    private var highlightInProgress = false
    private var sending = false
    private var loadJob: Job? = null
    private val snackbarHostState = SnackbarHostState()

    private var starredIds by mutableStateOf<Set<Long>>(emptySet())
    private var senderRules by mutableStateOf<Set<SenderRule>>(emptySet())
    private var availableSims by mutableStateOf<List<SubscriptionInfo>>(emptyList())
    private var selectedSimIndex by mutableIntStateOf(0)
    private val simSlots by lazy { SimSlots.resolver(this) }

    private val observerHandler = Handler(Looper.getMainLooper())
    private var pendingObserverReload: Runnable? = null
    private val smsObserver = object : ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean) {
            pendingObserverReload?.let(observerHandler::removeCallbacks)
            pendingObserverReload = Runnable {
                if (!highlightInProgress) loadMessages()
            }.also { observerHandler.postDelayed(it, OBSERVER_DEBOUNCE_MS) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()

        threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        if (threadId == -1L) {
            finish()
            return
        }

        threadIds = setOf(threadId)
        contactName = intent.getStringExtra(EXTRA_CONTACT_NAME)
        contactAddress = intent.getStringExtra(EXTRA_CONTACT_ADDRESS)
        contactPhotoUri = intent.getStringExtra(EXTRA_CONTACT_PHOTO_URI)
        contactLookupUri = intent.getStringExtra(EXTRA_CONTACT_LOOKUP_URI)
        messageCategory = intent.getStringExtra(EXTRA_CATEGORY)?.let {
            runCatching { MessageCategory.valueOf(it) }.getOrDefault(MessageCategory.UNKNOWN)
        } ?: MessageCategory.UNKNOWN
        targetMessageId = intent.getLongExtra(EXTRA_TARGET_MESSAGE_ID, -1L).takeIf { it != -1L }
        messageText = savedInstanceState?.getString(STATE_MESSAGE).orEmpty()

        // A saved contact wins; otherwise a known sender header gets its friendly brand name
        // ("SBINBK" -> "SBI Card"), read off the main thread like the inbox does.
        if (contactName == null) {
            contactAddress?.takeIf(String::isNotBlank)?.let { address ->
                lifecycleScope.launch {
                    brandName = withContext(Dispatchers.IO) { SenderBrands.displayName(this@ThreadDetailActivity, address) }
                }
            }
        }

        setupSimSelector()
        starredIds = StarredMessages.ids(this)
        senderRules = contactAddress?.let { SenderRules.of(this, it) }.orEmpty()
        val groupName = contactAddress?.takeIf { SenderGroups.enabled(this) }?.let(SenderBrands::headerOf)
        setContent {
            CleanSmsTheme {
                Box(Modifier.fillMaxSize()) {
                    ThreadDetailScreen(
                        contactName = contactName ?: brandName,
                        contactAddress = groupName ?: contactAddress,
                        contactPhotoUri = contactPhotoUri,
                        category = messageCategory,
                        messages = messages,
                        messageText = messageText,
                        showComposer = shouldShowComposer(),
                        selectedSimNumber = availableSims.getOrNull(selectedSimIndex)?.simSlotIndex?.plus(1),
                        showSimSelector = availableSims.size > 1,
                        highlightedMessageId = highlightedMessageId,
                        scrollRequest = scrollRequest,
                        starredIds = starredIds,
                        onBack = ::finish,
                        onAvatarClick = ::openContactFromHeader,
                        onCall = ::openDialer,
                        onMessageChange = { messageText = it },
                        onSimToggle = {
                            selectedSimIndex = (selectedSimIndex + 1) % availableSims.size
                            availableSims.getOrNull(selectedSimIndex)?.let { SimSlots.announceSwitch(this@ThreadDetailActivity, it) }
                        },
                        onSend = {
                            val address = contactAddress
                            val body = messageText.trim()
                            if (address != null && body.isNotEmpty()) sendMessage(address, body)
                        },
                        onHighlightFinished = {
                            highlightInProgress = false
                            highlightedMessageId = null
                        },
                        onToggleStar = { chosen -> starredIds = StarredMessages.toggle(this@ThreadDetailActivity, *chosen.map { it.id }.toLongArray()) },
                        onReportSpam = ::reportSpam,
                        onDelete = ::deleteMessages,
                        onForward = { startActivity(NewMessageActivity.forwardIntent(this@ThreadDetailActivity, it.body)) },
                        onCopy = ::copyMessages,
                        senderRules = senderRules,
                        onSenderRule = ::setSenderRule,
                        onDeleteThread = ::deleteThread,
                        spamWarnings = spamWarnings,
                        onDismissSpam = { warning ->
                            spamWarnings = spamWarnings - warning.messageId
                            lifecycleScope.launch {
                                withContext(Dispatchers.IO) { SuspectedSpam.dismiss(this@ThreadDetailActivity, warning) }
                            }
                        },
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = 96.dp),
                    )
                }
            }
        }
        loadMessages()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_MESSAGE, messageText)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, smsObserver)
    }

    override fun onPause() {
        pendingObserverReload?.let(observerHandler::removeCallbacks)
        pendingObserverReload = null
        contentResolver.unregisterContentObserver(smsObserver)
        super.onPause()
    }

    private fun hasContactsPermission() = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED

    private fun showMessage(message: String) {
        lifecycleScope.launch { snackbarHostState.showSnackbar(message) }
    }

    private fun openContactFromHeader() {
        val address = contactAddress
        if (address.isNullOrBlank()) {
            showMessage(getString(R.string.toast_contact_not_found))
            return
        }
        if (!hasContactsPermission()) {
            showMessage(getString(R.string.toast_contact_permission_required))
            return
        }

        contactLookupUri?.let { it.toUri() }?.let {
            launchContactIntent(it)
            return
        }

        // PhoneLookup may hit the contacts provider: keep it off the main thread so the tap answers at once.
        lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) { ContactDirectory.enrich(this@ThreadDetailActivity, address) }
            info?.name?.takeIf(String::isNotBlank)?.let { contactName = it }
            info?.photoUri?.takeIf(String::isNotBlank)?.let { contactPhotoUri = it }

            val resolvedUri = info?.lookupUri?.let { it.toUri() }
            if (resolvedUri != null) {
                contactLookupUri = resolvedUri.toString()
                launchContactIntent(resolvedUri)
            } else if (messageCategory == MessageCategory.PERSONAL) {
                // Business senders (banks, services, promotions) aren't people to save, same as the inbox avatar
                openAddContactIntent(address)
            }
        }
    }

    private fun launchContactIntent(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: RuntimeException) {
            showMessage(getString(R.string.toast_contact_not_found))
        }
    }

    private fun openAddContactIntent(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        }
        try {
            startActivity(intent)
        } catch (_: RuntimeException) {
            showMessage(getString(R.string.toast_contact_not_found))
        }
    }

    private fun setSenderRule(rule: SenderRule, on: Boolean) {
        val address = contactAddress ?: return
        val senders = messages.filter { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX && it.address.isNotBlank() }.map { it.address } + address
        SenderRules.set(this, rule, senders.distinct(), on)
        senderRules = SenderRules.of(this, address)
        showMessage(getString(rule.confirmation(on)))
        if (rule == SenderRule.BLOCKED && on) finish() // the conversation has left the inbox
    }

    private fun openDialer() {
        contactAddress?.let {
            startActivity(Intent(Intent.ACTION_DIAL, "tel:$it".toUri()))
        }
    }

    private fun shouldShowComposer(): Boolean {
        if (messageCategory == MessageCategory.PERSONAL) return true
        val address = contactAddress?.trim().orEmpty()
        return address.isNotEmpty() && address.none(Char::isLetter)
    }

    /** The user confirmed the exact complaint text; it must go from the SIM that got the spam. */
    private fun reportSpam(message: Message) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            showMessage(getString(R.string.toast_sms_permission_required))
            return
        }
        val complaint = TraiReport.complaint(message.body, message.address, message.date)
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { SmsSender.send(this@ThreadDetailActivity, TraiReport.SHORT_CODE, complaint, message.subscriptionId) }
                showMessage(getString(R.string.toast_trai_report_sent))
            } catch (error: RuntimeException) {
                showMessage(getString(R.string.toast_message_send_failed, error.message.orEmpty()))
            }
        }
    }

    /** Oldest first, a blank line between messages. Android shows its own "copied" confirmation, so there's no toast. */
    private fun copyMessages(messages: List<Message>) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(getString(R.string.thread_copy), messages.joinToString("\n\n") { it.body }))
    }

    /** Moves this whole conversation to Trash, then closes the thread. */
    private fun deleteThread() {
        lifecycleScope.launch {
            val ids = threadIds
            if (ids.isEmpty()) {
                finish()
                return@launch
            }
            val deleted = withContext(Dispatchers.IO) {
                Trash.moveConversations(this@ThreadDetailActivity, listOf(ids))
            }
            showMessage(getString(if (deleted.isNotEmpty()) R.string.toast_messages_deleted else R.string.toast_messages_delete_failed))
            if (deleted.isNotEmpty()) finish()
        }
    }

    /** Needs the default SMS role; without it the provider deletes nothing and we say so. */
    private fun deleteMessages(toDelete: List<Message>) {
        val ids = toDelete.mapTo(HashSet()) { it.id }
        val before = messages
        val allMessages = toDelete.size == before.size
        // Take the bubbles off the screen now; the trash copy and provider delete run off the main thread.
        messages = before.filterNot { it.id in ids }
        lifecycleScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                // All of them is the conversation: one entry in the trash, restored in one go
                if (toDelete.size > 1 && allMessages) Trash.moveConversations(this@ThreadDetailActivity, listOf(threadIds))
                else Trash.moveMessages(this@ThreadDetailActivity, toDelete.map { it.id })
            }
            showMessage(getString(if (deleted.isNotEmpty()) R.string.toast_messages_deleted else R.string.toast_messages_delete_failed))
            if (deleted.isEmpty()) {
                messages = before // nothing was deleted: put the bubbles back
                return@launch
            }
            starredIds = starredIds - deleted
            if (allMessages && deleted.size == before.size) {
                finish()
            } else {
                // Reconcile in memory: anything the provider didn't actually remove goes back, no thread reload.
                val survivors = toDelete.filter { it.id !in deleted }
                if (survivors.isNotEmpty()) messages = (messages + survivors).sortedBy { it.date }
            }
        }
    }

    private fun setupSimSelector() {
        availableSims = SimSlots.activeSims(this)
        selectedSimIndex = SimSlots.defaultIndex(availableSims)
    }

    private fun sendMessage(address: String, body: String) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            showMessage(getString(R.string.toast_sms_permission_required))
            return
        }

        if (sending) return // a double tap must not send twice
        sending = true
        val selectedSim = availableSims.getOrNull(selectedSimIndex)
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { SmsSender.send(this@ThreadDetailActivity, address, body, selectedSim?.subscriptionId, threadId) }
                messageText = ""
                val sentViaSim = selectedSim?.takeIf { availableSims.size > 1 }
                    ?.let { getString(R.string.toast_message_sent_via_sim, it.simSlotIndex + 1) }
                showMessage(sentViaSim ?: getString(R.string.toast_message_sent))
                loadMessages()
            } catch (error: RuntimeException) {
                showMessage(getString(R.string.toast_message_send_failed, error.message.orEmpty()))
            } finally {
                sending = false
            }
        }
    }

    private fun loadMessages() {
        loadJob?.cancel() // newest load wins
        loadJob = lifecycleScope.launch {
            val loadedThread = withContext(Dispatchers.IO) {
                val ids = SenderGroups.threadIds(this@ThreadDetailActivity, threadId, contactAddress)
                val (loaded, hadUnread) = queryMessages(ids)
                // Only write when something is unread: opening an already-read thread must not touch the provider.
                if (hadUnread) ids.forEach { MarkReadReceiver.markThreadRead(this@ThreadDetailActivity, it) }
                LoadedThread(ids, loaded, SuspectedSpam.warningsFor(this@ThreadDetailActivity, loaded))
            }
            val ids = loadedThread.ids
            val loaded = loadedThread.messages
            val warnings = loadedThread.warnings
            threadIds = ids
            // The provider drops a thread with its last SMS. If this thread just lost its last one
            // (deleted here, or elsewhere while open), there's nothing left to show.
            if (loaded.isEmpty() && messages.isNotEmpty()) {
                finish()
                return@launch
            }
            // Only a new last message (or a target to jump to) scrolls; deleting older ones leaves the reader in place
            val scroll = targetMessageId != null || loaded.lastOrNull()?.id != messages.lastOrNull()?.id
            messages = loaded
            spamWarnings = warnings
            val target = targetMessageId
            if (target != null) {
                highlightedMessageId = loaded.firstOrNull { it.id == target }?.id ?: loaded.lastOrNull()?.id
                highlightInProgress = highlightedMessageId != null
                targetMessageId = null
            }
            if (scroll) scrollRequest++
        }
    }

    private data class LoadedThread(val ids: Set<Long>, val messages: List<Message>, val warnings: Map<Long, SpamWarning>)

    /** Reads the thread's messages oldest first, and whether any received one is still unread. */
    private fun queryMessages(threadIds: Set<Long>): Pair<List<Message>, Boolean> {
        val messages = mutableListOf<Message>()
        var hadUnread = false
        contentResolver.query(
            "content://sms".toUri(),
            arrayOf("_id", "thread_id", "address", "body", "date", "type", "sub_id", "status", Telephony.Sms.READ),
            "thread_id IN (${threadIds.joinToString(",")})",
            null,
            "date ASC",
        )?.use { cursor ->
            val messageId = cursor.getColumnIndex("_id")
            val thread = cursor.getColumnIndex("thread_id")
            val address = cursor.getColumnIndex("address")
            val body = cursor.getColumnIndex("body")
            val date = cursor.getColumnIndex("date")
            val type = cursor.getColumnIndex("type")
            val subId = cursor.getColumnIndex("sub_id")
            val status = cursor.getColumnIndex("status")
            val read = cursor.getColumnIndex(Telephony.Sms.READ)
            while (cursor.moveToNext()) {
                val rawSubId = if (subId >= 0) cursor.getInt(subId) else -1
                val subscriptionId = rawSubId.takeIf { it >= 0 }
                val typeValue = if (type >= 0) cursor.getInt(type) else 1
                if (typeValue == Telephony.Sms.MESSAGE_TYPE_INBOX && read >= 0 && cursor.getInt(read) == 0) hadUnread = true
                messages += Message(
                    id = if (messageId >= 0) cursor.getLong(messageId) else -1L,
                    threadId = if (thread >= 0) cursor.getLong(thread) else -1L,
                    address = if (address >= 0) cursor.getString(address).orEmpty() else "",
                    body = if (body >= 0) cursor.getString(body).orEmpty() else "",
                    date = if (date >= 0) cursor.getLong(date) else 0L,
                    type = typeValue,
                    subscriptionId = subscriptionId,
                    simSlot = subscriptionId?.let(simSlots::slotFor),
                    status = if (status >= 0) cursor.getInt(status) else -1,
                )
            }
        }
        return messages to hadUnread
    }

    companion object {
        fun intent(
            context: Context,
            threadId: Long,
            address: String,
            contactName: String?,
            photoUri: String?,
            lookupUri: String?,
            category: MessageCategory,
            targetMessageId: Long? = null,
        ): Intent = Intent(context, ThreadDetailActivity::class.java)
            .putExtra(EXTRA_THREAD_ID, threadId)
            .putExtra(EXTRA_CONTACT_ADDRESS, address)
            .putExtra(EXTRA_CONTACT_NAME, contactName)
            .putExtra(EXTRA_CONTACT_PHOTO_URI, photoUri)
            .putExtra(EXTRA_CONTACT_LOOKUP_URI, lookupUri)
            .putExtra(EXTRA_CATEGORY, category.name)
            .apply { targetMessageId?.let { putExtra(EXTRA_TARGET_MESSAGE_ID, it) } }

        private const val TAG = "ThreadDetail"
        private const val OBSERVER_DEBOUNCE_MS = 300L
        private const val STATE_MESSAGE = "message"
        private const val EXTRA_THREAD_ID = "THREAD_ID"
        private const val EXTRA_CONTACT_NAME = "CONTACT_NAME"
        private const val EXTRA_CONTACT_ADDRESS = "CONTACT_ADDRESS"
        private const val EXTRA_CONTACT_PHOTO_URI = "CONTACT_PHOTO_URI"
        private const val EXTRA_CONTACT_LOOKUP_URI = "CONTACT_LOOKUP_URI"
        private const val EXTRA_CATEGORY = "CATEGORY"
        private const val EXTRA_TARGET_MESSAGE_ID = "TARGET_MESSAGE_ID"
    }
}
