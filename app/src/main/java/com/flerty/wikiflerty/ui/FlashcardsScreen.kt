package com.flerty.wikiflerty.ui

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawWithContent
import com.flerty.wikiflerty.tr
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.DictionaryEntry
import com.flerty.wikiflerty.data.FlashcardPrefs
import com.flerty.wikiflerty.data.Grade
import com.flerty.wikiflerty.data.Srs
import com.flerty.wikiflerty.data.SrsState
import java.util.Locale
import kotlinx.coroutines.launch

private const val LEARN_AHEAD = 20 * 60_000L

data class StudyCounts(val new: Int, val learning: Int, val review: Int) {
    val total: Int get() = new + learning + review
}

object StudyQueue {
    fun build(entries: List<DictionaryEntry>, prefs: FlashcardPrefs, extraNew: Int = 0, now: Long = System.currentTimeMillis()): List<String> {
        val learning = entries.filter { it.srs.isLearning && it.srs.due <= now + LEARN_AHEAD }.sortedBy { it.srs.due }
        val review = entries.filter { it.srs.isReview && it.srs.due <= now }.sortedBy { it.srs.due }
        val fresh = entries.filter { it.srs.isNew }.sortedBy { it.createdAt }.take(prefs.newLeftToday() + extraNew)
        val queue = learning.map { it.id }.toMutableList()
        val reviews = review.map { it.id }.toMutableList()
        val news = fresh.map { it.id }.toMutableList()
        var i = 0
        while (reviews.isNotEmpty() || news.isNotEmpty()) {
            if (news.isNotEmpty() && (i % 4 == 3 || reviews.isEmpty())) queue += news.removeAt(0) else queue += reviews.removeAt(0)
            i++
        }
        return queue
    }

    fun counts(entries: List<DictionaryEntry>, prefs: FlashcardPrefs, now: Long = System.currentTimeMillis()) = StudyCounts(
        new = minOf(prefs.newLeftToday(), entries.count { it.srs.isNew }),
        learning = entries.count { it.srs.isLearning && it.srs.due <= now + LEARN_AHEAD },
        review = entries.count { it.srs.isReview && it.srs.due <= now },
    )

    fun nextDue(entries: List<DictionaryEntry>, now: Long = System.currentTimeMillis()): Long? =
        entries.filter { !it.srs.isNew && it.srs.due > now }.minOfOrNull { it.srs.due }
}

fun srsBadge(s: SrsState, now: Long = System.currentTimeMillis()): Pair<String, Color> = when {
    s.isNew -> tr("Новое") to AppColors.Info
    s.isLearning -> tr("Учу") to AppColors.Warn
    s.isMastered -> tr("Выучено") to AppColors.Good
    s.due <= now -> tr("Повторить") to AppColors.Warn
    else -> tr("через {0}", Srs.wait(s.due - now)) to AppColors.Muted
}

fun srsIcon(s: SrsState, now: Long = System.currentTimeMillis()): ImageVector = when {
    s.isNew -> AppIcons.Sparkle
    s.isLearning -> AppIcons.Bulb
    s.isMastered -> AppIcons.Check
    s.due <= now -> AppIcons.Rotate
    else -> AppIcons.Clock
}

private fun maskWord(text: String, word: String): String {
    val w = word.trim()
    if (w.isEmpty()) return text
    val stem = if (w.length > 5 && !w.contains(' ')) w.dropLast(2) else w
    return Regex("(?i)" + Regex.escape(stem) + "\\p{L}*").replace(text, "＿＿＿")
}

private fun highlightWord(text: String, word: String, color: Color): AnnotatedString {
    val w = word.trim()
    val stem = if (w.length > 5 && !w.contains(' ')) w.dropLast(2) else w
    val match = if (stem.isEmpty()) null else Regex("(?i)" + Regex.escape(stem) + "\\p{L}*").find(text)
    return buildAnnotatedString {
        if (match == null) {
            append(text)
        } else {
            append(text.substring(0, match.range.first))
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(match.value) }
            append(text.substring(match.range.last + 1))
        }
    }
}

private class WordSpeaker(context: Context, engine: String) {
    private var ready = false
    private val tts: TextToSpeech = if (engine.isBlank()) {
        TextToSpeech(context) { ready = it == TextToSpeech.SUCCESS }
    } else {
        TextToSpeech(context, { ready = it == TextToSpeech.SUCCESS }, engine)
    }

