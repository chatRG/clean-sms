package com.cleanersms

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleanersms.blocklist.BlockListFile
import com.cleanersms.blocklist.BlockListImport
import com.cleanersms.blocklist.BlockListImportUi
import com.cleanersms.blocklist.BlockListParser
import com.cleanersms.blocklist.FileReadFailure
import com.cleanersms.blocklist.FileReadResult
import com.cleanersms.blocklist.ImportFailure
import com.cleanersms.blocklist.ImportSource
import com.cleanersms.blocklist.ParsedBlockList
import com.cleanersms.blocklist.SystemBlockList
import com.cleanersms.blocklist.SystemListFailure
import com.cleanersms.blocklist.SystemListResult
import com.cleanersms.ui.blocked.BlockedItem
import com.cleanersms.ui.blocked.BlockedScreen
import com.cleanersms.ui.theme.CleanSmsTheme
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Blocked senders and their conversations, to read or unblock; can import a block list too. */
class BlockedActivity : AppCompatActivity() {
    companion object {
        fun intent(context: Context): Intent = Intent(context, BlockedActivity::class.java)
    }

    private val blocked: BlockedViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        setContent {
            CleanSmsTheme {
                val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) blocked.importFromFile(uri)
                }
                Box(Modifier.fillMaxSize()) {
                    BlockedScreen(
                        items = blocked.items,
                        onOpen = ::open,
                        onUnblock = blocked::unblock,
                        onBack = ::finish,
                        importState = blocked.importState,
                        onOpenImport = blocked::openImport,
                        onCloseImport = blocked::closeImport,
                        onImportFromPhone = blocked::importFromPhone,
                        onChoosePaste = blocked::choosePaste,
                        onPasteChange = blocked::updatePaste,
                        onPickFile = { filePicker.launch(arrayOf("text/*", "application/csv")) },
                        onConfirmImport = blocked::confirmImport,
                    )
                    val message = blocked.message
                    LaunchedEffect(message) {
                        val text = message ?: return@LaunchedEffect
                        snackbarHostState.showSnackbar(text)
                        blocked.consumeMessage(text)
                    }
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Spacing.Lg),
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        blocked.reloadIfNeeded()
    }

    private fun open(thread: ThreadItem) {
        blocked.markThreadOpened()
        startActivity(
            ThreadDetailActivity.intent(
                this, thread.threadId, thread.nameOrAddress, thread.contactName, thread.contactPhotoUri, thread.contactLookupUri, thread.category,
            ),
        )
    }
}

class BlockedViewModel(private val app: Application) : AndroidViewModel(app) {
    /** Null until loaded. */
    var items by mutableStateOf<List<BlockedItem>?>(null); private set

    /** The import sheet's current page; hidden until the user opens it. */
    var importState by mutableStateOf<BlockListImportUi>(BlockListImportUi.Hidden); private set

    /** A one-off line to show in the screen's snackbar; null once shown. */
    var message by mutableStateOf<String?>(null); private set

    /** Bumped whenever the sheet page changes, so a slow read never reopens a dismissed sheet. */
    private var importGeneration = 0
    private var loadJob: Job? = null
    private var importJob: Job? = null
    private var threadOpened = false

    fun consumeMessage(text: String) {
        if (message == text) message = null
    }

    /** First launch loads; returning from a conversation refreshes (read state/delete may have changed). */
    fun reloadIfNeeded() {
        if (items == null || threadOpened) {
            threadOpened = false
            reload()
        }
    }

