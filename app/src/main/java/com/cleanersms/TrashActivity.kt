package com.cleanersms

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import com.cleanersms.ui.theme.CleanSmsTheme
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.trash.OpenedTrash
import com.cleanersms.ui.trash.TrashItem
import com.cleanersms.ui.trash.TrashScreen
import com.cleanersms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Deleted messages and conversations, to restore or delete for good. */
class TrashActivity : AppCompatActivity() {
    companion object {
        fun intent(context: Context): Intent = Intent(context, TrashActivity::class.java)
    }

    private val trash: TrashViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        setContent {
            CleanSmsTheme {
                Box(Modifier.fillMaxSize()) {
                    TrashScreen(
                        items = trash.items,
                        opened = trash.opened,
                        onOpen = trash::open,
                        onClose = { trash.opened = null },
                        onBack = ::finish,
                        onRestore = trash::restore,
                        onDeleteForever = trash::deleteForever,
                    )
                    val message = trash.message
                    LaunchedEffect(message) {
                        val res = message ?: return@LaunchedEffect
                        snackbarHostState.showSnackbar(getString(res))
                        trash.consumeMessage(res)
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
        if (trash.items == null) trash.reload()
    }
}

class TrashViewModel(private val app: Application) : AndroidViewModel(app) {
    /** Null until loaded. */
    var items by mutableStateOf<List<TrashItem>?>(null); private set
    private var loadJob: Job? = null

    var opened by mutableStateOf<OpenedTrash?>(null)

    /** A one-off string resource to show in the screen's snackbar; null once shown. */
    var message by mutableStateOf<Int?>(null); private set

    fun consumeMessage(id: Int) {
        if (message == id) message = null
    }

    fun open(item: TrashItem) {
        viewModelScope.launch {
            val (messages, starred) = withContext(Dispatchers.IO) { Trash.messages(app, item.entry.id) }
            opened = OpenedTrash(item, messages, starred)
        }
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { load() }
            items = loaded
        }
    }

    fun restore(ids: Set<Long>) {
        val removed = items?.filter { it.entry.id in ids }.orEmpty()
        val expected = removed.sumOf { it.entry.count }
        opened = null
        items = items?.filterNot { it.entry.id in ids }
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) { Trash.restore(app, ids) }
            message = if (restored > 0) R.string.trash_restored else R.string.trash_restore_failed
            // Only put the rows back / refresh when the restore was refused or partial
            if (restored != expected) reload()
        }
    }

    fun deleteForever(ids: Set<Long>) {
        opened = null
        items = items?.filterNot { it.entry.id in ids }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Trash.deleteForever(app, ids) }
        }
    }

    private fun load(): List<TrashItem> {
        val now = System.currentTimeMillis()
        return Trash.entries(app).map { entry ->
            val contact = ContactDirectory.resolve(app, entry.address)?.takeIf(ContactInfo::hasAny)
            TrashItem(
                entry = entry,
                name = contact?.name ?: entry.address,
                photoUri = if (contact != null) contact.photoUri else SenderBrands.logoUri(app, entry.address),
                daysLeft = entry.daysLeft(now),
            )
        }
    }
}
