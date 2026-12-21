package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.ai.AiManager
import com.flerty.wikiflerty.ai.AiProvider
import com.flerty.wikiflerty.ai.KeyCheck
import kotlinx.coroutines.launch

private val Good get() = AppColors.Good
private val Bad get() = AppColors.Bad

private val TranslateLanguages = listOf(
    "русский", "английский", "немецкий", "французский", "испанский", "итальянский", "португальский",
    "польский", "чешский", "украинский", "белорусский", "казахский", "узбекский", "киргизский",
    "татарский", "азербайджанский", "армянский", "грузинский", "турецкий", "арабский", "персидский",
    "иврит", "хинди", "китайский", "японский", "корейский", "вьетнамский", "индонезийский",
    "нидерландский", "шведский", "норвежский", "финский", "греческий", "латинский",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsContent(ai: AiManager, modifier: Modifier = Modifier) {
    val settings by ai.settings.collectAsStateWithLifecycle()
    val keys by ai.vault.keys.collectAsStateWithLifecycle()
    val checks by ai.checks.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }
    var showAll by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuickConnectCard(ai) { expanded = it.id }

        val all = settings.allProviders
        val connected = all.filter { !keys[it.id].isNullOrBlank() }

        val card: @Composable (AiProvider) -> Unit = { provider ->
            ProviderCard(
            ai = ai,
            provider = provider,
            hasKey = !keys[provider.id].isNullOrBlank(),
            isDefault = ai.current() == provider && !keys[provider.id].isNullOrBlank(),
            check = checks[provider.id],
            selectedModel = settings.modelFor(provider),
            models = settings.modelsFor(provider),
            loadedModels = settings.modelLists[provider.id] != null,
            expanded = expanded == provider.id,
            onExpand = { expanded = if (expanded == provider.id) null else provider.id },
            )
        }

        if (connected.isNotEmpty()) {
            TabbedFrame(tr("Подключены"), icon = AppIcons.Sparkle, trailing = { CountBadge(connected.size) }) {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    connected.forEach { card(it) }
                }
            }
        }
        AllProvidersRow(all, connected.size) { showAll = true }

        if (showAll) {
            AppSheet(onDismiss = { showAll = false }, title = tr("Нейросети")) {
                var pick by remember { mutableStateOf(ai.current()?.id ?: all.firstOrNull()?.id ?: "custom") }
                ProviderStrip(all, keys, pick) { pick = it }
                androidx.compose.animation.AnimatedContent(
                    targetState = pick,
                    transitionSpec = {
                        (fadeIn(Motion.tween(260, 60)) togetherWith fadeOut(Motion.tween(160)))
                            .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing) })
                    },
                    label = "provider-pick",
                ) { id ->
                    androidx.compose.runtime.CompositionLocalProvider(LocalCardFixed provides true) {
                        val provider = all.firstOrNull { it.id == id }
                        val kind = LocalKinds.firstOrNull { "local:" + it.id == id }
                        when {
                            provider != null -> card(provider)
                            kind != null -> LocalCard(ai, kind, true) {}
                            else -> CustomCard(ai, true) {}
                        }
                    }
                }
                Text(tr("Листай ленту — выбери нейросеть"), color = AppColors.Faint, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                val dash = AppColors.PanelBorder
                val on = pick == "custom"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .liveClick(appCorner(14), sound = FeedbackSound.Open, pressedScale = 0.98f) { pick = "custom" }
                        .drawBehind {
                            val r = 14.dp.toPx()
                            drawRoundRect(
                                if (on) AppColors.Accent.copy(alpha = 0.6f) else dash,
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                            )
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                    Text(tr("Своя нейросеть по адресу"), color = AppColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        SettingsGroup(tr("Ответы")) {
            PickerRow(
                label = tr("Длина ответов"),
                icon = AppIcons.Length,
                options = listOf(
                    PickerOption("short", tr("Кратко"), tr("2–5 предложений, только суть")),
                    PickerOption("detailed", tr("Подробно"), tr("Развёрнуто, с примерами")),
                ),
                selectedId = if (settings.style == "detailed") "detailed" else "short",
            ) { id -> ai.store.update { it.copy(style = id) } }
            PickerRow(
                label = tr("Переводить на"),
                icon = AppIcons.Translate,
                options = TranslateLanguages.map { PickerOption(it, tr(it).replaceFirstChar { c -> c.uppercase() }) },
                selectedId = settings.translateTo,
            ) { language -> ai.store.update { it.copy(translateTo = language) } }
            SettingSwitch(tr("Без спойлеров"), settings.noSpoilers, hint = tr("ИИ знает только то, что ты уже прочитал"), icon = AppIcons.Lock) { v ->
                ai.store.update { it.copy(noSpoilers = v) }
            }
        }
        ReturnSettings()
    }
}

val LocalCardFixed = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun ProviderStrip(all: List<AiProvider>, keys: Map<String, String>, pick: String, onPick: (String) -> Unit) {
    val items = all.map { Triple(it.id, it.title, it) } + LocalKinds.map { k -> Triple("local:" + k.id, k.title, AiProvider.custom(k.id + "_probe", k.title, "http://localhost", null)) }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(Unit) {
        val i = items.indexOfFirst { it.first == pick }
        if (i > 1) scroll.scrollTo(with(density) { ((i - 1) * 70).dp.roundToPx() })
    }
    Row(
        Modifier.fillMaxWidth().fadeEdgesH(scroll).horizontalScroll(scroll).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (id, title, provider) ->
            val selected = id == pick
            val connected = !keys[id].isNullOrBlank()
            val ring by animateColorAsState(
                when {
                    selected -> AppColors.Accent
                    connected -> Good
                    else -> Color.Transparent
                },
                Motion.tween(220),
                label = "ring",
            )
            Column(
                Modifier.width(64.dp).liveClick(appCorner(14), sound = FeedbackSound.Toggle, pressedScale = 0.92f) { onPick(id) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(52.dp).border(2.dp, ring, CircleShape).padding(4.dp), contentAlignment = Alignment.Center) {
                    ProviderIcon(provider, 44.dp)
                }
                Text(
                    title,
                    color = if (selected) AppColors.Text else AppColors.Muted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

private fun Modifier.fadeEdgesH(scroll: androidx.compose.foundation.ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val e = 24.dp.toPx()
        if (scroll.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, e), size = androidx.compose.ui.geometry.Size(e, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        if (scroll.canScrollForward) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - e, size.width), topLeft = androidx.compose.ui.geometry.Offset(size.width - e, 0f), size = androidx.compose.ui.geometry.Size(e, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }

@Composable
private fun ProviderCard(
    ai: AiManager,
    provider: AiProvider,
    hasKey: Boolean,
    isDefault: Boolean,
    check: KeyCheck?,
    selectedModel: String,
    models: List<com.flerty.wikiflerty.ai.AiModel>,
    loadedModels: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    var keyInput by remember(provider, hasKey) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    val shape = appCorner(18)
    val border by animateColorAsState(if (isDefault) AppColors.Accent.copy(alpha = 0.4f) else AppColors.PanelBorder, label = "card")

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Field)
            .border(if (isDefault) 1.5.dp else 1.dp, border, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (LocalCardFixed.current) Modifier else Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onExpand))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProviderIcon(provider, 38.dp)
            Column(Modifier.weight(1f)) {
                Text(provider.title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                val status = when {
                    check is KeyCheck.Loading -> tr("Проверяю ключ…")
                    check is KeyCheck.Failed -> tr("Ошибка ключа")
                    hasKey && isDefault -> tr("Подключено · основная · {0}", selectedModel)
                    hasKey -> tr("Подключено · {0}", selectedModel)
                    else -> tr("{0} · нет ключа", provider.company)
                }
                Text(
                    status,
                    color = when {
                        check is KeyCheck.Failed -> Bad
                        hasKey -> Good
                        else -> AppColors.Faint
                    },
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (check is KeyCheck.Loading) {
                com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(18.dp), AppColors.Accent)
            } else {
                Icon(
                    AppIcons.Chevron,
                    null,
                    tint = AppColors.Muted,
                    modifier = Modifier.size(if (LocalCardFixed.current) 0.dp else 20.dp).rotate(androidx.compose.animation.core.animateFloatAsState(if (expanded) 90f else 0f, Motion.tween(260), label = "chev").value),
                )
            }
        }

        AnimatedVisibility(visible = expanded || LocalCardFixed.current, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(appCorner(12))
                        .background(AppColors.Background)
                        .border(1.dp, AppColors.Line, appCorner(12))
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it.trim() },
                        singleLine = true,
                        textStyle = TextStyle(color = AppColors.Text, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                        cursorBrush = SolidColor(AppColors.Accent),
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (keyInput.isEmpty()) {
                                    Text(
                                        if (hasKey) tr("Ключ сохранён") else tr("Вставь API-ключ"),
                                        color = AppColors.Faint,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    Box(
                        Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Toggle) { showKey = !showKey },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (showKey) AppIcons.EyeOff else AppIcons.Eye,
                            contentDescription = if (showKey) tr("Скрыть ключ") else tr("Показать ключ"),
                            tint = AppColors.Muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val buttonShape = appCorner(12)
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .liveClick(buttonShape, sound = FeedbackSound.Confirm, enabled = keyInput.isNotBlank() || hasKey) {
                                scope.launch {
                                    if (keyInput.isNotBlank()) {
                                        ai.saveKey(provider, keyInput)
                                        keyInput = ""
                                    } else {
                                        ai.check(provider)
                                    }
                                }
                            }
                            .background(if (keyInput.isNotBlank() || hasKey) AppColors.Accent else AppColors.Line),
                        contentAlignment = Alignment.Center,
                    ) {
                        ActionLabel(if (keyInput.isNotBlank()) tr("Сохранить") else tr("Проверить"), AppColors.OnAccent, fontSize = 14.sp, iconSize = 20.dp, icon = if (keyInput.isNotBlank()) AppIcons.Check else AppIcons.Search)
                    }
                    if (hasKey || provider.custom) {
                        Box(
                            Modifier
                                .heightIn(min = 44.dp)
                                .liveClick(buttonShape, sound = FeedbackSound.Close) {
                                    if (provider.custom) ai.removeCustom(provider.id) else scope.launch { ai.saveKey(provider, "") }
                                }
                                .border(1.dp, Color(0x55F08A8A), buttonShape)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ActionLabel(tr("Удалить"), Bad, iconSize = 20.dp)
                        }
                    }
                }

                when (check) {
                    is KeyCheck.Failed -> Text(check.message, color = Bad, fontSize = 13.sp, lineHeight = 18.sp)
                    is KeyCheck.Ok -> Text(tr("Ключ работает · моделей: {0}", check.models), color = Good, fontSize = 13.sp)
                    else -> Unit
                }

                if (provider.custom) {
                    Text(
                        provider.baseUrl,
                        color = AppColors.Faint,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        tr("Получить ключ на сайте {0} ›", provider.company),
                        color = AppColors.Accent,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.liveClick(appCorner(6), pressedScale = 0.98f) {
                            runCatching { uri.openUri(provider.keyUrl) }
                        }.padding(vertical = 4.dp),
                    )
                }

                if (hasKey) {
                    if (!isDefault) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .liveClick(appCorner(12), sound = FeedbackSound.Toggle) {
                                    ai.store.update { it.copy(provider = provider.id) }
                                }
                                .border(1.dp, AppColors.Accent.copy(alpha = 0.33f), appCorner(12)),
                            contentAlignment = Alignment.Center,
                        ) {
                            ActionLabel(tr("Сделать основной"), AppColors.Accent, fontSize = 14.sp, iconSize = 20.dp)
                        }
                    }
                    PickerRow(
                        label = tr("Модель"),
                        icon = AppIcons.Sparkle,
                        options = models.map { PickerOption(it.id, it.name, it.id.takeIf { id -> id != it.name }) },
                        selectedId = selectedModel,
                        searchable = models.size > 8,
                    ) { id -> ai.store.update { it.copy(models = it.models + (provider.id to id)) } }
                    if (!loadedModels && !provider.custom) {
                        HintNote(tr("Полный список — после «Проверить»"), AppIcons.Info)
                    }
                }
            }
        }
    }
}

@Composable
fun ProviderIcon(provider: AiProvider, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val res = remember(provider.id) {
        val name = when {
            provider.id.startsWith("ollama_") -> "ollama"
            provider.id.startsWith("lmstudio_") -> "lmstudio"
            provider.custom -> null
            else -> provider.id
        }
        if (name == null) 0 else context.resources.getIdentifier("ai_$name", "drawable", context.packageName)
    }
    if (res != 0) {
        Image(
            painterResource(res),
            contentDescription = provider.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(AppColors.AccentSoft)
                .border(1.dp, AppColors.Accent.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                provider.title.take(1).uppercase(),
                color = AppColors.Accent,
                fontSize = (size.value * 0.45f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AllProvidersRow(all: List<AiProvider>, connected: Int, onClick: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Field)
            .border(1.dp, AppColors.PanelBorder, shape)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (connected == 0) tr("Все нейросети") else tr("Ещё нейросети"),
                color = AppColors.Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                all.take(7).forEach { ProviderIcon(it, 26.dp) }
            }
        }
        Text("${all.size + 1}", color = AppColors.Muted, fontSize = 14.sp, maxLines = 1)
        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    secret: Boolean = false,
    monospace: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    multiline: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    var show by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(appCorner(12))
            .background(AppColors.Background)
            .border(1.dp, AppColors.Line, appCorner(12))
            .padding(start = 12.dp, end = if (secret) 0.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = { v -> onValueChange(if (multiline) v.replace("\n", " ") else v) },
            singleLine = !multiline,
            maxLines = 1,
            textStyle = TextStyle(
                color = AppColors.Text,
                fontSize = 14.sp,
                fontFamily = if (monospace || secret) FontFamily.Monospace else FontFamily.Default,
            ),
            cursorBrush = SolidColor(AppColors.Accent),
            visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, color = AppColors.Faint, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        if (icon != null && !secret) {
            androidx.compose.animation.Crossfade(value.isEmpty(), animationSpec = Motion.fade(180), label = "field-icon") { empty ->
                if (empty) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = AppColors.Faint, modifier = Modifier.size(19.dp)) }
                } else {
                    Box(Modifier.size(32.dp).liveClick(CircleShape, sound = FeedbackSound.Close) { onValueChange("") }, contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Close, tr("Очистить"), tint = AppColors.Muted, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
        if (trailing != null) {
            Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(24.dp).background(AppColors.Line))
            trailing()
        }
        if (secret) {
            Box(
                Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Toggle) { show = !show },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (show) AppIcons.EyeOff else AppIcons.Eye,
                    contentDescription = if (show) tr("Скрыть ключ") else tr("Показать ключ"),
                    tint = AppColors.Muted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun ActionButton(text: String, enabled: Boolean, busy: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val shape = appCorner(12)
    Box(
        modifier
            .height(46.dp)
            .liveClick(shape, sound = FeedbackSound.Confirm, enabled = enabled && !busy, onClick = onClick)
            .background(if (enabled) AppColors.Accent else AppColors.Line),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(18.dp), AppColors.OnAccent)
        } else {
            ActionLabel(text, AppColors.OnAccent, fontSize = 14.sp, iconSize = 20.dp)
        }
    }
}

@Composable
private fun QuickConnectCard(ai: AiManager, onConnected: (AiProvider) -> Unit) {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var help by remember { mutableStateOf(false) }
    val shape = appCorner(18)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.AccentSoft)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape)
            .padding(14.dp),
        verticalArrangement = smoothSpacedBy(10.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(AppIcons.Sparkle, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
                Text(tr("Подключить нейросеть"), color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                HelpFlag(help) { help = !help }
            }
            HelpReveal(help, tr("Вставь ключ любой нейросети — приложение само поймёт, чья она. Ключ хранится зашифрованным только на телефоне."), AppIcons.Lock, top = 10.dp)
        }
        InputField(
            value = key,
            onValueChange = { key = it.trim(); result = null },
            placeholder = tr("Вставь API-ключ"),
            secret = true,
        )
        ActionButton(tr("Подключить"), enabled = key.isNotBlank(), busy = busy) {
            busy = true
            result = null
            scope.launch {
                ai.detect(key)
                    .onSuccess {
                        result = true to tr("Подключено: {0}", it.title)
                        key = ""
                        onConnected(it)
                    }
                    .onFailure { result = false to (it.message ?: tr("Не получилось")) }
                busy = false
            }
        }
        result?.let { (ok, message) ->
            Text(message, color = if (ok) Good else Bad, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun CustomCard(ai: AiManager, expanded: Boolean, onExpand: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = appCorner(18)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Field)
            .border(1.dp, AppColors.PanelBorder, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (LocalCardFixed.current) Modifier else Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onExpand))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(38.dp).clip(appCorner(11)).background(AppColors.AccentSoft)
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.2f), appCorner(11)),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = AppColors.Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("Другое"), color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Своя нейросеть по адресу"), color = AppColors.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                AppIcons.Chevron,
                null,
                tint = AppColors.Muted,
                modifier = Modifier.size(if (LocalCardFixed.current) 0.dp else 20.dp).rotate(androidx.compose.animation.core.animateFloatAsState(if (expanded) 90f else 0f, Motion.tween(260), label = "chev").value),
            )
        }
        AnimatedVisibility(visible = expanded || LocalCardFixed.current, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InputField(url, { url = it.trim(); error = null }, tr("Адрес: api.example.com/v1"), monospace = true)
                InputField(key, { key = it.trim(); error = null }, tr("API-ключ"), secret = true)
                InputField(title, { title = it }, tr("Название (необязательно)"))
                InputField(model, { model = it.trim() }, tr("Модель (необязательно)"), monospace = true)
                ActionButton(tr("Подключить"), enabled = url.isNotBlank(), busy = busy) {
                    busy = true
                    error = null
                    scope.launch {
                        ai.connectCustom(title, url, model, key)
                            .onSuccess {
                                title = ""; url = ""; key = ""; model = ""
                                onExpand()
                            }
                            .onFailure { error = it.message ?: tr("Не получилось") }
                        busy = false
                    }
                }
                val shown = remember { arrayOf("") }
                error?.let { shown[0] = it }
                Appear(error != null) { Text(shown[0], color = Bad, fontSize = 13.sp, lineHeight = 18.sp) }
                HintNote(tr("Подойдёт любой сервис с OpenAI-совместимым API"))
            }
        }
    }
}

