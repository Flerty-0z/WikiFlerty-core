package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.sync.CloudSync
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SyncContent() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val cloud = app.cloud
    val status by cloud.status.collectAsStateWithLifecycle()
    val state by app.sync.store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var entering by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<CloudSync.Device?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun begin(code: String, existing: Boolean) {
        busy = true
        scope.launch {
            cloud.start(code, existing)
                .onSuccess { toast(if (existing) tr("Подключено. {0}", it.describe()) else tr("Синхронизация включена")) }
                .onFailure { toast(it.message ?: tr("Не получилось")) }
            busy = false
        }
    }

    val scan = androidx.activity.compose.rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        val raw = result.contents ?: return@rememberLauncherForActivityResult
        val code = cloud.normalize(raw.substringAfterLast(':'))
        if (code == null) toast(tr("Это не QR-код синхронизации WikiFlerty")) else begin(code, existing = true)
    }

    Crossfade(status.enabled) { on ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!on) {
                Column(
                    Modifier.fillMaxWidth().fieldSurface(appCorner(20)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HintNote(tr("Прогресс, заметки, закладки, словарь, статистика и настройки — одинаковые на всех твоих устройствах. Без регистрации, данные зашифрованы."), AppIcons.Cloud, framed = false)
                    ListDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SyncButton(tr("Создать код"), AppIcons.Cloud, Modifier.weight(1f), filled = true, enabled = !busy) {
                            begin(cloud.newCode(), existing = false)
                        }
                        SyncButton(tr("Ввести код"), AppIcons.Lock, Modifier.weight(1f), filled = false, enabled = !busy) {
                            choosing = true
                        }
                    }
                }
                Appear(busy) {
                    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(16.dp), AppColors.Accent)
                        Text(tr("Подключаю…"), color = AppColors.Muted, fontSize = 13.sp)
                    }
                }
            } else {
                CodeCard(status.code.orEmpty())
                StatusRow(status) { scope.launch { cloud.syncNow() } }
                SettingsGroup(null) {
                    SettingSwitch(tr("Переносить настройки"), state.syncSettings, hint = tr("Оформление и опции чтения"), icon = AppIcons.Options) { v ->
                        app.sync.store.update { it.copy(syncSettings = v) }
                    }
                }
                DevicesPanel(cloud) { device -> removing = device }
            }
        }
    }

    if (choosing) {
        AppSheet(onDismiss = { choosing = false }, title = tr("Ввести код")) {
            val close = sheetClose { choosing = false }
            SettingsGroup(null) {
                SettingsNavRow(AppIcons.Qr, tr("QR-код"), "", framed = false) {
                    close()
                    scan.launch(
                        com.journeyapps.barcodescanner.ScanOptions()
                            .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                            .setPrompt(tr("Наведи камеру на QR-код синхронизации"))
                            .setBeepEnabled(false)
                            .setOrientationLocked(true),
                    )
                }
                ListDivider()
                SettingsNavRow(AppIcons.Pencil, tr("Вручную"), "", framed = false) {
                    close()
                    entering = true
                }
            }
        }
    }

    if (entering) {
        TextInputSheet(
            title = tr("Код синхронизации"),
            initial = "",
            hint = "XXXXX-XXXXX-…",
            onDismiss = { entering = false },
            icon = AppIcons.Lock,
            maxLength = 40,
            code = true,
        ) { input ->
            val code = cloud.normalize(input)
            if (code == null) toast(tr("В коде должно быть 25 символов")) else begin(code, existing = true)
        }
    }

    removing?.let { device ->
        ConfirmSheet(
            title = if (device.self) tr("Отключить этот телефон?") else tr("Удалить устройство?"),
            text = if (device.self) {
                tr("Синхронизация на этом телефоне выключится. Данные на нём останутся. Чтобы подключиться снова, понадобится код.")
            } else {
                tr("«{0}» перестанет синхронизироваться при следующем подключении к интернету. Данные на нём останутся.", device.name)
            },
            confirm = tr("Удалить"),
            onConfirm = { cloud.removeDevice(device.id) },
            onDismiss = { removing = null },
        )
    }

}

@Composable
private fun <T> Crossfade(target: T, content: @Composable (T) -> Unit) {
    androidx.compose.animation.Crossfade(target, animationSpec = Motion.fade(260), label = "sync") { content(it) }
}