    fun speak(text: String) {
        if (!ready) return
        val cyrillic = text.any { it in 'Ѐ'..'ӿ' }
        runCatching { tts.language = if (cyrillic) Locale.forLanguageTag("ru") else Locale.ENGLISH }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word")
    }

    fun shutdown() = runCatching { tts.shutdown() }
}

private class Undo(val id: String, val before: SrsState, val queue: List<String>, val answered: Int, val correct: Int, val wasNew: Boolean)

@Composable
fun FlashcardSession(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val studied = remember { mutableListOf<String>() }
    val finish: () -> Unit = {
        if (studied.isNotEmpty()) DeckDone.words = studied.distinct().take(4)
        onClose()
    }
    FlashcardSessionBody(finish, studied, modifier)
}

object DeckDone {
    var words by mutableStateOf<List<String>>(emptyList())
}

@Composable
private fun FlashcardSessionBody(onClose: () -> Unit, studied: MutableList<String>, modifier: Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val entries by app.dictionary.entries.collectAsStateWithLifecycle()
    val prefs by app.flashcards.prefs.collectAsStateWithLifecycle()
    val readerSettings by app.readerSettings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val queue = remember { mutableStateListOf<String>().apply { addAll(StudyQueue.build(app.dictionary.entries.value, app.flashcards.prefs.value)) } }
    var flippedId by remember { mutableStateOf<String?>(null) }
    var answered by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var undo by remember { mutableStateOf<Undo?>(null) }
    var extraNew by remember { mutableIntStateOf(0) }
    var lastGrade by remember { mutableStateOf<Grade?>(null) }
    val feedback = LocalFeedback.current
    val speaker = remember { WordSpeaker(context, readerSettings.ttsEngine) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    BackHandler(onBack = onClose)

    val byId = remember(entries) { entries.associateBy { it.id } }
    LaunchedEffect(byId) { queue.removeAll { it !in byId } }
    val current = queue.firstOrNull()?.let { byId[it] }

    fun answer(entry: DictionaryEntry, grade: Grade) {
        app.achievements.event("cards")
        val now = System.currentTimeMillis()
        val before = entry.srs
        val after = Srs.next(before, grade, now)
        undo = Undo(entry.id, before, queue.toList(), answered, correct, before.isNew)
        scope.launch { app.dictionary.saveReview(entry.id, after) }
        val ok = grade != Grade.Again
        app.flashcards.recordAnswer(ok, wasNew = before.isNew)
        if (ok) studied += entry.word
        answered++
        if (ok) correct++
        lastGrade = grade
        if (grade == Grade.Easy && Motion.enabled) feedback?.play(FeedbackSound.FxCard)
        queue.removeAt(0)
        if (after.step >= 0 && after.due - now <= LEARN_AHEAD) {
            val position = if (after.due - now <= 2 * 60_000L) 3 else 7
            queue.add(minOf(position, queue.size), entry.id)
        }
        flippedId = null
    }

    fun undoLast() {
        val u = undo ?: return
        scope.launch { app.dictionary.saveReview(u.id, u.before) }
        app.flashcards.update { p ->
            val today = java.time.LocalDate.now().toString()
            val (n, okCount) = p.history[today] ?: (0 to 0)
            val wasCorrect = correct > u.correct
            p.copy(
                history = p.history + (today to (maxOf(0, n - 1) to maxOf(0, okCount - if (wasCorrect) 1 else 0))),
                newCount = if (u.wasNew && p.newDay == today) maxOf(0, p.newCount - 1) else p.newCount,
            )
        }
        lastGrade = null
        queue.clear()
        queue.addAll(u.queue)
        answered = u.answered
        correct = u.correct
        flippedId = u.id
        undo = null
    }

    val now = System.currentTimeMillis()
    val newLeft = queue.count { byId[it]?.srs?.isNew == true }
    val learnLeft = queue.count { byId[it]?.srs?.isLearning == true }
    val reviewLeft = queue.count { byId[it]?.srs?.isReview == true }

    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(AppIcons.Close, tr("Закончить"), onClose)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(tr("Карточки"), color = AppColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                RollingText(if (queue.isEmpty()) tr("Готово") else tr("Осталось {0}", queue.size)) {
                    Text(it, color = AppColors.Muted, fontSize = 12.sp)
                }
            }
            AnimatedVisibility(visible = undo != null) {
                RoundButton(AppIcons.Back, tr("Отменить последний ответ")) { undoLast() }
            }
        }

        val lastCard = remember { mutableStateOf<DictionaryEntry?>(null) }
        if (current != null) lastCard.value = current
        AnimatedContent(
            targetState = current == null,
            transitionSpec = {
                (fadeIn(Motion.tween(320, 100)) + androidx.compose.animation.scaleIn(Motion.tween(380), initialScale = 0.94f))
                    .togetherWith(fadeOut(Motion.fade(160)) + androidx.compose.animation.scaleOut(Motion.tween(220), targetScale = 0.97f))
            },
            label = "study-done",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { done ->
        if (done) {
            FinishedView(
                answered = answered,
                correct = correct,
                entries = entries,
                moreNewAvailable = entries.count { it.srs.isNew } > 0,
                onMoreNew = {
                    extraNew += 10
                    queue.addAll(StudyQueue.build(app.dictionary.entries.value, app.flashcards.prefs.value, extraNew).filterNot { it in queue })
                },
                onClose = onClose,
                modifier = Modifier.fillMaxSize(),
            )
        } else if ((current ?: lastCard.value) != null) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StudyBody(
                current = current ?: lastCard.value!!,
                byId = byId,
                queue = queue,
                answered = answered,
                prefs = prefs,
                flippedId = flippedId,
                speaker = speaker,
                onFlip = { flippedId = it },
                onAnswer = { entry, grade -> answer(entry, grade) },
                easy = lastGrade == Grade.Easy,
                newLeft = newLeft,
                learnLeft = learnLeft,
                reviewLeft = reviewLeft,
                now = now,
            )
            }
        }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.StudyBody(
    current: DictionaryEntry,
    byId: Map<String, DictionaryEntry>,
    queue: List<String>,
    answered: Int,
    prefs: FlashcardPrefs,
    flippedId: String?,
    speaker: WordSpeaker,
    onFlip: (String?) -> Unit,
    onAnswer: (DictionaryEntry, Grade) -> Unit,
    easy: Boolean,
    newLeft: Int,
    learnLeft: Int,
    reviewLeft: Int,
    now: Long,
) {
    run {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CountChip(tr("Новые"), newLeft, AppColors.Info, AppIcons.Sparkle, Modifier.weight(1f))
            CountChip(tr("Учу"), learnLeft, AppColors.Warn, AppIcons.Bulb, Modifier.weight(1f))
            CountChip(tr("Повтор"), reviewLeft, AppColors.Good, AppIcons.Rotate, Modifier.weight(1f))
        }
        val total = answered + queue.size
        val done by animateFloatAsState(if (total == 0) 0f else answered.toFloat() / total, Motion.tween(420), label = "study-progress")
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(AppColors.Line)) {
            Box(Modifier.fillMaxWidth(done.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(AppColors.Accent))
        }

        val reverse = when (prefs.direction) {
            "meaning" -> true
            "mixed" -> (current.id.hashCode() + current.srs.reps) % 2 != 0
            else -> false
        }
        AnimatedContent(
            targetState = current.id,
            transitionSpec = {
                if (easy) {
                    (androidx.compose.animation.scaleIn(Motion.tween(360, 140), initialScale = 0.92f) + fadeIn(Motion.tween(300, 140)))
                        .togetherWith(slideOutHorizontally(tween(Motion.ms(460), easing = androidx.compose.animation.core.FastOutLinearInEasing)) { it + it / 4 } + fadeOut(tween(Motion.ms(420), Motion.ms(60))))
                } else {
                    (slideInHorizontally(Motion.tween(280)) { it / 3 } + fadeIn(Motion.fade(220)))
                        .togetherWith(slideOutHorizontally(Motion.tween(240)) { -it / 3 } + fadeOut(Motion.fade(180)))
                }
            },
            label = "card",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { id ->
            val leaving by transition.animateFloat(transitionSpec = { tween(Motion.ms(460), easing = androidx.compose.animation.core.FastOutLinearInEasing) }, label = "card-leave") {
                if (it == androidx.compose.animation.EnterExitState.PostExit && easy) 1f else 0f
            }
            val trail = AppColors.Good
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    rotationZ = 16f * leaving
                    translationY = -size.height * 0.08f * leaving
                }.drawBehind {
                    if (leaving > 0.01f) {
                        val w = size.width * 0.9f * leaving
                        drawRoundRect(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, trail.copy(alpha = 0.45f * (1f - leaving * 0.6f))), startX = -w, endX = 0f),
                            topLeft = androidx.compose.ui.geometry.Offset(-w, size.height * 0.18f),
                            size = androidx.compose.ui.geometry.Size(w, size.height * 0.64f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(40f, 40f),
                        )
                    }
                },
            ) {
            byId[id]?.let { entry ->
            LaunchedEffect(id) { if (prefs.autoSpeak && !reverse) speaker.speak(entry.word) }
            FlipCard(
                entry = entry,
                flipped = flippedId == id,
                reverse = reverse,
                onFlip = {
                    onFlip(if (flippedId == id) null else id)
                    if (flippedId != id && reverse && prefs.autoSpeak) speaker.speak(entry.word)
                },
                onSpeak = { speaker.speak(entry.word) },
            )
            }
            }
        }

        AnimatedContent(
            targetState = flippedId == current.id,
            transitionSpec = {
                (fadeIn(Motion.tween(240, 90)) + slideInVertically(Motion.tween(300)) { it / 3 })
                    .togetherWith(fadeOut(Motion.fade(140)) + slideOutVertically(Motion.tween(220)) { -it / 4 })
            },
            label = "answer-row",
        ) { flipped ->
        if (!flipped) {
            val shape = appCorner(18)
            Box(
                Modifier.fillMaxWidth().padding(bottom = 40.dp).heightIn(min = 56.dp)
                    .liveClick(shape, sound = FeedbackSound.Page, pressedScale = 0.97f) { onFlip(current.id) }
                    .accentHighlight(shape),
                contentAlignment = Alignment.Center,
            ) { ActionLabel(tr("Показать ответ"), accentContent, fontSize = 16.sp) }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradeButton(tr("Снова"), Srs.label(current.srs, Grade.Again, now), AppColors.Bad, Modifier.weight(1f)) { onAnswer(current, Grade.Again) }
                GradeButton(tr("Трудно"), Srs.label(current.srs, Grade.Hard, now), AppColors.Warn, Modifier.weight(1f)) { onAnswer(current, Grade.Hard) }
                GradeButton(tr("Хорошо"), Srs.label(current.srs, Grade.Good, now), AppColors.Good, Modifier.weight(1f)) { onAnswer(current, Grade.Good) }
                GradeButton(tr("Легко"), Srs.label(current.srs, Grade.Easy, now), AppColors.Accent, Modifier.weight(1f), filled = true) { onAnswer(current, Grade.Easy) }
            }
        }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = AppColors.Text, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun CountChip(label: String, count: Int, color: Color, icon: ImageVector, modifier: Modifier = Modifier) {
    TagPill(label, icon, color, modifier, count = count, wide = true)
}