private class LocalKind(val id: String, val title: String, val port: Int, val hint: String)

private val LocalKinds = listOf(
    LocalKind("ollama", "Ollama", 11434, tr("На компьютере запусти Ollama с OLLAMA_HOST=0.0.0.0. Телефон — в той же Wi-Fi сети")),
    LocalKind("lmstudio", "LM Studio", 1234, tr("На компьютере: Developer → Start Server и «Serve on Local Network». Телефон — в той же Wi-Fi сети")),
)

@Composable
private fun LocalCard(ai: AiManager, kind: LocalKind, expanded: Boolean, onExpand: () -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = appCorner(18)
    val probe = remember(kind.id) { AiProvider.custom(kind.id + "_probe", kind.title, "http://localhost", null) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Field)
            .border(1.dp, AppColors.PanelBorder, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (LocalCardFixed.current) Modifier else Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onExpand))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProviderIcon(probe, 38.dp)
            Column(Modifier.weight(1f)) {
                Text(kind.title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Локально, без ключа"), color = AppColors.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                AppIcons.Chevron,
                null,
                tint = AppColors.Muted,
                modifier = Modifier.size(if (LocalCardFixed.current) 0.dp else 20.dp).rotate(androidx.compose.animation.core.animateFloatAsState(if (expanded) 90f else 0f, Motion.tween(260), label = "chev").value),
            )
        }
        AnimatedVisibility(visible = expanded || LocalCardFixed.current, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InputField(url, { url = it.trim(); error = null }, tr("IP компьютера: 192.168.1.5"), monospace = true)
                InputField(model, { model = it.trim() }, tr("Модель (необязательно)"), monospace = true)
                ActionButton(tr("Подключить"), enabled = url.isNotBlank(), busy = busy) {
                    busy = true
                    error = null
                    scope.launch {
                        ai.connectCustom(kind.title, url, model, "", port = kind.port, kind = kind.id)
                            .onSuccess {
                                url = ""; model = ""
                                onExpand()
                            }
                            .onFailure { error = it.message ?: tr("Не получилось") }
                        busy = false
                    }
                }
                val shown = remember { arrayOf("") }
                error?.let { shown[0] = it }
                Appear(error != null) { Text(shown[0], color = Bad, fontSize = 13.sp, lineHeight = 18.sp) }
            }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = appCorner(18)
    val bg by animateColorAsState(if (selected) AppColors.Accent else Color.Transparent, label = "chip")
    Box(
        Modifier
            .height(36.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, onClick = onClick)
            .background(bg)
            .border(1.dp, if (selected) AppColors.Accent else AppColors.Line, shape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) AppColors.OnAccent else AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReturnSettings() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(com.flerty.wikiflerty.system.ReturnNotify.enabled(context)) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    SettingsGroup(tr("Возврат к книге")) {
        SettingSwitch(tr("Напомнить о книге"), on, hint = tr("Через 7 дней без чтения — на чём ты остановился"), icon = AppIcons.Bell) { v ->
            on = v
            com.flerty.wikiflerty.system.ReturnNotify.setEnabled(context, v)
            if (v && android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
