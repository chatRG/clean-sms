package com.cleanersms

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.cleanersms.ui.newmessage.NewMessageScreen
import com.cleanersms.ui.newmessage.smsCounter
import com.cleanersms.ui.theme.CleanSmsTheme
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class NewMessageActivity : AppCompatActivity() {
    private val snackbarHostState = SnackbarHostState()
    private var allContacts by mutableStateOf<List<ContactSuggestion>>(emptyList())
    private var contactsLoadJob: Job? = null
    private val selectedRecipients = mutableStateListOf<ContactSuggestion>()
    private var recipientQuery by mutableStateOf("")
    private var messageText by mutableStateOf("")
    private var availableSims by mutableStateOf<List<SubscriptionInfo>>(emptyList())
    private var selectedSimIndex by mutableIntStateOf(0)
    private var sending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()

        loadContacts()
        setupSimSelector()
        recipientQuery = savedInstanceState?.getString(STATE_RECIPIENT_QUERY).orEmpty()
        messageText = savedInstanceState?.getString(STATE_MESSAGE).orEmpty()
        handleIncomingIntent(restoreBody = savedInstanceState == null)

        setContent {
            // Derived from the contacts/query/selection state instead of re-filtering on every keystroke.
            val suggestions by remember { derivedStateOf { filterContacts(recipientQuery) } }
            CleanSmsTheme {
                Box(Modifier.fillMaxSize()) {
                    NewMessageScreen(
                        recipients = selectedRecipients,
                        recipientQuery = recipientQuery,
                        message = messageText,
                        suggestions = suggestions,
                        counter = smsCounter(messageText),
                        selectedSimNumber = availableSims.getOrNull(selectedSimIndex)?.simSlotIndex?.plus(1),
                        showSimSelector = availableSims.size > 1,
                        onBack = ::finish,
                        onRecipientQueryChange = { recipientQuery = it },
                        onRecipientSelected = ::onContactSelected,
                        onRecipientRemoved = { selectedRecipients.remove(it) },
                        onRemoveLastRecipient = {
                            if (recipientQuery.isEmpty() && selectedRecipients.isNotEmpty()) {
                                selectedRecipients.removeAt(selectedRecipients.lastIndex)
                                true
                            } else {
                                false
                            }
                        },
                        onMessageChange = { messageText = it },
                        onSimToggle = {
                            selectedSimIndex = (selectedSimIndex + 1) % availableSims.size
                            availableSims.getOrNull(selectedSimIndex)?.let { SimSlots.announceSwitch(this@NewMessageActivity, it) }
                        },
                        onSend = ::sendMessage,
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(start = Spacing.Lg, end = Spacing.Lg, bottom = SNACKBAR_BOTTOM_CLEARANCE),
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_RECIPIENT_QUERY, recipientQuery)
        outState.putString(STATE_MESSAGE, messageText)
        super.onSaveInstanceState(outState)
    }

    private fun handleIncomingIntent(restoreBody: Boolean) {
        if (restoreBody) intent?.getStringExtra(EXTRA_SMS_BODY)?.takeIf(String::isNotBlank)?.let { messageText = it }
        intent?.data?.let { uri ->
            if (uri.scheme?.startsWith("sms") != true && uri.scheme?.startsWith("mms") != true) return

            val schemeSpecificPart = uri.schemeSpecificPart
            val phoneNumber = schemeSpecificPart.substringBefore('?').trim()
            val body = schemeSpecificPart.substringAfter('?', "")
                .takeIf(String::isNotEmpty)
                ?.let { parseQueryParameter(it, "body") }

            if (phoneNumber.isNotEmpty()) {
                // Show the number at once; a saved contact's name replaces it when the lookup finishes.
                val raw = ContactSuggestion(-1L, phoneNumber, phoneNumber, null, null, isRawNumber = true)
                if (selectedRecipients.none { it.phoneNumber == phoneNumber }) selectedRecipients.add(raw)
                lifecycleScope.launch {
                    val contact = findContactByPhoneNumber(phoneNumber) ?: return@launch
                    val index = selectedRecipients.indexOfFirst { it.phoneNumber == phoneNumber }
                    if (index >= 0) selectedRecipients[index] = contact else selectedRecipients.add(contact)
                }
            }
            if (restoreBody && !body.isNullOrBlank()) messageText = body
        }
    }

    private fun parseQueryParameter(queryString: String, paramName: String): String? {
        queryString.split('&').forEach { param ->
            val parts = param.split('=', limit = 2)
            if (parts.size == 2 && parts[0] == paramName) return Uri.decode(parts[1])
        }
        return null
    }

    private suspend fun findContactByPhoneNumber(phoneNumber: String): ContactSuggestion? {
        contactsLoadJob?.join() // wait for the address book read without blocking the main thread
        val normalizedInput = normalizeNumber(phoneNumber)
        allContacts.firstOrNull { normalizeNumber(it.phoneNumber) == normalizedInput }?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                )
                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    "${ContactsContract.CommonDataKinds.Phone.NUMBER} = ?",
                    arrayOf(phoneNumber),
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                        val name = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val number = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val photo = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                        val lookup = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                        return@withContext ContactSuggestion(
                            contactId = if (id >= 0) cursor.getLong(id) else -1L,
                            name = if (name >= 0) cursor.getString(name) ?: phoneNumber else phoneNumber,
                            phoneNumber = if (number >= 0) cursor.getString(number) ?: phoneNumber else phoneNumber,
                            photoUri = if (photo >= 0) cursor.getString(photo) else null,
                            lookupKey = if (lookup >= 0) cursor.getString(lookup) else null,
                        )
                    }
                }
            } catch (_: SecurityException) {
                // A raw number is still usable when contacts permission is unavailable.
            }
            null
        }
    }

    private fun setupSimSelector() {
        availableSims = SimSlots.activeSims(this)
        selectedSimIndex = SimSlots.defaultIndex(availableSims)
    }

    private fun loadContacts() {
        // Reading the phone's address book can take a while on a big contact list: keep it off the main
        // thread and let the suggestion list follow the state when it lands.
        contactsLoadJob = lifecycleScope.launch {
            allContacts = withContext(Dispatchers.IO) { readContacts() }
        }
    }

    private fun readContacts(): List<ContactSuggestion> {
        val contacts = mutableListOf<ContactSuggestion>()
        val seen = HashSet<String>()

        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            )
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
            )?.use { cursor ->
                val id = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val name = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val number = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photo = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val lookup = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)

                while (cursor.moveToNext()) {
                    val contactName = if (name >= 0) cursor.getString(name) else null
                    val rawNumber = if (number >= 0) cursor.getString(number) else null
                    if (contactName != null && rawNumber != null) {
                        val contactId = if (id >= 0) cursor.getLong(id) else 0L
                        if (seen.add("$contactId:${normalizeNumber(rawNumber)}")) {
                            contacts += ContactSuggestion(
                                contactId = contactId,
                                name = contactName,
                                phoneNumber = rawNumber.trim(),
                                photoUri = if (photo >= 0) cursor.getString(photo) else null,
                                lookupKey = if (lookup >= 0) cursor.getString(lookup) else null,
                            )
                        }
                    }
                }
            }
        } catch (_: SecurityException) {
            // Raw-number entry remains available without contacts permission.
        }
        return contacts
    }

    private fun filterContacts(query: String): List<ContactSuggestion> {
        if (query.isBlank()) return emptyList()

        val filtered = allContacts.filter { contact ->
            (contact.name.contains(query, ignoreCase = true) || contact.phoneNumber.contains(query)) &&
                selectedRecipients.none { it.phoneNumber == contact.phoneNumber }
        }.toMutableList()
        if (isPotentialPhoneNumber(query) && filtered.none { it.phoneNumber == query }) {
            filtered += ContactSuggestion(-1L, query, query, null, null, isRawNumber = true)
        }
        return filtered
    }

    private fun onContactSelected(contact: ContactSuggestion) {
        if (selectedRecipients.none { it.phoneNumber == contact.phoneNumber }) selectedRecipients.add(contact)
        recipientQuery = ""
    }

    private fun sendMessage() {
        if (selectedRecipients.isEmpty()) return
        val body = messageText.trim()
        if (body.isBlank() || sending) return
        sending = true

        // ponytail: synchronous on purpose — the body goes to the SMS provider before anything else can
        // happen, and an async send could outlive a rotation and leave the text in place for a duplicate send.
        try {
            val subscriptionId = availableSims.getOrNull(selectedSimIndex)?.subscriptionId
            selectedRecipients.forEach { recipient ->
                SmsSender.send(this, recipient.phoneNumber, body, subscriptionId)
            }

            val simNumber = availableSims.getOrNull(selectedSimIndex)?.takeIf { availableSims.size > 1 }?.simSlotIndex?.plus(1)
            val single = selectedRecipients.size == 1
            val message = when {
                simNumber == null -> getString(if (single) R.string.toast_message_sent else R.string.toast_messages_sent)
                else -> getString(if (single) R.string.toast_message_sent_via_sim else R.string.toast_messages_sent_via_sim, simNumber)
            }
            // Clearing the body keeps a second tap from sending again while the confirmation is up
            messageText = ""
            lifecycleScope.launch {
                withTimeoutOrNull(SEND_CONFIRMATION_MILLIS) { snackbarHostState.showSnackbar(message) }
                finish()
            }
        } catch (_: SecurityException) {
            sending = false
            showMessage(getString(R.string.toast_message_send_failed_generic))
        } catch (_: IllegalArgumentException) {
            sending = false
            showMessage(getString(R.string.toast_message_send_failed_generic))
        }
    }

    /** Failures (and anything else worth saying) ride the in-app snackbar instead of a system toast. */
    private fun showMessage(message: String) {
        lifecycleScope.launch { snackbarHostState.showSnackbar(message) }
    }

    private fun normalizeNumber(number: String) = PhoneNumberUtils.normalizeNumber(number).filter(Char::isDigit)

    private fun isPotentialPhoneNumber(input: String): Boolean {
        if (input.isBlank()) return false
        val digits = input.filter(Char::isDigit)
        return digits.length >= 5 && digits.toSet().size > 1 && input.matches(Regex("^[+()0-9 -]{5,}"))
    }

    companion object {
        /** A new message with [body] filled in, waiting for a recipient. */
        fun forwardIntent(context: Context, body: String): Intent =
            Intent(context, NewMessageActivity::class.java).putExtra(EXTRA_SMS_BODY, body)

        // The extra other SMS apps use for a prefilled body; it carries any text, unlike a URI query.
        private const val EXTRA_SMS_BODY = "sms_body"
        private const val STATE_RECIPIENT_QUERY = "recipient_query"
        private const val STATE_MESSAGE = "message"

        /** How long "Message sent" stays up before the screen closes; about a short toast. */
        private const val SEND_CONFIRMATION_MILLIS = 2_000L

        /** Clears the composer bar (the field, its counter lip and padding) so the snackbar sits above it. */
        private val SNACKBAR_BOTTOM_CLEARANCE = 96.dp
    }
}
