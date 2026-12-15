package com.flerty.wikiflerty.ui

import androidx.compose.ui.graphics.Color
import com.flerty.wikiflerty.tr
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.sync.Account
import com.flerty.wikiflerty.sync.CloudSync
import kotlinx.coroutines.launch

fun cloudSize(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    val mb = 1024.0 * 1024
    return when {
        bytes >= gb -> String.format(com.flerty.wikiflerty.Lang.locale, tr("%.1f ГБ"), bytes / gb)
        bytes >= mb -> tr("{0} МБ", (bytes / mb).toInt())
        bytes <= 0 -> tr("0 МБ")
        else -> tr("{0} КБ", (bytes / 1024).coerceAtLeast(1))
    }
}

@Composable
fun AccountContent() {
    val app = LocalContext.current.applicationContext as App
    val account = app.account
    val state by account.state.collectAsStateWithLifecycle()
    if (!account.available) {
        HintNote(tr("Аккаунт появится после обновления приложения."), AppIcons.Cloud)
        return
    }
    androidx.compose.animation.Crossfade(state.signedIn, animationSpec = Motion.fade(260), label = "account") { signed ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (signed && state.mailOn && state.email.isEmpty()) MailGate(account) else if (signed) SignedIn(account, state) else SignIn(account)
        }
    }
}

