package com.praveenpuglia.cleansms

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.praveenpuglia.cleansms.ui.WithBackgroundAccessBanner
import com.praveenpuglia.cleansms.ui.blocked.BlockedItem
import com.praveenpuglia.cleansms.ui.blocked.BlockedScreen
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Blocked senders and their conversations, to read or unblock. */
class BlockedActivity : AppCompatActivity() {
    companion object {
        fun intent(context: Context): Intent = Intent(context, BlockedActivity::class.java)
    }

    private val blocked: BlockedViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        setContent {
            CleanSmsTheme {
                WithBackgroundAccessBanner {
                    Box(Modifier.fillMaxSize()) {
                        BlockedScreen(blocked.items, onOpen = ::open, onUnblock = blocked::unblock, onBack = ::finish)
                        val message = blocked.message
                        LaunchedEffect(message) {
                            val res = message ?: return@LaunchedEffect
                            snackbarHostState.showSnackbar(getString(res))
                            blocked.consumeMessage(res)
                        }
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Spacing.Lg),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        blocked.reload()
    }

    private fun open(thread: ThreadItem) = startActivity(
        ThreadDetailActivity.intent(
            this, thread.threadId, thread.nameOrAddress, thread.contactName, thread.contactPhotoUri, thread.contactLookupUri, thread.category,
        ),
    )
}

class BlockedViewModel(private val app: Application) : AndroidViewModel(app) {
    /** Null until loaded. */
    var items by mutableStateOf<List<BlockedItem>?>(null); private set

    /** A one-off string resource to show in the screen's snackbar; null once shown. */
    var message by mutableStateOf<Int?>(null); private set

    fun consumeMessage(id: Int) {
        if (message == id) message = null
    }

    fun reload() {
        viewModelScope.launch { items = withContext(Dispatchers.IO) { load() } }
    }

    fun unblock(item: BlockedItem) {
        SenderRules.set(app, SenderRule.BLOCKED, listOf(item.address), on = false)
        message = R.string.toast_sender_unblocked
        reload()
    }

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
