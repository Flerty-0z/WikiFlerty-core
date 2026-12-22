package com.flerty.wikiflerty.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.flerty.wikiflerty.tr

fun clockText(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(minutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minutes / 60, minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Panel,
        confirmButton = {
            TextButton(onClick = {
                onPick(state.hour * 60 + state.minute)
                onDismiss()
            }) { ActionLabel(tr("Готово"), AppColors.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionLabel(tr("Отмена"), AppColors.Muted) } },
        text = { TimePicker(state) },
    )
}

@Composable
fun TimeRow(label: String, minutes: Int, icon: ImageVector, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ChoiceBlock(label, clockText(minutes), icon, lead = { SettingIcon(icon, 26.dp) }) { open = true }
    if (open) TimeDialog(minutes, onDismiss = { open = false }, onPick = onPick)
}
