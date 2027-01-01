package com.praveenpuglia.cleansms.ui.reminders

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.praveenpuglia.cleansms.reminders.Reminder
import com.praveenpuglia.cleansms.ui.theme.Spacing

/** Reminders tab: important dates from messages, in a calendar strip over a timeline. */
@Composable
fun RemindersScreen(
    reminders: List<Reminder>?,
    doneIds: Set<String>,
    loadFailed: Boolean,
    onToggleDone: (Reminder) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.Page)) {
            Text("Reminders", style = MaterialTheme.typography.headlineMediumEmphasized)
        }
    }
}