    fun markThreadOpened() {
        threadOpened = true
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { load() }
            items = loaded
        }
    }

    fun unblock(item: BlockedItem) {
        val match = SenderRules.matcher(app)
        val key = match(item.address)
        // Row leaves the list on the tap (a grouped sender's rows all do); no full message scan needed.
        items = items?.filterNot { match(it.address) == key }
        SenderRules.set(app, SenderRule.BLOCKED, listOf(item.address), on = false)
        message = app.getString(R.string.toast_sender_unblocked)
    }

    fun openImport() {
        importGeneration++
        importState = BlockListImportUi.Options
    }

    fun closeImport() {
        importGeneration++
        importState = BlockListImportUi.Hidden
    }

    fun choosePaste() {
        importGeneration++
        importState = BlockListImportUi.Paste()
    }

    fun updatePaste(text: String) {
        val state = importState as? BlockListImportUi.Paste ?: return
        importState = state.copy(text = text, plan = planFor(BlockListParser.parse(text)))
    }

    fun importFromPhone() {
        val generation = ++importGeneration
        importState = BlockListImportUi.Review(ImportSource.PHONE, loading = true)
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) {
                when (val result = SystemBlockList.read(app)) {
                    is SystemListResult.Read -> {
                        val parsed = BlockListParser.parse(result.entries.joinToString("\n"))
                        BlockListImportUi.Review(ImportSource.PHONE, parsed = parsed, plan = planFor(parsed))
                    }
                    is SystemListResult.Failed -> BlockListImportUi.Review(ImportSource.PHONE, failure = result.reason.toFailure())
                }
            }
            if (generation == importGeneration) importState = next
        }
    }

    fun importFromFile(uri: Uri) {
        val generation = ++importGeneration
        importState = BlockListImportUi.Review(ImportSource.FILE, loading = true)
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) {
                when (val result = BlockListFile.read(app, uri)) {
                    is FileReadResult.Text -> {
                        val parsed = BlockListParser.parse(result.text)
                        BlockListImportUi.Review(ImportSource.FILE, parsed = parsed, plan = planFor(parsed))
                    }
                    is FileReadResult.Failed -> BlockListImportUi.Review(ImportSource.FILE, failure = result.reason.toFailure())
                }
            }
            if (generation == importGeneration) importState = next
        }
    }

    /** Adds only the new keys to the blocked rule; messages are never touched. */
    fun confirmImport() {
        val state = importState
        val parsed = when (state) {
            is BlockListImportUi.Paste -> BlockListParser.parse(state.text)
            is BlockListImportUi.Review -> state.parsed
            else -> null
        } ?: return
        val plan = planFor(parsed)
        if (plan.add.isNotEmpty()) SenderRules.set(app, SenderRule.BLOCKED, plan.add, on = true)
        message = summary(plan)
        importGeneration++
        importState = BlockListImportUi.Hidden
        if (plan.add.isNotEmpty()) applyImportInMemory(plan.add)
    }

    /**
     * Shows the imported senders (and any conversations found by one targeted provider query) without
     * re-scanning the whole SMS store: placeholders land immediately, then contact names and thread
     * previews fill in off-main. Provider messages are untouched; the inbox hides them on return via
     * its rule sync.
     */
    private fun applyImportInMemory(added: List<String>) {
        val current = items
        if (current == null) {
            reload()
            return
        }
        val match = SenderRules.matcher(app)
        val addedKeys = added.mapTo(HashSet(), match)
        val placeholders = added.filter { key -> current.none { match(it.address) == match(key) } }
            .map { BlockedItem(it, it, thread = null) }
        items = orderBlocked(current + placeholders)
        importJob?.cancel()
        importJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) { resolveImported(added) }
            val nowBlocked = SenderRules.senders(app, SenderRule.BLOCKED).mapTo(HashSet(), match)
            val keep = resolved.filter { match(it.address) in nowBlocked }
            val existing = items ?: return@launch
            items = orderBlocked(existing.filterNot { match(it.address) in addedKeys } + keep)
        }
    }

    /** One query for just the imported senders' addresses (newest message per thread), off-main. */
    private fun resolveImported(added: List<String>): List<BlockedItem> {
        val grouped = SenderGroups.enabled(app)
        val match = SenderRules.matcherFor(grouped)
        val wanted = added.mapTo(HashSet(), match)
        val patterns = added.flatMap { sender -> patternsFor(sender, grouped) }.distinct()
        if (patterns.isEmpty()) return emptyList()
        val threads = LinkedHashMap<Long, ThreadItem>()
        val found = HashSet<String>()
        val seen = HashSet<Long>()
        patterns.chunked(150).forEach { chunk ->
            val selection = chunk.joinToString(" OR ") { "${Telephony.Sms.ADDRESS} LIKE ?" }
            try {
                app.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY, Telephony.Sms.READ),
                    selection, chunk.toTypedArray(), "${Telephony.Sms.DATE} DESC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val threadId = c.getLong(0)
                        if (!seen.add(threadId)) continue
                        val address = c.getString(1) ?: continue
                        val key = match(address)
                        if (key !in wanted) continue
                        found += key
                        val contact = ContactDirectory.resolve(app, address)?.takeIf(ContactInfo::hasAny)
                        threads[threadId] = ThreadItem(
                            threadId, address, c.getLong(2), c.getString(3).orEmpty(),
                            contactName = contact?.name,
                            contactPhotoUri = if (contact != null) contact.photoUri else SenderBrands.logoUri(app, address),
                            contactLookupUri = contact?.lookupUri,
                            category = CategoryStorage.getCategoryOrCompute(app, address, threadId),
                            unreadCount = if (c.getInt(4) == 0) 1 else 0,
                        )
                    }
                }
            } catch (e: SecurityException) {
                Log.w("Blocked", "Can't read messages: ${e.javaClass.simpleName}")
            } catch (e: RuntimeException) {
                Log.w("Blocked", "Can't read imported messages: ${e.javaClass.simpleName}")
            }
        }
        val shown = threads.values.toList().let { if (grouped) groupBySender(it) else it }
        return shown.map { BlockedItem(it.nameOrAddress, it.displayName, it) } +
            added.filter { match(it) !in found }.distinctBy(match).sorted().map {
                BlockedItem(it, ContactDirectory.resolve(app, it)?.name ?: it, thread = null)
            }
    }

    /** SQL LIKE pattern(s) broad enough to find the rows [sender] matches, verified again in Kotlin. */
    private fun patternsFor(sender: String, grouped: Boolean): List<String> {
        if (grouped) {
            val header = SenderBrands.headerOf(sender)
            if (header != null) {
                val suffix = SenderBrands.suffixOf(sender)
                return listOf(if (suffix != null) "__-$header-$suffix" else "__-$header")
            }
        }
        if (sender.any(Char::isLetter)) return listOf(sender)
        val digits = sender.filter(Char::isDigit)
        return if (digits.length >= 7) listOf("%${digits.takeLast(10)}%") else listOf("%$digits%")
    }

    /** Conversations first (newest first), then senders without one (alphabetical), like [load]. */
    private fun orderBlocked(items: List<BlockedItem>): List<BlockedItem> =
        items.filter { it.thread != null }.sortedByDescending { it.thread!!.date } +
            items.filter { it.thread == null }.sortedBy { it.address }

    private fun planFor(parsed: ParsedBlockList): BlockListImport.Plan = BlockListImport.plan(
        parsed = parsed,
        existing = SenderRules.senders(app, SenderRule.BLOCKED),
        keyOf = SenderRules::keyFor,
        match = SenderRules.matcher(app),
    )

    private fun summary(plan: BlockListImport.Plan): String = listOf(
        app.resources.getQuantityString(R.plurals.blocklist_import_result_imported, plan.add.size, plan.add.size),
        app.getString(R.string.blocklist_import_result_already, plan.skipped),
        app.getString(R.string.blocklist_import_result_invalid, plan.invalid),
    ).joinToString(" · ")

    /** The blocked senders' conversations, newest first, then the blocked senders without any. */
    private fun load(): List<BlockedItem> {
        val senders = SenderRules.senders(app, SenderRule.BLOCKED)
        if (senders.isEmpty()) return emptyList()
        val match = SenderRules.matcher(app)
        val blocked = senders.mapTo(HashSet(), match)
        val threads = LinkedHashMap<Long, ThreadItem>()
        val found = HashSet<String>()
        try {
            app.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY, Telephony.Sms.READ),
                null, null, "${Telephony.Sms.DATE} DESC",
            )?.use { c ->
                val seen = HashSet<Long>()
                while (c.moveToNext()) {
                    val threadId = c.getLong(0)
                    if (!seen.add(threadId)) continue
                    val address = c.getString(1) ?: continue
                    val key = match(address)
                    if (key !in blocked) continue
                    found += key
                    val contact = ContactDirectory.resolve(app, address)?.takeIf(ContactInfo::hasAny)
                    threads[threadId] = ThreadItem(
                        threadId, address, c.getLong(2), c.getString(3).orEmpty(),
                        contactName = contact?.name,
                        contactPhotoUri = if (contact != null) contact.photoUri else SenderBrands.logoUri(app, address),
                        contactLookupUri = contact?.lookupUri,
                        category = CategoryStorage.getCategoryOrCompute(app, address, threadId),
                        unreadCount = if (c.getInt(4) == 0) 1 else 0,
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w("Blocked", "Can't read messages: ${e.javaClass.simpleName}")
        }
        val shown = threads.values.toList().let { if (SenderGroups.enabled(app)) groupBySender(it) else it }
        return shown.map { BlockedItem(it.nameOrAddress, it.displayName, it) } +
            senders.filter { match(it) !in found }.distinctBy(match).sorted().map { BlockedItem(it, ContactDirectory.resolve(app, it)?.name ?: it, thread = null) }
    }
}

private fun SystemListFailure.toFailure(): ImportFailure = when (this) {
    SystemListFailure.NOT_DEFAULT_SMS -> ImportFailure.NOT_DEFAULT_SMS
    SystemListFailure.PERMISSION -> ImportFailure.PERMISSION
    SystemListFailure.UNAVAILABLE -> ImportFailure.UNAVAILABLE
}

private fun FileReadFailure.toFailure(): ImportFailure = when (this) {
    FileReadFailure.UNREADABLE -> ImportFailure.FILE_UNREADABLE
    FileReadFailure.TOO_LARGE -> ImportFailure.FILE_TOO_LARGE
}