@Composable
private fun GradeButton(title: String, wait: String, color: Color, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
    val shape = appCorner(18)
    Column(
        modifier
            .heightIn(min = 60.dp)
            .liveClick(shape, sound = FeedbackSound.Check, pressedScale = 0.93f, onClick = onClick)
            .background(if (filled) color else color.copy(alpha = 0.14f))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            title,
            color = if (filled) AppColors.OnAccent else color,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
        )
        Text(wait, color = if (filled) AppColors.OnAccent.copy(alpha = 0.8f) else AppColors.Muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun FlipCard(entry: DictionaryEntry, flipped: Boolean, reverse: Boolean, onFlip: () -> Unit, onSpeak: () -> Unit) {
    val rotation = animateFloatAsState(if (flipped) 180f else 0f, Motion.tween(420), label = "flip")
    val back by remember { androidx.compose.runtime.derivedStateOf { rotation.value > 90f } }
    val shape = appCorner(26)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationY = rotation.value
                cameraDistance = 14f * density
            }
            .liveClick(shape, sound = FeedbackSound.Page, pressedScale = 0.99f, onClick = onFlip)
            .fieldSurface(shape),
    ) {
        if (!back) {
            CardFront(entry, reverse, onSpeak)
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { CardBack(entry, onSpeak) }
        }
    }
}