@Composable
private fun CodeCard(code: String) {
    val context = LocalContext.current
    var help by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    if (showQr) QrSheet(code) { showQr = false }
    Column(
        Modifier.fillMaxWidth().fieldSurface(appCorner(20)).animateContentSize(Motion.tween(300)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingIcon(AppIcons.Lock)
            Text(tr("Твой код"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val tint by androidx.compose.animation.animateColorAsState(if (help) AppColors.OnAccent else AppColors.Accent, Motion.fade(220), label = "help-tint")
            val bg by androidx.compose.animation.animateColorAsState(if (help) AppColors.Accent else AppColors.Accent.copy(alpha = 0.14f), Motion.fade(220), label = "help-bg")
            Box(
                Modifier
                    .size(34.dp)
                    .liveClick(androidx.compose.foundation.shape.CircleShape, sound = if (help) FeedbackSound.Collapse else FeedbackSound.Expand) { help = !help }
                    .background(bg, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Help, tr("Как подключить другой телефон"), tint = tint, modifier = Modifier.size(19.dp)) }
        }
        Text(
            code,
            color = AppColors.Accent,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 19.sp, stepSize = 0.5.sp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier
                .align(Alignment.CenterHorizontally)
                .background(AppColors.Warn.copy(alpha = 0.14f), appCorner(12))
                .border(1.dp, AppColors.Warn.copy(alpha = 0.35f), appCorner(12))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Alert, null, tint = AppColors.Warn, modifier = Modifier.size(16.dp))
            Text(tr("Сохрани код — без него не восстановить"), color = AppColors.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(tr("Копировать"), primary = true, modifier = Modifier.weight(1f)) {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText("WikiFlerty", code))
                Toast.makeText(context, tr("Код скопирован"), Toast.LENGTH_SHORT).show()
            }
            AppButton(tr("Поделиться"), primary = false, modifier = Modifier.weight(1f)) {
                shareText(context, tr("Код синхронизации WikiFlerty: {0}", code), tr("Код синхронизации WikiFlerty"))
            }
            val shape = appCorner(12)
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .liveClick(shape, sound = FeedbackSound.Open) { showQr = true }
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape),
                contentAlignment = Alignment.Center,
            ) { ActionLabel("QR", AppColors.Accent, fontSize = 14.sp, iconSize = 21.dp, icon = AppIcons.Qr) }
        }
        Appear(help) {
            Column(
                Modifier.fillMaxWidth().background(AppColors.Background.copy(alpha = 0.5f), appCorner(14)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HelpLine("1", tr("На другом телефоне: Настройки → Синхронизация → «Ввести код» → QR-код или вручную"))
                HelpLine("2", tr("Добавь туда те же книги — прогресс, заметки и обложки подтянутся сами"))
            }
        }
    }
}

@Composable
private fun HelpLine(n: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(20.dp).background(AppColors.Accent.copy(alpha = 0.16f), androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Text(n, color = AppColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(text, color = AppColors.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun StatusRow(status: CloudSync.Status, onSync: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fieldSurface(appCorner(16)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingIcon(AppIcons.Cloud)
        Column(Modifier.weight(1f)) {
            val title = when {
                status.running -> tr("Синхронизирую…")
                status.error != null -> tr("Не получилось")
                status.lastSync > 0 -> tr("Синхронизировано")
                else -> tr("Ещё не было")
            }
            val subtitle = when {
                status.running -> tr("Секунду")
                status.error != null -> status.error
                status.lastSync > 0 -> SimpleDateFormat("d MMM, HH:mm", com.flerty.wikiflerty.Lang.locale).format(Date(status.lastSync))
                else -> tr("Начнётся автоматически")
            }
            Text(title, color = if (status.error != null && !status.running) AppColors.Bad else AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle.orEmpty(), color = AppColors.Faint, fontSize = 12.sp, maxLines = 2)
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (status.running) {
                com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(20.dp), AppColors.Accent)
            } else {
                Box(
                    Modifier.size(40.dp).liveClick(androidx.compose.foundation.shape.CircleShape, sound = FeedbackSound.Sync, onClick = onSync),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Rotate, tr("Синхронизировать"), tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
internal fun SyncButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = appCorner(16)
    Column(
        modifier
            .heightIn(min = 76.dp)
            .liveClick(shape, sound = FeedbackSound.Open, enabled = enabled, onClick = onClick)
            .then(if (filled) Modifier.accentHighlight(shape) else Modifier.border(1.dp, AppColors.Accent.copy(alpha = 0.4f), shape))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = if (filled) accentContent else AppColors.Accent, modifier = Modifier.size(22.dp))
        Text(title, color = if (filled) accentContent else AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun QrSheet(code: String, onDismiss: () -> Unit) {
    val bitmap = remember(code) { qrBitmap("wikiflerty:sync:$code", 720) }
    AppSheet(onDismiss = onDismiss, title = tr("QR-код")) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(260.dp)
                    .background(androidx.compose.ui.graphics.Color.White, appCorner(20))
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap,
                        tr("QR-код синхронизации"),
                        modifier = Modifier.fillMaxWidth(),
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
                    )
                }
            }
        }
    }
}

private fun qrBitmap(text: String, size: Int): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 0)
    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    android.graphics.Bitmap.createBitmap(pixels, matrix.width, matrix.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

@Composable
internal fun DevicesPanel(cloud: CloudSync, onRemove: (CloudSync.Device) -> Unit) {
    val devices by cloud.devices.collectAsStateWithLifecycle()
    TabbedFrame(tr("Устройства"), icon = AppIcons.Phone, trailing = { CountBadge(devices.size) }) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            devices.forEach { d ->
                androidx.compose.runtime.key(d.id) {
                    val shape = appCorner(14)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .background(if (d.self) AppColors.Accent.copy(alpha = 0.14f) else AppColors.Line.copy(alpha = 0.45f), shape)
                            .border(1.dp, if (d.self) AppColors.Accent.copy(alpha = 0.45f) else AppColors.PanelBorder, shape)
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingIcon(AppIcons.Phone)
                        Column(Modifier.weight(1f)) {
                            Text(
                                d.name,
                                color = if (d.self) AppColors.Accent else AppColors.Text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                if (d.seen > 0) SimpleDateFormat("d MMM, HH:mm", com.flerty.wikiflerty.Lang.locale).format(Date(d.seen)) else "—",
                                color = AppColors.Faint,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier.size(38.dp).liveClick(androidx.compose.foundation.shape.CircleShape, sound = FeedbackSound.Close) { onRemove(d) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.Trash, tr("Удалить устройство"), tint = AppColors.Bad, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}