@Composable
fun SignIn(account: Account, onLater: (() -> Unit)? = null, onSigned: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) }
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    val feedback = LocalFeedback.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun submit() {
        val name = login.trim()
        when {
            name.length < 3 -> return toast(tr("Логин: от 3 символов"))
            password.length < 8 -> return toast(tr("Пароль должен быть не короче 8 символов"))
            mode == 1 && password != repeat -> return toast(tr("Пароли не совпадают"))
            mode == 1 && !validMail(mail) -> return toast(tr("Проверь адрес почты"))
        }
        busy = true
        scope.launch {
            if (mode == 1) {
                account.register(name, password).onSuccess {
                    feedback?.play(FeedbackSound.SignUp)
                    MailNav.email = mail.trim()
                    account.emailSet(mail.trim()).onSuccess { MailNav.sent = it }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    onSigned()
                }.onFailure { feedback?.play(FeedbackSound.Deny); toast(it.message ?: tr("Не получилось")) }
            } else {
                account.login(name, password).onSuccess { feedback?.play(FeedbackSound.SignIn); toast(tr("Вход выполнен")); onSigned() }.onFailure { feedback?.play(FeedbackSound.Deny); toast(it.message ?: tr("Не получилось")) }
            }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxWidth().fieldSurface(appCorner(20)).padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShelfSyncScene()
        Text(tr("Твоя полка — на любом устройстве"), color = AppColors.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(tr("7 дней «Облако+» в подарок, потом 50 МБ бесплатно"), color = AppColors.Accent, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
    Column(
        Modifier.fillMaxWidth().fieldSurface(appCorner(20)).animateContentSize(Motion.tween(260)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingSegmented(null, listOf(tr("Вход"), tr("Регистрация")), mode) { mode = it }
        InputField(login, { v -> login = v.filter { it.isLetterOrDigit() || it == '_' }.take(24) }, tr("Логин"))
        Column {
            InputField(password, { password = it.take(200) }, tr("Пароль"), secret = true)
            Appear(mode == 1) {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    InputField(repeat, { repeat = it.take(200) }, tr("Пароль ещё раз"), secret = true)
                    InputField(mail, { mail = it.trim().take(120) }, tr("Почта"), icon = AppIcons.At)
                    HintNote(tr("Логин — латиница, цифры и «_». Пароль — от 8 символов. На почту придёт код подтверждения."), AppIcons.Lock)
                }
            }
        }
        AppButton(if (busy) tr("Подожди…") else if (mode == 1) tr("Создать аккаунт") else tr("Войти"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Tap) {
            if (!busy) submit()
        }
        if (mode == 0) {
            Text(
                tr("Забыл пароль"),
                color = AppColors.Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterHorizontally).liveClick(appCorner(10), sound = FeedbackSound.Open) { forgot = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
    if (onLater != null) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                tr("Позже, без аккаунта ›"),
                color = AppColors.Muted,
                fontSize = 14.sp,
                modifier = Modifier.liveClick(appCorner(10), sound = FeedbackSound.Close) { onLater() }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
    if (forgot) RecoverSheet(account, login, onMail = { forgot = false; toast(tr("Пароль изменён, вход выполнен")); onSigned() }) { forgot = false }
}

@Composable
private fun RecoverSheet(account: Account, initial: String, onMail: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf(initial) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<String?>(null) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    AppSheet(onDismiss = onDismiss, title = tr("Восстановить пароль")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InputField(login, { v -> login = v.filter { it.isLetterOrDigit() || it == '_' }.take(24) }, tr("Логин"))
            Appear(sent != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HintNote(tr("Код отправлен на {0}", sent.orEmpty()), AppIcons.Send)
                    HintNote(tr("Письма нет пару минут — загляни в «Спам» и «Промоакции»"), AppIcons.Alert)
                    InputField(code, { v -> code = v.filter { it.isDigit() }.take(6) }, tr("Код из письма"), monospace = true)
                    InputField(password, { password = it.take(200) }, tr("Новый пароль"), secret = true)
                }
            }
            AppButton(if (busy) tr("Подожди…") else if (sent == null) tr("Прислать код") else tr("Сменить пароль и войти"), primary = true, modifier = Modifier.fillMaxWidth()) {
                if (busy) return@AppButton
                if (login.trim().length < 3) return@AppButton toast(tr("Впиши логин"))
                if (sent != null && password.length < 8) return@AppButton toast(tr("Пароль должен быть не короче 8 символов"))
                busy = true
                scope.launch {
                    if (sent == null) {
                        account.resetStart(login.trim()).onSuccess { sent = it }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    } else {
                        account.resetFinish(login.trim(), code, password).onSuccess { onMail() }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    }
                    busy = false
                }
            }
            if (sent != null) {
                Text(
                    tr("Прислать ещё раз"),
                    color = AppColors.Accent,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).liveClick(appCorner(10), sound = FeedbackSound.Tap) {
                        scope.launch { account.resetStart(login.trim()).onSuccess { sent = it; toast(tr("Новый код отправлен")) }.onFailure { toast(it.message ?: tr("Не получилось")) } }
                    }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SignedIn(account: Account, state: Account.State) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val cloud = app.cloud
    val status by cloud.status.collectAsStateWithLifecycle()
    val sync by app.sync.store.state.collectAsStateWithLifecycle()
    val books by app.library.books.collectAsStateWithLifecycle()
    val busyBooks by account.busyBooks.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf<CloudSync.Device?>(null) }
    var dropping by remember { mutableStateOf<Account.CloudBook?>(null) }
    var picking by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var dropMany by remember { mutableStateOf(false) }
    var dropBusy by remember { mutableStateOf(0) }
    var changing by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var buying by remember { mutableStateOf(false) }
    var mailing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val feedback = LocalFeedback.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        account.refresh()
        app.community.loadNames()
    }

    Column(
        Modifier.fillMaxWidth().scrollReveal().fieldSurface(appCorner(20)).animateContentSize(Motion.tween(260)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccountAvatarBox(52.dp)
            Column(Modifier.weight(1f)) {
                val custom = com.flerty.wikiflerty.sync.Names.custom(state.login)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(custom ?: state.login.orEmpty(), color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Box(
                        Modifier.size(28.dp).liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.86f) { naming = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Pencil, tr("Изменить имя"), tint = AppColors.Muted, modifier = Modifier.size(15.dp)) }
                }
                Appear(custom != null) {
                    Text(tr("логин: {0}", state.login.orEmpty()), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(planLine(state), color = if (state.until > 0) AppColors.Accent else AppColors.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (state.until > 0 && !state.trial) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val beat = rememberCelebration(state.until) { Celebrations.grew(it, "support-until-" + state.login, state.until) > 0 }
                val heart = celebrationRun(beat, 1600, 900)
                Icon(
                    AppIcons.HeartFilled,
                    null,
                    tint = AppColors.Accent,
                    modifier = Modifier.size(14.dp).graphicsLayer {
                        val h = heart.value
                        val k = if (h >= 1f) 0f else (phase(h, 0f, 0.15f) - phase(h, 0.15f, 0.35f) + phase(h, 0.4f, 0.55f) - phase(h, 0.55f, 0.8f))
                        scaleX = 1f + 0.55f * k
                        scaleY = 1f + 0.55f * k
                    }.sparkBurst(beat, listOf(AppColors.Accent, Color(0xFFFF8FB1), CelebrateGold), count = 10, reach = 1.8f, durationMs = 900),
                )
                Text(tr("Ты поддерживаешь WikiFlerty — значок виден в чате, клубах и отзывах"), color = AppColors.Muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        val limit = state.limit.takeIf { it > 0 } ?: (500L shl 20)
        val fraction = if (state.used > 0) (state.used.toFloat() / limit).coerceIn(0.02f, 1f) else 0f
        var added by remember { mutableStateOf(0L) }
        val growTrigger = rememberCelebration(state.limit, enabled = state.limit > 0) { ctx ->
            val d = Celebrations.grew(ctx, "cloud-limit-" + state.login, state.limit)
            if (d > 0) added = d
            d > 0
        }
        val growRun = celebrationRun(growTrigger, 2600, 400, FeedbackSound.FxSpace)
        Box {
            CloudShelf(fraction, Modifier.greenFill({ growRun.value }, 10.dp), height = 92.dp, free = if (fraction > 0.92f) tr("почти полна") else tr("свободно"), freeAccent = fraction > 0.92f, seed = (state.login?.length ?: 0) % 12)
            val pill = growRun.value.let { if (it >= 1f) 0f else (phase(it, 0.35f, 0.5f) - phase(it, 0.85f, 1f)).coerceAtLeast(0f) }
            if (pill > 0f && added > 0) {
                Box(
                    Modifier.align(Alignment.Center).graphicsLayer {
                        val k = GrowEasing.transform(phase(growRun.value, 0.35f, 0.55f))
                        scaleX = k
                        scaleY = k
                        alpha = pill
                    }.clip(CircleShape).background(AppColors.Panel).border(1.5.dp, AppColors.Good, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                ) { Text("+" + cloudSize(added), color = AppColors.Good, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${state.books.size} ${countWord(state.books.size, tr("книга"), tr("книги"), tr("книг"))} · ${cloudSize(state.used)}", color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
            RollingText(tr("из {0}", cloudSize(limit))) { Text(it, color = AppColors.Faint, fontSize = 13.sp) }
        }
        val line = state.working ?: state.notice
        Appear(line != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.working != null) KitSpinner(Modifier.size(14.dp), AppColors.Accent)
                Text(line.orEmpty(), color = if (state.working != null) AppColors.Muted else AppColors.Bad, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        val daysLeft = if (state.plan != "free" && state.until > System.currentTimeMillis()) com.flerty.wikiflerty.system.TariffNotify.left(state.until) else 0
        Appear(daysLeft in 1..3) {
            Row(
                Modifier.fillMaxWidth().clip(appCorner(14)).background(AppColors.AccentTintStrong).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                Text(
                    (if (daysLeft <= 1) tr("{0} заканчивается завтра", com.flerty.wikiflerty.system.TariffNotify.title(state.plan)) else tr("{0} закончится через {1} дн.", com.flerty.wikiflerty.system.TariffNotify.title(state.plan), daysLeft)) + tr(" — продли заранее, дни прибавятся"),
                    color = AppColors.Text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        if (state.mailOn && state.email.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(appCorner(14)).liveClick(appCorner(14), sound = FeedbackSound.Open) { mailing = true }.background(AppColors.AccentTintStrong).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.At, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                Text(tr("Добавь почту — по ней вернёшь пароль, если забудешь"), color = AppColors.Text, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
            }
        }
        if (state.trial) HintNote(tr("Пробные 7 дней «Облако+»: 5 ГБ для книг. Потом останется 50 МБ — книги в облаке не удалятся, просто новые загрузки встанут на паузу."), AppIcons.Heart)
        val paid = state.until > System.currentTimeMillis() && !state.trial
        androidx.compose.animation.AnimatedVisibility(
            visible = (state.payOn || state.shopOn) && !paid,
            enter = androidx.compose.animation.expandVertically(Motion.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(Motion.tween(260, 80)) + androidx.compose.animation.scaleIn(Motion.tween(320), initialScale = 0.92f),
            exit = androidx.compose.animation.shrinkVertically(Motion.tween(300, 80, androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(Motion.fade(200)) + androidx.compose.animation.scaleOut(Motion.tween(260), targetScale = 0.92f),
        ) {
            AppButton(tr("Расширить полку"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Sheet) { buying = true }
        }
    }

    state.family?.let { FamilyFrame(account, state, it) }

    StatusRow(status) { scope.launch { cloud.syncNow(); account.poke(0) } }

    SettingsGroup(null) {
        SettingSwitch(tr("Загружать книги"), state.uploadBooks, hint = null, icon = AppIcons.Cloud) { account.setUploadBooks(it) }
        ListDivider()
        SettingSwitch(tr("Скачивать по Wi-Fi"), state.autoDownload, hint = null, icon = AppIcons.Download) { account.setAutoDownload(it) }
        ListDivider()
        SettingSwitch(tr("Переносить настройки"), sync.syncSettings, hint = null, icon = AppIcons.Options) { v ->
            app.sync.store.update { it.copy(syncSettings = v) }
        }
    }

    val localFps = books.mapNotNull { it.fingerprint }.toSet()
    val localIds = books.filter { it.fingerprint != null }.associate { it.fingerprint!! to it.id }
    val cloudTrigger = rememberCelebration(state.books.size) { Celebrations.grew(it, "cloud-books-" + state.login, state.books.size.toLong()) > 0 }
    val cloudRun = celebrationRun(cloudTrigger, 2600, 300, FeedbackSound.FxCloud)
    TabbedFrame(
        tr("Книги в облаке"),
        icon = AppIcons.Cloud,
        modifier = Modifier
            .glowFrame({ val c = cloudRun.value; if (c >= 1f) 0f else (phase(c, 0.3f, 0.6f) - phase(c, 0.75f, 1f)).coerceAtLeast(0f) * 0.85f }, CelebrateSky, 20.dp * AppStyle.corners)
            .risingDrops({ cloudRun.value }, { androidx.compose.ui.geometry.Offset(it.width / 2f, 26.dp.toPx()) }),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pop(cloudRun.value > 0.55f && cloudRun.value < 0.97f) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(AppColors.Good), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
                CountBadge(state.books.size)
            }
        },
    ) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.books.isNotEmpty()) {
                var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
                val searchable = state.books.size > 3
                val selectable = state.books.size > 1
                val shown = remember(state.books, query) {
                    val q = query.trim().lowercase()
                    if (q.isEmpty()) state.books else state.books.filter { it.name.lowercase().contains(q) }
                }
                Column {
                    if (searchable) InputField(query, { query = it.take(60) }, tr("Поиск в облаке"), icon = AppIcons.Search, trailing = if (selectable) {
                        {
                            Box(
                                Modifier.size(32.dp).liveClick(CircleShape, sound = if (picking) FeedbackSound.Close else FeedbackSound.Toggle) {
                                    picking = !picking
                                    if (!picking) picked = emptySet()
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.animation.Crossfade(picking, animationSpec = Motion.fade(180), label = "cloud-select") { on ->
                                    Icon(if (on) AppIcons.Close else AppIcons.Select, tr("Выбрать"), tint = AppColors.Accent, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    } else null)
                    com.flerty.wikiflerty.ui.Gate(selectable && (picking || !searchable)) {
                        Row(Modifier.fillMaxWidth().padding(top = if (searchable) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.animation.AnimatedContent(
                                picking,
                                transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) },
                                modifier = Modifier.weight(1f),
                                label = "cloud-pick",
                            ) { on ->
                                Text(
                                    if (on) tr("Выбрано: {0}", picked.size) else "",
                                    color = AppColors.Text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (picking) {
                                val all = shown.isNotEmpty() && shown.all { it.fp in picked }
                                CloudChip(if (all) tr("Снять все") else tr("Все"), AppIcons.Check) { picked = if (all) picked - shown.map { it.fp }.toSet() else picked + shown.map { it.fp } }
                                if (!searchable) CloudChip(tr("Отмена"), AppIcons.Close) { picking = false; picked = emptySet() }
                            } else {
                                CloudChip(tr("Выбрать"), AppIcons.Select) { picking = true }
                            }
                        }
                    }
                }
                if (shown.isEmpty()) Text(tr("Ничего не нашлось"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                Column {
                Ribbon(shown, key = { it.fp }, preview = 5, maxHeight = 340.dp, spacing = 8.dp) { _, b ->
                    CloudBookRow(b, b.fp in localFps, localIds[b.fp], b.fp in busyBooks, onDownload = { book ->
                        scope.launch {
                            account.downloadNow(book.fp).onSuccess { toast(tr("Книга в библиотеке")) }.onFailure { toast(it.message ?: tr("Не получилось скачать")) }
                        }
                    }, onDrop = { dropping = it }, picking = picking, checked = b.fp in picked) {
                        picked = if (b.fp in picked) picked - b.fp else picked + b.fp
                    }
                }
                com.flerty.wikiflerty.ui.Appear(picking) {
                    val shape = appCorner(14)
                    val ready = picked.isNotEmpty()
                    val dim by androidx.compose.animation.core.animateFloatAsState(if (ready) 1f else 0.42f, Motion.tween(200), label = "cloud-drop")
                    Row(
                        Modifier.padding(top = 8.dp).fillMaxWidth().height(50.dp)
                            .graphicsLayer { alpha = dim }
                            .liveClick(shape, sound = FeedbackSound.Trash, pressedScale = 0.97f, enabled = ready) { if (dropBusy == 0) dropMany = true }
                            .border(1.dp, AppColors.Bad.copy(alpha = 0.5f), shape),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (dropBusy > 0) KitSpinner(Modifier.size(18.dp), AppColors.Bad)
                        else ActionLabel(tr("Удалить из облака · {0}", picked.size), AppColors.Bad, fontSize = 14.sp, iconSize = 18.dp, icon = AppIcons.Trash)
                    }
                }
                }
            }
            if (state.books.isEmpty()) {
                Text(
                    tr("Пока пусто"),
                    color = AppColors.Faint,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }

    DevicesPanel(cloud) { device -> removing = device }

    SettingsGroup(null) {
        if (state.mailOn || state.email.isNotEmpty()) {
            SettingsNavRow(AppIcons.At, tr("Почта"), state.email.ifEmpty { tr("Не привязана — по ней можно вернуть пароль") }, framed = false) { mailing = true }
            ListDivider()
        }
        SettingsNavRow(AppIcons.Lock, tr("Сменить пароль"), "", framed = false) { changing = true }
        ListDivider()
        SettingsNavRow(AppIcons.Person, tr("Выйти из аккаунта"), tr("Данные на телефоне останутся"), framed = false) { leaving = true }
        ListDivider()
        SettingsNavRow(AppIcons.Trash, tr("Удалить аккаунт"), tr("Вместе с книгами в облаке"), framed = false) { deleting = true }
    }

    if (dropMany) {
        val list = state.books.filter { it.fp in picked }
        ConfirmSheet(
            title = tr("Удалить из облака: {0}?", list.size),
            text = tr("Эти книги пропадут из облака и не скачаются на новые устройства. На этом телефоне они останутся."),
            confirm = tr("Удалить"),
            onConfirm = {
                scope.launch {
                    dropBusy = list.size
                    var failed = 0
                    list.forEach { b ->
                        account.deleteFromCloud(b.fp).onFailure { failed++ }
                        dropBusy--
                    }
                    dropBusy = 0
                    picked = emptySet()
                    picking = false
                    if (failed > 0) toast(tr("Не удалось удалить: {0}", failed)) else toast(tr("Удалено из облака: {0}", list.size))
                }
            },
            onDismiss = { dropMany = false },
        )
    }

    dropping?.let { b ->
        ConfirmSheet(
            title = tr("Удалить из облака?"),
            text = tr("«{0}» пропадёт из облака и не скачается на новые устройства. На этом телефоне книга останется.", b.name),
            confirm = tr("Удалить"),
            onConfirm = { scope.launch { account.deleteFromCloud(b.fp).onFailure { toast(it.message ?: tr("Не получилось")) } } },
            onDismiss = { dropping = null },
        )
    }

    removing?.let { device ->
        ConfirmSheet(
            title = if (device.self) tr("Отключить этот телефон?") else tr("Удалить устройство?"),
            text = if (device.self) tr("Синхронизация на этом телефоне выключится до следующего входа. Данные на нём останутся.") else tr("«{0}» перестанет синхронизироваться при следующем подключении к интернету. Данные на нём останутся.", device.name),
            confirm = tr("Удалить"),
            onConfirm = { cloud.removeDevice(device.id) },
            onDismiss = { removing = null },
        )
    }

    if (leaving) {
        ConfirmSheet(
            title = tr("Выйти из аккаунта?"),
            text = tr("Синхронизация на этом телефоне выключится. Книги и прогресс останутся на телефоне и в облаке."),
            confirm = tr("Выйти"),
            sound = FeedbackSound.SignOut,
            icon = AppIcons.Cloud,
            onConfirm = { scope.launch { account.logout() } },
            onDismiss = { leaving = false },
        )
    }

    if (buying) PlanSheet(account, state) { buying = false }

    if (mailing) EmailSheet(account, state) { mailing = false }
    if (naming) NameSheet(state) { naming = false }
    if (changing) PasswordSheet(
        title = tr("Сменить пароль"),
        fields = listOf(tr("Текущий пароль"), tr("Новый пароль")),
        action = tr("Сменить"),
        onDismiss = { changing = false },
    ) { values, done ->
        if (values[1].length < 8) return@PasswordSheet done(false, tr("Пароль должен быть не короче 8 символов"))
        scope.launch {
            account.changePassword(values[0], values[1])
                .onSuccess { done(true, tr("Пароль изменён")) }
                .onFailure { done(false, it.message ?: tr("Не получилось")) }
        }
    }

    if (deleting) PasswordSheet(
        title = tr("Удалить аккаунт?"),
        text = tr("Аккаунт, книги в облаке и синхронизированные данные удалятся навсегда. На этом телефоне всё останется."),
        fields = listOf(tr("Пароль")),
        action = tr("Удалить навсегда"),
        onDismiss = { deleting = false },
    ) { values, done ->
        scope.launch {
            account.deleteAccount(values[0])
                .onSuccess { feedback?.play(FeedbackSound.Wipe); done(true, tr("Аккаунт удалён")) }
                .onFailure { done(false, it.message ?: tr("Не получилось")) }
        }
    }
}

@Composable
private fun PasswordSheet(
    title: String,
    fields: List<String>,
    action: String,
    onDismiss: () -> Unit,
    text: String? = null,
    onSubmit: (List<String>, (Boolean, String) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val values = remember { androidx.compose.runtime.mutableStateListOf(*Array(fields.size) { "" }) }
    var busy by remember { mutableStateOf(false) }
    AppSheet(onDismiss = onDismiss, title = title) {
        val close = sheetClose(onDismiss)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            text?.let { HintNote(it, AppIcons.Info) }
            fields.forEachIndexed { i, label -> InputField(values[i], { values[i] = it.take(200) }, label, secret = true) }
            AppButton(if (busy) tr("Подожди…") else action, primary = true, modifier = Modifier.fillMaxWidth()) {
                if (busy) return@AppButton
                busy = true
                onSubmit(values.toList()) { ok, message ->
                    busy = false
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    if (ok) close()
                }
            }
        }
    }
}

private val dayFormat = java.text.SimpleDateFormat("d MMMM", com.flerty.wikiflerty.Lang.locale)

private fun planTitle(plan: String): String = when (plan) {
    "plus" -> tr("Облако+")
    "plus2" -> tr("Облако++")
    "family" -> tr("Семья")
    else -> tr("Бесплатно")
}

private fun planLine(state: Account.State): String {
    val limit = cloudSize(state.limit.takeIf { it > 0 } ?: (500L shl 20))
    if (state.until <= 0) return tr("Бесплатно · {0} в облаке", limit)
    if (state.trial) return tr("Пробный «Облако+» · {0} до {1}", limit, dayFormat.format(java.util.Date(state.until)))
    return tr("{0} · {1} до {2}", planTitle(state.plan), limit, dayFormat.format(java.util.Date(state.until)))
}

@Composable
private fun CloudChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val shape = appCorner(11)
    Row(
        Modifier.height(32.dp).liveClick(shape, sound = FeedbackSound.Tap, pressedScale = 0.95f, onClick = onClick).fieldSurface(shape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
        Text(text, color = AppColors.Text, fontSize = 12.5.sp, maxLines = 1)
    }
}

@Composable
private fun CloudBookRow(b: Account.CloudBook, here: Boolean, localId: String?, busy: Boolean, onDownload: (Account.CloudBook) -> Unit, onDrop: (Account.CloudBook) -> Unit, picking: Boolean = false, checked: Boolean = false, onPick: () -> Unit = {}) {
    val shape = appCorner(14)
    val edge by androidx.compose.animation.animateColorAsState(if (picking && checked) AppColors.Bad.copy(alpha = 0.6f) else AppColors.PanelBorder, Motion.fade(200), label = "cloud-edge")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (picking) Modifier.liveClick(shape, sound = if (checked) FeedbackSound.Uncheck else FeedbackSound.Check, pressedScale = 0.98f, onClick = onPick) else Modifier)
            .background(AppColors.Line.copy(alpha = 0.45f), shape)
            .border(1.dp, edge, shape)
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BookCover(localId, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(b.name.ifBlank { tr("Без названия") }, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(cloudSize(b.size) + if (here) tr(" · на телефоне") else "", color = AppColors.Faint, fontSize = 12.sp, maxLines = 1)
        }
        if (picking) {
            Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(if (checked) AppColors.Bad else Color.Transparent).border(1.5.dp, if (checked) AppColors.Bad else AppColors.Faint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (checked) Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
            }
            return@Row
        }
        when {
            busy -> Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) { KitSpinner(Modifier.size(18.dp), AppColors.Accent) }
            !here -> Box(
                Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Download) { onDownload(b) },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Download, tr("Скачать"), tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
        }
        Box(
            Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close) { onDrop(b) },
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Trash, tr("Удалить из облака"), tint = AppColors.Bad, modifier = Modifier.size(18.dp)) }
    }
}

private class Offer(val id: String, val title: String, val size: String, val price: Int, val year: Int, val hint: String, val shelves: Int)

private val offers = listOf(
    Offer("plus", tr("Облако+"), tr("5 ГБ"), 79, 790, tr("одна полка · 3–5 тысяч книг"), 1),
    Offer("plus2", tr("Облако++"), tr("15 ГБ"), 149, 1490, tr("целый шкаф · PDF и комиксы"), 3),
    Offer("family", tr("Семья"), tr("30 ГБ"), 249, 2490, tr("общее место для тебя и ещё трёх"), 2),
)

@Composable
private fun PlanSheet(account: Account, state: Account.State, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(if (state.until > 0 && state.plan in setOf("plus2", "family")) state.plan else "plus") }
    var busy by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    val year = false
    var gift by remember { mutableStateOf(false) }
    var to by remember { mutableStateOf("") }
    AppSheet(onDismiss = onDismiss, title = tr("Больше места"), smoothResize = false) {
        val close = sheetClose(onDismiss)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanCompare(state, picked, year, gift)
            offers.forEach { o ->
                val shape = appCorner(18)
                val selected = picked == o.id
                val current = state.until > 0 && state.plan == o.id
                val edge by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.PanelBorder, Motion.fade(220), label = "plan-edge")
                val flag by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, Motion.tween(260), label = "plan-flag")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .liveClick(shape, sound = FeedbackSound.Plan, pressedScale = 0.98f) { picked = o.id }
                        .background(AppColors.Line.copy(alpha = 0.45f), shape)
                        .border(if (selected) 1.5.dp else 1.dp, edge, shape)
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${o.title} · ${o.size}", color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Box(Modifier.size(28.dp).graphicsLayer { alpha = flag; scaleX = 0.4f + 0.6f * flag; scaleY = 0.4f + 0.6f * flag }) {
                                if (flag > 0.01f) PlanHelpFlag(help && selected) { if (selected) help = !help }
                            }
                        }
                        androidx.compose.animation.AnimatedContent(if (year) o.year else o.price, transitionSpec = { androidx.compose.animation.fadeIn(Motion.fade(220)) togetherWith androidx.compose.animation.fadeOut(Motion.fade(160)) }, label = "offer-price") { v ->
                            Text("$v ₽", color = AppColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selected && help,
                        enter = androidx.compose.animation.expandVertically(Motion.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(Motion.tween(240, 80, androidx.compose.animation.core.FastOutSlowInEasing)),
                        exit = androidx.compose.animation.shrinkVertically(Motion.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(Motion.fade(160)),
                    ) {
                        Box(Modifier.padding(top = 10.dp)) {
                            HintNote(planExplain(state, o.id, year), if (state.until > 0) AppIcons.Calendar else AppIcons.Help)
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                    androidx.compose.runtime.key(selected) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(o.shelves) { k ->
                                CloudShelf(1f, height = 30.dp, free = null, seed = k * 5 + o.price % 7, stagger = 16, startDelay = k * 140L, animated = selected)
                            }
                        }
                    }
                    Row(
                        Modifier.padding(top = 8.dp).fillMaxWidth().fieldSurface(appCorner(12)).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(if (current) tr("твой тариф") else o.hint, color = if (selected || current) AppColors.Accent else AppColors.Faint, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        androidx.compose.animation.AnimatedVisibility(year, enter = androidx.compose.animation.fadeIn(Motion.fade(220)) + androidx.compose.animation.expandHorizontally(Motion.tween(260), expandFrom = Alignment.End), exit = androidx.compose.animation.fadeOut(Motion.fade(160)) + androidx.compose.animation.shrinkHorizontally(Motion.tween(220), shrinkTowards = Alignment.End)) {
                            Text(tr("{0} ₽ в месяц", o.year / 12), color = AppColors.Muted, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
            val offer = offers.first { it.id == picked }
            val price = if (year) offer.year else offer.price
            Column {
                SettingSwitch(tr("Подарок другу"), gift, icon = AppIcons.Heart) { gift = it }
                Appear(gift) {
                    Box(Modifier.padding(top = 10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            InputField(to, { to = it.trim().removePrefix("@").take(24) }, tr("Логин получателя"), icon = AppIcons.Person)
                            HintNote(tr("Если у друга тариф выше, подарок его не понизит — продлит его тариф на ту же сумму"), AppIcons.Heart)
                        }
                    }
                }
            }
            if (!state.payOn) {
                LockedPay(price) { Toast.makeText(context, tr("Оплата откроется совсем скоро"), Toast.LENGTH_SHORT).show() }
                return@Column
            }
            AppButton(if (busy) tr("Подожди…") else if (gift) tr("Подарить за {0} ₽", price) else tr("Оплатить {0} ₽", price), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Pay) {
                if (busy) return@AppButton
                if (gift && to.length < 3) {
                    Toast.makeText(context, tr("Впиши логин того, кому даришь"), Toast.LENGTH_SHORT).show()
                    return@AppButton
                }
                busy = true
                scope.launch {
                    account.pay(picked, year, if (gift) to else "")
                        .onSuccess { url ->
                            runCatching {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                            }.onFailure { Toast.makeText(context, tr("Не нашёлся браузер для оплаты"), Toast.LENGTH_LONG).show() }
                            close()
                        }
                        .onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_LONG).show() }
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun LockedPay(price: Int, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .liveClick(shape, sound = FeedbackSound.Deny, pressedScale = 0.98f, onClick = onClick)
            .background(AppColors.Accent.copy(alpha = 0.12f), shape)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(AppIcons.Lock, tr("Оплата пока закрыта"), tint = AppColors.Accent.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Text(tr("Оплатить {0} ₽", price), color = AppColors.Accent.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun planExplain(state: Account.State, id: String, year: Boolean): String {
    val span = if (year) tr("год") else tr("30 дней")
    val family = if (id == "family") tr(" В «Семье» 30 ГБ общие: добавишь до трёх читателей по логину.") else ""
    if (state.until <= 0) return tr("Тариф действует {0} и сам не продлевается. Когда срок закончится, книги не удалятся — только новые загрузки встанут на паузу.{1}", span, family)
    val now = tr("Сейчас {0} до {1}.", planTitle(state.plan), dayFormat.format(java.util.Date(state.until)))
    return (if (state.plan == id) tr("{0} Оплата добавит ещё {1}.", now, if (year) tr("год") else tr("30 дней")) else tr("{0} Оставшиеся дни пересчитаются по цене этого тарифа.", now)) + family
}

@Composable
private fun PlanHelpFlag(open: Boolean, onClick: () -> Unit) {
    val tint by androidx.compose.animation.animateColorAsState(if (open) AppColors.OnAccent else AppColors.Accent, Motion.fade(220), label = "plan-help-tint")
    val bg by androidx.compose.animation.animateColorAsState(if (open) AppColors.Accent else AppColors.Accent.copy(alpha = 0.14f), Motion.fade(220), label = "plan-help-bg")
    Box(
        Modifier
            .size(28.dp)
            .liveClick(CircleShape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.86f, onClick = onClick)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Help, if (open) tr("Скрыть пояснение") else tr("Пояснение к тарифу"), tint = tint, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun FamilyFrame(account: Account, state: Account.State, family: Account.Family) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = family.owner == state.login
    var login by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun run(op: String, who: String) {
        if (busy) return
        busy = true
        scope.launch {
            account.familyOp(op, who).onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_LONG).show() }
            busy = false
            login = ""
        }
    }
    var adding by remember { mutableStateOf(false) }
    val people = listOf(family.owner) + family.members
    var newcomers by remember { mutableStateOf(emptySet<String>()) }
    val welcome = rememberCelebration(people) { ctx ->
        val fresh = Celebrations.fresh(ctx, "family-" + family.owner, people.toSet())
        newcomers = fresh
        fresh.isNotEmpty()
    }
    val welcomeRun = celebrationRun(welcome, 1800, 150, FeedbackSound.FxFamily)
    TabbedFrame(tr("Семья"), icon = AppIcons.People, trailing = {
        RollingText("${people.size}/${family.seats}") { Text(it, color = AppColors.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }) {
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (family.active && family.pool > 0) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(cloudNumber(family.used), color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(" " + tr("из {0}", cloudSize(family.pool)), color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp).weight(1f))
                    if (family.until > 0) Text(tr("до {0}", shortDay.format(java.util.Date(family.until))), color = AppColors.Faint, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 3.dp))
                }
                FamilyBar(people, family)
            } else if (!family.active) {
                HintNote(tr("Тариф «Семья» закончился — общее место вернётся после продления"), AppIcons.Alert)
            }
            AnimatedItems(people, key = { it }) { who ->
                val arriving = who in newcomers
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).riseIn(who, people.indexOf(who)).graphicsLayer {
                        if (arriving) {
                            val k = phase(welcomeRun.value, 0f, 0.45f)
                            translationX = (1f - GrowEasing.transform(k)) * size.width * 0.6f
                            alpha = (k * 1.5f).coerceIn(0f, 1f)
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            if (arriving) {
                                val v = welcomeRun.value
                                val k = if (v >= 1f) 0f else (phase(v, 0.4f, 0.6f) - phase(v, 0.6f, 0.85f))
                                scaleX = 1f + 0.35f * k
                                scaleY = 1f + 0.35f * k
                            }
                        }.sparkBurst(if (newcomers.isNotEmpty() && arriving) welcome else 0, listOf(clubColor(who), CelebrateGold, AppColors.Accent), count = 10, reach = 1.6f, durationMs = 800),
                    ) { ClubAvatar(who, 34.dp, ring = who == state.login) }
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(who, color = AppColors.Text, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (who == family.owner) Icon(AppIcons.StarFilled, tr("Владелец"), tint = AppColors.Accent, modifier = Modifier.size(14.dp))
                        if (who == state.login) Text(tr("ты"), color = AppColors.Accent, fontSize = 13.sp)
                    }
                    family.usage[who]?.let { Text(cloudSize(it), color = AppColors.Muted, fontSize = 13.sp, maxLines = 1) }
                    if (owner && who != family.owner) {
                        Box(Modifier.size(36.dp).liveClick(CircleShape, sound = FeedbackSound.Close) { run("remove", who) }, contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Close, tr("Убрать из семьи"), tint = AppColors.Muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (owner && family.active && family.members.size < family.seats - 1) {
                Unfold(adding) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InputField(login, { login = it.trim().removePrefix("@").take(24) }, tr("Логин читателя"), icon = AppIcons.Person)
                        AppButton(if (busy) tr("Подожди…") else tr("Добавить в семью"), primary = login.length >= 3, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Add) {
                            if (login.length >= 3) run("add", login)
                        }
                    }
                }
                Unfold(!adding) {
                    CardButton(tr("Пригласить в семью"), AppIcons.Plus, Modifier.fillMaxWidth()) { adding = true }
                }
            }
            if (!owner) {
                ActionPill(tr("Выйти из семьи"), AppIcons.Close) { run("remove", "") }
            }
        }
    }
}

private val shortDay = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())

private fun cloudNumber(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1) String.format(com.flerty.wikiflerty.Lang.locale, "%.1f", gb) + " " + tr("ГБ") else String.format(com.flerty.wikiflerty.Lang.locale, "%.0f", bytes / 1_048_576.0) + " " + tr("МБ")
}

@Composable
private fun FamilyBar(people: List<String>, family: Account.Family) {
    val pool = family.pool.coerceAtLeast(1L).toFloat()
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    val parts = if (family.usage.isNotEmpty()) people.map { it to (family.usage[it] ?: 0L) } else listOf(family.owner to family.used)
    val sizes = parts.mapIndexed { i, (_, bytes) ->
        val target = if (shown) (bytes / pool).coerceIn(0f, 1f) else 0f
        val f by androidx.compose.animation.core.animateFloatAsState(target, Motion.tween(700, 120 * i), label = "family-bar")
        f
    }
    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(AppColors.Line)) {
        parts.forEachIndexed { i, (who, _) ->
            if (sizes[i] > 0.0005f) Box(Modifier.weight(sizes[i]).fillMaxHeight().background(if (family.usage.isNotEmpty()) clubColor(who) else AppColors.Accent))
        }
        val rest = 1f - sizes.sum()
        if (rest > 0.0005f) Box(Modifier.weight(rest).fillMaxHeight())
    }
}

@Composable
private fun EmailSheet(account: Account, state: Account.State, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    AppSheet(onDismiss = onDismiss, title = tr("Почта")) {
        val close = sheetClose(onDismiss)
        if (state.email.isNotEmpty()) {
            HintNote(tr("Сейчас: {0}", state.email), AppIcons.At)
        }
        InputField(email, { email = it.trim().take(120) }, if (state.email.isEmpty()) tr("Адрес почты") else tr("Новый адрес"), icon = AppIcons.At)
        Appear(sent != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HintNote(tr("Код отправлен на {0}", sent.orEmpty()), AppIcons.Send)
                InputField(code, { v -> code = v.filter { it.isDigit() }.take(6) }, tr("Код из письма"), monospace = true)
            }
        }
        AppButton(if (busy) tr("Подожди…") else if (sent == null) tr("Прислать код") else tr("Подтвердить"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) {
            if (busy) return@AppButton
            if (!email.contains('@')) return@AppButton toast(tr("Проверь адрес почты"))
            busy = true
            scope.launch {
                if (sent == null) {
                    account.emailSet(email).onSuccess { sent = it }.onFailure { toast(it.message ?: tr("Не получилось")) }
                } else {
                    account.emailConfirm(code).onSuccess { toast(tr("Почта подтверждена")); close() }.onFailure { toast(it.message ?: tr("Не получилось")) }
                }
                busy = false
            }
        }
    }
}

@Composable
private fun NameSheet(state: Account.State, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val current = com.flerty.wikiflerty.sync.Names.custom(state.login).orEmpty()
    var name by remember { mutableStateOf(current) }
    var busy by remember { mutableStateOf(false) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    AppSheet(onDismiss = onDismiss, title = tr("Имя")) {
        val close = sheetClose(onDismiss)
        HintNote(tr("2–24 символа, менять — раз в 30 дней"), AppIcons.Info)
        InputField(name, { v -> name = v.take(24) }, tr("Имя"), icon = AppIcons.Pencil)
        AppButton(if (busy) tr("Подожди…") else tr("Сохранить"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) {
            if (busy) return@AppButton
            busy = true
            scope.launch {
                app.community.setName(name)
                    .onSuccess { close() }
                    .onFailure { toast(it.message ?: tr("Не получилось")) }
                busy = false
            }
        }
    }
}

@Composable
private fun PlanCompare(state: Account.State, chosen: String, year: Boolean, gift: Boolean) {
    val now = System.currentTimeMillis()
    val rank = mapOf("free" to 0, "plus" to 79, "plus2" to 149, "family" to 249)
    val mine = when {
        state.until > now && state.plan in rank -> state.plan
        state.family?.active == true -> "family"
        else -> "free"
    }
    val current = if (gift) chosen else mine
    val lower = !gift && (rank[chosen] ?: 0) < (rank[mine] ?: 0)
    val picked = if (lower) mine else chosen
    val base = cloudSize(state.base.takeIf { it > 0 } ?: (50L shl 20))
    fun space(id: String) = when (id) {
        "plus" -> tr("5 ГБ")
        "plus2" -> tr("15 ГБ")
        "family" -> tr("30 ГБ")
        else -> base
    }
    fun copies(id: String) = when (id) {
        "free" -> "3"
        "plus" -> tr("30 дн")
        else -> tr("90 дн")
    }
    fun paid(id: String) = if (id == "free") "—" else "✓"
    val rows: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, Pair<String, String>>> = listOf(
        Triple(AppIcons.Cloud, tr("Место"), space(current) to space(picked)),
        Triple(AppIcons.People, tr("Свои клубы"), (if (current == "free") "2" else "∞") to (if (picked == "free") "2" else "∞")),
        Triple(AppIcons.Calendar, tr("Копии данных"), copies(current) to copies(picked)),
        Triple(AppIcons.HeartFilled, tr("Значок"), paid(current) to paid(picked)),
        Triple(AppIcons.Person, tr("Читателей"), (if (current == "family") "4" else "1") to (if (picked == "family") "4" else "1")),
        Triple(AppIcons.Book, tr("Всё для чтения"), "✓" to "✓"),
    )
    TabbedFrame(if (picked == current) tr("Что входит") else tr("Что изменится"), icon = AppIcons.Check) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Unfold(lower) {
                val days = ((if (year) 365 else 30) * (rank[chosen] ?: 0) / (rank[mine] ?: 1).coerceAtLeast(1))
                Box(Modifier.padding(top = 6.dp, bottom = 8.dp)) {
                    HintNote(tr("Сейчас у тебя «{0}» — эта оплата не понизит тариф, а продлит его примерно на {1} дн.", planTitle(mine), days), AppIcons.Calendar)
                }
            }
            rows.forEachIndexed { i, (icon, label, pair) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Line.copy(alpha = 0.6f)))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 42.dp).riseIn(label, i),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp))
                    Text(label, color = AppColors.Text, fontSize = 13.5.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    androidx.compose.animation.AnimatedContent(
                        pair,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(Motion.tween(220, 60)) + androidx.compose.animation.slideInVertically(Motion.tween(260)) { it / 3 }) togetherWith
                                (androidx.compose.animation.fadeOut(Motion.tween(140)) + androidx.compose.animation.slideOutVertically(Motion.tween(200)) { -it / 3 }) using
                                androidx.compose.animation.SizeTransform(clip = false)
                        },
                        contentAlignment = Alignment.CenterEnd,
                        label = "cmp-value",
                    ) { (from, to) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val same = from == to
                            if (!same) {
                                Text(from, color = if (from == "—") AppColors.Faint else AppColors.Muted, fontSize = 13.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                                Icon(AppIcons.Forward, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                to,
                                color = if (same) (if (to == "—") AppColors.Faint else AppColors.Text) else AppColors.Accent,
                                fontSize = 13.5.sp,
                                fontWeight = if (same) FontWeight.Normal else FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GiftHost() {
    val app = LocalContext.current.applicationContext as App
    if (!app.account.available) return
    val state by app.account.state.collectAsStateWithLifecycle()
    val gift = state.gifts.firstOrNull() ?: return
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedback.current
    androidx.compose.runtime.LaunchedEffect(gift) {
        kotlinx.coroutines.delay(260)
        feedback?.play(FeedbackSound.Grow)
    }
    val done: () -> Unit = { scope.launch { app.account.giftsSeen() } }
    AppSheet(onDismiss = done, title = tr("Тебе подарок")) {
        val close = sheetClose(done)
        Column(
            Modifier.fillMaxWidth().fieldSurface(appCorner(18)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CloudShelf(0.3f, height = 64.dp, free = tr("подарок"), freeAccent = true, stagger = 45, startDelay = 200)
            Text(
                if (gift.days > 0) tr("{0} подарил(а) тебе {1} дн. «{2}» — твой тариф выше, поэтому подарок продлил его", gift.from, gift.days, planTitle(gift.plan))
                else tr("{0} подарил(а) тебе «{1}» {2}", gift.from, planTitle(gift.plan), if (gift.year) tr("на год") else tr("на 30 дней")),
                color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp,
            )
            if (state.until > 0) Text(tr("Действует до {0}", dayFormat.format(java.util.Date(state.until))), color = AppColors.Muted, fontSize = 13.sp)
        }
        AppButton(tr("Спасибо"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) { close() }
    }
}

@Composable
fun PlanActivatedHost() {
    val app = LocalContext.current.applicationContext as App
    if (!app.account.available) return
    val activation by app.account.activated.collectAsStateWithLifecycle()
    val act = activation ?: return
    val state by app.account.state.collectAsStateWithLifecycle()
    val feedback = LocalFeedback.current
    androidx.compose.runtime.LaunchedEffect(act) {
        kotlinx.coroutines.delay(260)
        feedback?.play(FeedbackSound.Grow)
    }
    val grew = act.limit > act.before
    AppSheet(onDismiss = { app.account.activated.value = null }, title = if (grew) tr("Полка стала больше") else tr("Полка продлена")) {
        val close = sheetClose { app.account.activated.value = null }
        Column(
            Modifier.fillMaxWidth().fieldSurface(appCorner(18)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val before = if (grew) act.before.toFloat() / act.limit else (state.used.toFloat() / act.limit.coerceAtLeast(1)).coerceIn(0.05f, 0.6f)
            CloudShelf(before.coerceIn(0.08f, 0.7f), height = 64.dp, free = if (grew) "+${cloudSize(act.limit - act.before)}" else tr("+30 дней"), freeAccent = true, stagger = 45, startDelay = 200)
            if (act.plan == "plus2") CloudShelf(0f, height = 48.dp, free = tr("ещё полка"), freeAccent = true)
            Row(Modifier.padding(top = 4.dp)) {
                Text("${planTitle(act.plan)} · ${cloudSize(act.limit)}", color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(tr("до {0}", dayFormat.format(java.util.Date(act.until))), color = AppColors.Muted, fontSize = 13.sp)
            }
        }
        AppButton(tr("Отлично"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) { close() }
    }
}

private fun countWord(n: Int, one: String, few: String, many: String): String = com.flerty.wikiflerty.Lang.plural(n, one, few, many)

@Composable
fun ReadingNow() {
    val app = LocalContext.current.applicationContext as App
    if (!app.account.available) return
    val count by app.account.readingNow.collectAsStateWithLifecycle()
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                app.account.peek()
                kotlinx.coroutines.delay(15_000)
            }
        }
    }
    val n = count
    androidx.compose.animation.AnimatedVisibility(
        visible = n != null,
        enter = androidx.compose.animation.fadeIn(Motion.fade(320)) + androidx.compose.animation.scaleIn(Motion.tween(320), initialScale = 0.85f),
        exit = androidx.compose.animation.fadeOut(Motion.fade(200)),
    ) {
        val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
        val glow by pulse.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400), androidx.compose.animation.core.RepeatMode.Restart), label = "live-dot")
        Row(
            Modifier.padding(end = 2.dp).height(44.dp).fieldSurface(CircleShape).padding(start = 13.dp, end = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(16.dp).graphicsLayer { scaleX = 0.5f + glow; scaleY = 0.5f + glow; alpha = (1f - glow) * 0.55f }.background(AppColors.Good, CircleShape))
                Box(Modifier.size(8.dp).background(AppColors.Good, CircleShape))
            }
            androidx.compose.animation.AnimatedContent(
                targetState = n ?: 0,
                transitionSpec = {
                    val up = targetState > initialState
                    (androidx.compose.animation.slideInVertically(Motion.tween(260)) { if (up) it else -it } + androidx.compose.animation.fadeIn(Motion.fade(220)))
                        .togetherWith(androidx.compose.animation.slideOutVertically(Motion.tween(220)) { if (up) -it else it } + androidx.compose.animation.fadeOut(Motion.fade(160)))
                },
                label = "live-count",
            ) { value ->
                Text("$value", color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
        }
    }
}

@Composable
fun AccountWelcome(onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val account = app.account
    val state by account.state.collectAsStateWithLifecycle()
    val needsMail = state.signedIn && state.mailOn && state.email.isEmpty()
    androidx.compose.runtime.LaunchedEffect(state.signedIn, needsMail) {
        if (state.signedIn && !needsMail) onDone()
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDone,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = true),
    ) {
        KeepHostBars()
        Box(Modifier.fillMaxSize().background(AppColors.Background)) {
            KitBackdrop(AppStyle.decor, AppStyle.base, AppColors.Accent, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(AppColors.Background.copy(alpha = 0.3f), AppColors.Background.copy(alpha = 0.9f)))))
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.systemBars)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    HeaderLabel(tr("Аккаунт"), icon = AppIcons.Person, size = 18.sp)
                }
                androidx.compose.animation.Crossfade(needsMail, animationSpec = Motion.fade(260), label = "welcome-mail") { mail ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (mail) MailGate(account) else SignIn(account, onLater = onDone)
                    }
                }
            }
        }
    }
}

object MailNav {
    var email by mutableStateOf("")
    var sent by mutableStateOf<String?>(null)
}

private fun validMail(s: String): Boolean {
    val t = s.trim()
    val at = t.indexOf('@')
    return at > 0 && t.indexOf('.', at) > at + 1 && !t.endsWith('.') && ' ' !in t
}

@Composable
fun MailGate(account: Account) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(MailNav.email) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val sent = MailNav.sent
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    TabbedFrame(tr("Подтверди почту"), icon = AppIcons.At) {
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HintNote(tr("Почта обязательна: по ней вернёшь пароль, если забудешь"), AppIcons.Lock)
            InputField(email, { email = it.trim().take(120) }, tr("Адрес почты"), icon = AppIcons.At)
            Appear(sent != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HintNote(tr("Код отправлен на {0}", sent.orEmpty()), AppIcons.Send)
                    InputField(code, { v -> code = v.filter { it.isDigit() }.take(6) }, tr("Код из письма"), monospace = true)
                }
            }
            AppButton(if (busy) tr("Подожди…") else if (sent == null) tr("Прислать код") else tr("Подтвердить"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) {
                if (busy) return@AppButton
                if (!validMail(email)) return@AppButton toast(tr("Проверь адрес почты"))
                busy = true
                scope.launch {
                    if (sent == null || email.trim() != MailNav.email) {
                        MailNav.email = email.trim()
                        account.emailSet(email.trim()).onSuccess { MailNav.sent = it; code = "" }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    } else {
                        account.emailConfirm(code).onSuccess {
                            MailNav.sent = null
                            MailNav.email = ""
                            toast(tr("Почта подтверждена"))
                        }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    }
                    busy = false
                }
            }
            Appear(sent != null) {
                Text(
                    tr("Прислать ещё раз"),
                    color = AppColors.Accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                        .liveClick(appCorner(10), sound = FeedbackSound.Send) {
                            if (busy) return@liveClick
                            busy = true
                            scope.launch {
                                account.emailSet(email.trim()).onSuccess { MailNav.sent = it; toast(tr("Новый код отправлен")) }.onFailure { toast(it.message ?: tr("Не получилось")) }
                                busy = false
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Text(
                tr("Выйти из аккаунта"),
                color = AppColors.Muted,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                    .liveClick(appCorner(10), sound = FeedbackSound.SignOut) {
                        if (busy) return@liveClick
                        busy = true
                        scope.launch {
                            account.logout()
                            MailNav.sent = null
                            MailNav.email = ""
                            busy = false
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