@Composable
private fun SpeakButton(onSpeak: () -> Unit) {
    Box(
        Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Voice, onClick = onSpeak).background(AppColors.Accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Sound, tr("Произнести"), tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun CardFront(entry: DictionaryEntry, reverse: Boolean, onSpeak: () -> Unit) {
    var hint by remember(entry.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            if (reverse) tr("Какое это слово?") else tr("Что это значит?"),
            color = AppColors.Muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            LiveColumn(
                Modifier.fillMaxWidth().revealScroll(),
                spacing = 14.dp,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (reverse) {
                    val masked = remember(entry.definition, entry.word) { maskWord(markdown(entry.definition).text, entry.word).take(320) }
                    Text(
                        masked,
                        color = AppColors.Text,
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 9,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Appear(hint) {
                        Text(
                            tr("{0}… · букв: {1}", entry.word.trim().take(1), entry.word.trim().length),
                            color = AppColors.Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Text(
                        entry.word,
                        color = AppColors.Text,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 32.sp, stepSize = 1.sp),
                    )
                    SpeakButton(onSpeak)
                    Appear(hint && entry.context.isNotBlank()) {
                        Text(
                            highlightWord("«${entry.context.take(260)}»", entry.word, AppColors.Accent),
                            color = AppColors.Muted,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        val canHint = reverse || entry.context.isNotBlank()
        val tagged = entry.bookId != null || entry.bookTitle != null
        if (canHint || tagged) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Appear(canHint && !hint) {
                Box(Modifier.fillMaxWidth().padding(bottom = if (tagged) 14.dp else 0.dp), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.liveClick(appCorner(12), sound = FeedbackSound.Expand) { hint = true }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(if (reverse) AppIcons.Bulb else AppIcons.Eye, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                        Text(
                            if (reverse) tr("Подсказка") else tr("Показать в книге"),
                            color = AppColors.Accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (tagged) {
                Spacer(Modifier.height(16.dp))
                BookTag(entry.bookId, entry.bookTitle, coverWidth = 28.dp)
            }
        }
    }
}

@Composable
private fun CardBack(entry: DictionaryEntry, onSpeak: () -> Unit) {
    Column(
        Modifier.fillMaxSize().revealScroll().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.word,
                color = AppColors.Text,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            SpeakButton(onSpeak)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Line))
        val definition = remember(entry.definition) { markdown(entry.definition) }
        Text(definition, color = AppColors.Text, fontSize = 15.sp, lineHeight = 22.sp)
        if (entry.context.isNotBlank()) {
            Column(
                Modifier.fillMaxWidth().clip(appCorner(14)).background(AppColors.Shade.copy(alpha = 0.05f)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val accent = AppColors.Accent
                Text(
                    remember(entry.context, entry.word, accent) { highlightWord("«${entry.context}»", entry.word, accent) },
                    color = AppColors.Text.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
        if (entry.bookId != null || entry.bookTitle != null) BookTag(entry.bookId, entry.bookTitle, coverWidth = 28.dp)
    }
}

@Composable
internal fun FinishedView(
    answered: Int,
    correct: Int,
    entries: List<DictionaryEntry>,
    moreNewAvailable: Boolean,
    onMoreNew: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val mastered = entries.count { it.srs.isMastered }
    val next = StudyQueue.nextDue(entries)
    Column(
        modifier.fillMaxWidth().revealScroll().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(AppColors.Good.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Check, null, tint = AppColors.Good, modifier = Modifier.size(40.dp)) }
        Text(
            if (answered > 0) tr("На сегодня всё!") else tr("Повторять пока нечего"),
            color = AppColors.Text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            next?.let { tr("Следующие слова — через {0}", Srs.wait(it - System.currentTimeMillis())) } ?: tr("Добавляй слова из книг — они появятся здесь"),
            color = AppColors.Muted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        StatPanel(
            null,
            listOf(
                StatCell(tr("Ответов"), answered.toString(), icon = AppIcons.Check),
                StatCell(tr("Верно"), if (answered > 0) "${correct * 100 / answered}%" else "—", icon = AppIcons.Target),
                StatCell(tr("Выучено"), mastered.toString(), icon = AppIcons.StarFilled),
            ),
            columns = 3,
        )
        if (moreNewAvailable) {
            val shape = appCorner(16)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    .liveClick(shape, sound = FeedbackSound.Open, onClick = onMoreNew)
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.4f), shape),
                contentAlignment = Alignment.Center,
            ) { ActionLabel(tr("Ещё 10 новых слов"), AppColors.Accent, fontSize = 15.sp) }
        }
        val shape = appCorner(16)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .liveClick(shape, sound = FeedbackSound.Close, onClick = onClose)
                .accentHighlight(shape),
            contentAlignment = Alignment.Center,
        ) { ActionLabel(tr("К словарю"), accentContent, fontSize = 16.sp) }
    }
}

@Composable
fun StudyCard(entries: List<DictionaryEntry>, onStart: () -> Unit, onSettings: () -> Unit, onAdd: (() -> Unit)? = null) {
    val app = LocalContext.current.applicationContext as App
    val prefs by app.flashcards.prefs.collectAsStateWithLifecycle()
    val counts = remember(entries, prefs) { StudyQueue.counts(entries, prefs) }
    val mastered = remember(entries) { entries.count { it.srs.isMastered } }
    val today = prefs.history[java.time.LocalDate.now().toString()]?.first ?: 0
    val shape = appCorner(22)
    val deck = DeckDone.words
    var flying by remember { mutableStateOf(emptyList<String>()) }
    val deckTrigger = rememberCelebration(deck, enabled = deck.isNotEmpty()) {
        flying = deck
        DeckDone.words = emptyList()
        true
    }
    val deckRun = celebrationRun(deckTrigger, 2600, 250, FeedbackSound.FxDeck)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val cardFill = AppColors.Panel
    val cardLine = AppColors.PanelBorder
    val ink = AppColors.Text
    var buttonRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var cardRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardRoot = it.positionInRoot() }
            .fieldSurface(shape)
            .drawWithContent {
                drawContent()
                val buttonCenter = buttonRoot - cardRoot
                val p = deckRun.value
                if (p >= 1f || flying.isEmpty()) return@drawWithContent
                flying.forEachIndexed { i, word ->
                    val q = phase(p, i * 0.08f, 0.42f + i * 0.08f)
                    if (q <= 0f) return@forEachIndexed
                    val fade = 1f - phase(p, 0.5f, 0.6f)
                    if (fade <= 0f) return@forEachIndexed
                    val k = if (q < 0.5f) 4f * q * q * q else 1f - (-2f * q + 2f).let { it * it * it } / 2f
                    val start = androidx.compose.ui.geometry.Offset(size.width * (0.3f + 0.13f * i), size.height + 160.dp.toPx() + i * 40.dp.toPx())
                    val end = buttonCenter + androidx.compose.ui.geometry.Offset(0f, -i * 3.dp.toPx())
                    val pos = start + (end - start) * k - androidx.compose.ui.geometry.Offset(0f, kotlin.math.sin(k * Math.PI.toFloat()) * 70.dp.toPx())
                    val w = 96.dp.toPx()
                    val h = 52.dp.toPx()
                    rotate((1f - k) * (if (i % 2 == 0) -22f else 22f), pos) {
                        drawRoundRect(cardFill.copy(alpha = fade), androidx.compose.ui.geometry.Offset(pos.x - w / 2, pos.y - h / 2), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
                        drawRoundRect(cardLine.copy(alpha = fade), androidx.compose.ui.geometry.Offset(pos.x - w / 2, pos.y - h / 2), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                        val layout = measurer.measure(word.take(12), androidx.compose.ui.text.TextStyle(color = ink.copy(alpha = fade), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        drawText(layout, topLeft = androidx.compose.ui.geometry.Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
                    }
                }
                val burst = phase(p, 0.5f, 0.95f)
                if (burst > 0f && burst < 1f) {
                    for (i in 0 until 10) {
                        val a = -Math.PI.toFloat() * (0.15f + 0.7f * i / 9f)
                        val d = (30f + 120f * burst) * density
                        drawStar(buttonCenter + androidx.compose.ui.geometry.Offset(kotlin.math.cos(a) * d * 1.4f, kotlin.math.sin(a) * d), 7.dp.toPx() * (1f - burst * 0.4f), (if (i % 3 == 0) Color.White else CelebrateGold).copy(alpha = 1f - burst), burst * 4f)
                    }
                }
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Сегодня повторить"), color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                RollingText(tr("Выучено {0}/{1}", mastered, entries.size) + if (today > 0) tr(" · сегодня {0}", today) else "") {
                    Text(it, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1)
                }
            }
            Box(
                Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Sheet, onClick = onSettings).background(AppColors.Shade.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Options, tr("Настройки карточек"), tint = AppColors.Text, modifier = Modifier.size(18.dp)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountChip(tr("Новые"), counts.new, AppColors.Info, AppIcons.Sparkle, Modifier.weight(1f))
            CountChip(tr("Учу"), counts.learning, AppColors.Warn, AppIcons.Bulb, Modifier.weight(1f))
            CountChip(tr("Повтор"), counts.review, AppColors.Good, AppIcons.Rotate, Modifier.weight(1f))
        }
        val button = appCorner(16)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val learned = deckRun.value.let { it > 0.5f && it < 0.97f }
            Box(
                Modifier.weight(1f).heightIn(min = 50.dp)
                    .onGloballyPositioned { buttonRoot = it.positionInRoot() + androidx.compose.ui.geometry.Offset(it.size.width / 2f, it.size.height / 2f) }
                    .liveClick(button, sound = FeedbackSound.Play, pressedScale = 0.97f, onClick = onStart)
                    .accentHighlight(button),
                contentAlignment = Alignment.Center,
            ) {
                Morph(learned, contentAlignment = Alignment.Center) { ok ->
                    if (ok) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(button).background(AppColors.Good),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Выучено"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    } else {
                        Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(AppIcons.Play, null, tint = accentContent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (counts.total > 0) tr("Учить · {0}", counts.total) else tr("Повторять пока нечего"),
                                color = accentContent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (onAdd != null) {
                Box(
                    Modifier.size(50.dp).liveClick(button, sound = FeedbackSound.Add, pressedScale = 0.92f, onClick = onAdd)
                        .clip(button).background(AppColors.Accent.copy(alpha = 0.14f)).border(1.dp, AppColors.Accent.copy(alpha = 0.5f), button),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Plus, tr("Добавить своё слово"), tint = AppColors.Accent, modifier = Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable
fun OwnWordSheet(initial: String = "", onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var word by remember { mutableStateOf(initial) }
    var meaning by remember { mutableStateOf("") }
    AppSheet(onDismiss, title = tr("Своё слово")) {
        val close = sheetClose(onDismiss)
        InputField(word, { word = it.take(80) }, tr("Слово или выражение"), icon = AppIcons.TextSize, multiline = true)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 120.dp).fieldSurface(appCorner(16)).padding(14.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                meaning,
                { meaning = it.take(2000) },
                textStyle = androidx.compose.ui.text.TextStyle(color = AppColors.Text, fontSize = 15.sp, lineHeight = 21.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(AppColors.Accent),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (meaning.isEmpty()) Text(tr("Определение своими словами"), color = AppColors.Faint, fontSize = 15.sp)
                    inner()
                },
            )
        }
        val ready = word.isNotBlank() && meaning.isNotBlank()
        AppButton(tr("Добавить"), primary = ready, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Success) {
            if (!ready) return@AppButton
            WordArrival.word = word.trim()
            WordArrival.at = System.currentTimeMillis()
            scope.launch { app.dictionary.add(word, meaning, "", null, null, null) }
            close()
        }
    }
}

private fun Color.compositeOverField(): Color = androidx.compose.ui.graphics.Color(
    red = red * alpha + AppColors.Field.red * (1 - alpha),
    green = green * alpha + AppColors.Field.green * (1 - alpha),
    blue = blue * alpha + AppColors.Field.blue * (1 - alpha),
)

@Composable
fun FlashcardSettingsSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val prefs by app.flashcards.prefs.collectAsStateWithLifecycle()
    AppSheet(onDismiss, title = tr("Карточки")) {
        SettingsGroup(null) {
            NumberRow(tr("Новых слов в день"), prefs.newPerDay, tr("сл."), 1..300, AppIcons.Plus) { v -> app.flashcards.update { it.copy(newPerDay = v) } }
            PickerRow(
                label = tr("Направление"),
                icon = AppIcons.Translate,
                options = listOf(
                    PickerOption("word", tr("Слово → значение"), tr("Видишь слово, вспоминаешь смысл")),
                    PickerOption("meaning", tr("Значение → слово"), tr("Видишь объяснение, вспоминаешь слово")),
                    PickerOption("mixed", tr("Вперемешку"), tr("Оба способа по очереди")),
                ),
                selectedId = prefs.direction,
            ) { id -> app.flashcards.update { it.copy(direction = id) } }
            SettingSwitch(tr("Произносить слово"), prefs.autoSpeak, hint = tr("Голосом из «Чтения вслух»"), icon = AppIcons.Sound) { v ->
                app.flashcards.update { it.copy(autoSpeak = v) }
            }
        }
    }
}
