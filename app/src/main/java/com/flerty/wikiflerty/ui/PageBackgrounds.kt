package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface BgLayer {
    data class Glow(val x: Float, val y: Float, val r: Float, val color: String, val alpha: Float, val inner: Float = 0f) : BgLayer
    data class Vignette(val color: String, val alpha: Float, val inner: Float = 0.55f) : BgLayer
    data class Fade(val angle: Int, val from: String, val fromAlpha: Float, val to: String, val toAlpha: Float, val start: Float = 0f) : BgLayer
    data class Dots(val step: Float, val size: Float, val color: String, val alpha: Float, val dx: Float = 0f, val dy: Float = 0f) : BgLayer
    data class Lines(val angle: Int, val step: Float, val width: Float, val color: String, val alpha: Float) : BgLayer
    data class Rings(val x: Float, val y: Float, val step: Float, val width: Float, val color: String, val alpha: Float) : BgLayer
    data class Rays(val x: Float, val y: Float, val count: Int, val color: String, val alpha: Float) : BgLayer
    data class Spots(val spots: List<Spot>, val alpha: Float, val ring: Boolean = false) : BgLayer
}

data class Spot(val x: Float, val y: Float, val r: Float, val color: String)

data class PageBg(val id: String, val title: String, val layers: List<BgLayer>)

object PageBackgrounds {
    private fun stars(seed: Int, n: Int, color: String, rMin: Float, rMax: Float, top: Float = 0f, bottom: Float = 1f): List<Spot> {
        val rnd = kotlin.random.Random(seed)
        return List(n) { Spot(rnd.nextFloat(), top + rnd.nextFloat() * (bottom - top), rMin + rnd.nextFloat() * (rMax - rMin), color) }
    }

    private val all: Map<String, List<PageBg>> = mapOf(
        "library" to listOf(
            PageBg("library.parchment", tr("Пергамент"), listOf(BgLayer.Vignette("#8A5A1E", 0.24f, 0.5f), BgLayer.Glow(0.5f, 0.4f, 0.7f, "#F3D9A0", 0.07f))),
            PageBg("library.leather", tr("Кожаный переплёт"), listOf(BgLayer.Dots(5f, 1.4f, "fg", 0.05f), BgLayer.Dots(5f, 1.1f, "#5A3414", 0.08f, 2.5f, 2.5f), BgLayer.Vignette("#000000", 0.28f, 0.45f))),
            PageBg("library.map", tr("Старая карта"), listOf(BgLayer.Lines(45, 26f, 1f, "acc", 0.09f), BgLayer.Lines(-45, 26f, 1f, "acc", 0.09f), BgLayer.Vignette("#8A5A1E", 0.2f))),
            PageBg("library.candle", tr("При свече"), listOf(BgLayer.Glow(0.5f, 0f, 0.95f, "#FFB347", 0.16f), BgLayer.Fade(180, "#000000", 0f, "#000000", 0.16f, 0.55f))),
            PageBg("library.marble", tr("Мраморная бумага"), listOf(BgLayer.Lines(115, 96f, 3f, "fg", 0.045f), BgLayer.Lines(62, 150f, 2f, "acc", 0.06f), BgLayer.Lines(20, 210f, 1.5f, "fg", 0.035f))),
        ),
        "zen" to listOf(
            PageBg("zen.rice", tr("Рисовая бумага"), listOf(BgLayer.Lines(90, 10f, 1f, "fg", 0.03f), BgLayer.Lines(0, 13f, 1f, "fg", 0.022f))),
            PageBg("zen.bamboo", tr("Бамбук"), listOf(BgLayer.Lines(90, 140f, 7f, "#7D9A5A", 0.1f), BgLayer.Lines(0, 180f, 2f, "#7D9A5A", 0.08f))),
            PageBg("zen.sakura", tr("Сакура"), listOf(BgLayer.Glow(0.9f, 0.08f, 0.35f, "#F2B7C0", 0.24f), BgLayer.Glow(0.06f, 0.94f, 0.28f, "#F2B7C0", 0.2f), BgLayer.Spots(stars(7, 14, "#F2B7C0", 2f, 4f), 0.3f))),
            PageBg("zen.garden", tr("Каменный сад"), listOf(BgLayer.Rings(0.82f, 0.88f, 9f, 1f, "fg", 0.06f))),
            PageBg("zen.ink", tr("Тушь"), listOf(BgLayer.Glow(0.12f, 0.08f, 0.75f, "fg", 0.07f), BgLayer.Glow(0.92f, 0.96f, 0.55f, "fg", 0.05f))),
        ),
        "comic" to listOf(
            PageBg("comic.halftone", tr("Растровые точки"), listOf(BgLayer.Dots(10f, 2.4f, "acc", 0.13f))),
            PageBg("comic.rays", tr("Лучи"), listOf(BgLayer.Rays(1f, 0f, 36, "acc", 0.07f))),
            PageBg("comic.grid", tr("Тетрадь в клетку"), listOf(BgLayer.Lines(0, 14f, 1f, "#5AA0E0", 0.13f), BgLayer.Lines(90, 14f, 1f, "#5AA0E0", 0.13f))),
            PageBg("comic.kraft", tr("Крафт"), listOf(BgLayer.Dots(5f, 1f, "fg", 0.06f), BgLayer.Vignette("#B98A4A", 0.16f))),
            PageBg("comic.city", tr("Ночной город"), listOf(BgLayer.Fade(180, "#FF3B3B", 0f, "#FF3B3B", 0.13f, 0.6f), BgLayer.Dots(10f, 2f, "acc", 0.07f))),
        ),
        "news" to listOf(
            PageBg("news.paper", tr("Газетная бумага"), listOf(BgLayer.Dots(4f, 0.8f, "fg", 0.07f))),
            PageBg("news.columns", tr("Колонки"), listOf(BgLayer.Lines(90, 180f, 1f, "fg", 0.08f), BgLayer.Lines(0, 360f, 1f, "fg", 0.06f))),
            PageBg("news.old", tr("Старый выпуск"), listOf(BgLayer.Vignette("#B49A5E", 0.24f, 0.45f), BgLayer.Dots(4f, 0.8f, "fg", 0.05f))),
            PageBg("news.ruled", tr("Линовка"), listOf(BgLayer.Lines(0, 16f, 1f, "#C8102E", 0.08f))),
            PageBg("news.evening", tr("Вечерний выпуск"), listOf(BgLayer.Fade(180, "#000000", 0f, "#000000", 0.18f, 0.3f), BgLayer.Dots(4f, 0.7f, "fg", 0.05f))),
        ),
        "sea" to listOf(
            PageBg("sea.deep", tr("Глубина"), listOf(BgLayer.Fade(180, "#001A2A", 0f, "#001A2A", 0.35f, 0.2f))),
            PageBg("sea.lagoon", tr("Лагуна"), listOf(BgLayer.Glow(0.3f, 0.04f, 0.85f, "#45E6CF", 0.14f))),
            PageBg("sea.sand", tr("Песок"), listOf(BgLayer.Dots(6f, 1.2f, "#C2A26A", 0.16f), BgLayer.Fade(180, "#E5D4AA", 0f, "#E5D4AA", 0.14f, 0.5f))),
            PageBg("sea.bubbles", tr("Пузырьки"), listOf(BgLayer.Spots(stars(11, 18, "acc", 3f, 9f), 0.22f, ring = true))),
            PageBg("sea.coral", tr("Кораллы"), listOf(BgLayer.Glow(1f, 1f, 0.65f, "#FF8A7A", 0.18f), BgLayer.Glow(0f, 1f, 0.55f, "#FFB36B", 0.14f))),
        ),
        "clay" to listOf(
            PageBg("clay.pastel", tr("Пастель"), listOf(BgLayer.Fade(160, "#FFB6D0", 0.12f, "#B9A6FF", 0.12f))),
            PageBg("clay.confetti", tr("Конфетти"), listOf(BgLayer.Dots(22f, 3f, "#FF8FB6", 0.22f), BgLayer.Dots(22f, 3f, "#8AD09A", 0.22f, 11f, 11f))),
            PageBg("clay.mint", tr("Мятный"), listOf(BgLayer.Glow(0.85f, 0f, 0.85f, "#7EE8B5", 0.18f))),
            PageBg("clay.prints", tr("Отпечатки"), listOf(BgLayer.Rings(0.7f, 0.3f, 6f, 1f, "acc", 0.07f))),
            PageBg("clay.dusk", tr("Сумерки"), listOf(BgLayer.Fade(160, "#7A5CFF", 0.14f, "#FF7AB6", 0.08f))),
        ),
        "newyear" to listOf(
            PageBg("newyear.frost", tr("Иней"), listOf(BgLayer.Glow(0.5f, 0f, 0.75f, "snow", 0.16f), BgLayer.Spots(stars(3, 16, "snow", 1f, 2.2f), 0.35f))),
            PageBg("newyear.snow", tr("Снегопад"), listOf(BgLayer.Dots(26f, 2f, "snow", 0.3f), BgLayer.Dots(19f, 1.5f, "snow", 0.22f, 9f, 6f))),
            PageBg("newyear.pine", tr("Хвоя"), listOf(BgLayer.Glow(0f, 0f, 0.65f, "#2F6B4A", 0.26f), BgLayer.Glow(1f, 1f, 0.55f, "#2F6B4A", 0.2f))),
            PageBg(
                "newyear.lights",
                tr("Гирлянда"),
                listOf(
                    BgLayer.Fade(180, "#FFD36B", 0.08f, "#FFD36B", 0f, 0f),
                    BgLayer.Spots((0 until 9).map { i -> Spot(0.06f + i * 0.11f, if (i % 2 == 0) 0.012f else 0.022f, 3f, listOf("#F25C5C", "#FFD36B", "#6BD3FF", "#8AFF9A")[i % 4]) }, 0.9f),
                ),
            ),
            PageBg("newyear.night", tr("Зимняя ночь"), listOf(BgLayer.Fade(180, "#1E2A50", 0.2f, "#1E2A50", 0f, 0f), BgLayer.Spots(stars(21, 26, "snow", 0.8f, 1.8f, 0f, 0.6f), 0.55f))),
        ),
    )

    fun forKit(kit: String): List<PageBg> = all[kit].orEmpty()

    fun find(id: String): PageBg? = all.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.id == id } }

    fun active(): PageBg? {
        val id = AppStyle.tune.pageBg
        if (id.isEmpty()) return null
        return forKit(AppStyle.kit.id).firstOrNull { it.id == id }
    }

    private fun resolve(token: String, fg: Long, acc: Long, light: Boolean): Long = when (token) {
        "fg" -> fg
        "acc" -> acc
        "snow" -> if (light) 0xFF8FA9C9 else 0xFFFFFFFF
        else -> (android.graphics.Color.parseColor(token).toLong() and 0xFFFFFFFFL)
    }

    private fun rgba(c: Long, a: Float): String =
        "rgba(${(c shr 16) and 0xFF},${(c shr 8) and 0xFF},${c and 0xFF},${"%.3f".format(java.util.Locale.US, a.coerceIn(0f, 1f))})"

    fun css(bg: PageBg, fg: Long, acc: Long, light: Boolean, top: Float = 0f, extra: Float = 0f): String {
        val k = if (light) 0.85f else 1f
        val layers = mutableListOf<String>()
        val box = if (top == 0f && extra == 0f) "0 0/100% 100%" else "0 ${px(-top)}/100% calc(100% + ${px(extra)})"
        bg.layers.forEach { l ->
            when (l) {
                is BgLayer.Glow -> {
                    val c = resolve(l.color, fg, acc, light)
                    layers += "radial-gradient(circle at ${pct(l.x)} ${pct(l.y)},${rgba(c, l.alpha * k)} ${pct(l.inner)},${rgba(c, 0f)} ${(l.r * 100).toInt()}vmax) $box no-repeat"
                }
                is BgLayer.Vignette -> {
                    val c = resolve(l.color, fg, acc, light)
                    layers += "radial-gradient(ellipse at 50% 50%,${rgba(c, 0f)} ${pct(l.inner)},${rgba(c, l.alpha * k)} 100%) $box no-repeat"
                }
                is BgLayer.Fade -> {
                    val a = resolve(l.from, fg, acc, light)
                    val b = resolve(l.to, fg, acc, light)
                    layers += "linear-gradient(${l.angle}deg,${rgba(a, l.fromAlpha * k)} ${pct(l.start)},${rgba(b, l.toAlpha * k)} 100%) $box no-repeat"
                }
                is BgLayer.Dots -> {
                    val c = resolve(l.color, fg, acc, light)
                    layers += "radial-gradient(circle,${rgba(c, l.alpha * k)} ${px(l.size)},${rgba(c, 0f)} ${px(l.size + 0.6f)}) ${px(l.dx)} ${px(l.dy - top)}/${px(l.step)} ${px(l.step)} repeat"
                }
                is BgLayer.Lines -> {
                    val c = resolve(l.color, fg, acc, light)
                    layers += "repeating-linear-gradient(${l.angle}deg,${rgba(c, 0f)} 0,${rgba(c, 0f)} ${px(l.step - l.width)},${rgba(c, l.alpha * k)} ${px(l.step - l.width)},${rgba(c, l.alpha * k)} ${px(l.step)}) $box no-repeat"
                }
                is BgLayer.Rings -> {
                    val c = resolve(l.color, fg, acc, light)
                    layers += "repeating-radial-gradient(circle at ${pct(l.x)} ${pct(l.y)},${rgba(c, 0f)} 0,${rgba(c, 0f)} ${px(l.step - l.width)},${rgba(c, l.alpha * k)} ${px(l.step - l.width)},${rgba(c, l.alpha * k)} ${px(l.step)}) $box no-repeat"
                }
                is BgLayer.Rays -> {
                    val c = resolve(l.color, fg, acc, light)
                    val deg = 360f / l.count
                    layers += "repeating-conic-gradient(from 0deg at ${pct(l.x)} ${pct(l.y)},${rgba(c, l.alpha * k)} 0deg ${"%.2f".format(java.util.Locale.US, deg / 2)}deg,${rgba(c, 0f)} ${"%.2f".format(java.util.Locale.US, deg / 2)}deg ${"%.2f".format(java.util.Locale.US, deg)}deg) $box no-repeat"
                }
                is BgLayer.Spots -> l.spots.forEach { s ->
                    val c = resolve(s.color, fg, acc, light)
                    val a = l.alpha * k
                    layers += if (l.ring) {
                        "radial-gradient(circle at ${pct(s.x)} ${pct(s.y)},${rgba(c, 0f)} ${px(s.r - 1.2f)},${rgba(c, a)} ${px(s.r - 0.6f)},${rgba(c, a)} ${px(s.r)},${rgba(c, 0f)} ${px(s.r + 0.6f)}) $box no-repeat"
                    } else {
                        "radial-gradient(circle at ${pct(s.x)} ${pct(s.y)},${rgba(c, a)} ${px(s.r)},${rgba(c, 0f)} ${px(s.r + 0.8f)}) $box no-repeat"
                    }
                }
            }
        }
        return layers.joinToString(",")
    }

    private fun pct(v: Float) = "${"%.1f".format(java.util.Locale.US, v * 100)}%"
    private fun px(v: Float) = "${"%.1f".format(java.util.Locale.US, v)}px"

    fun draw(scope: DrawScope, bg: PageBg, fg: Long, acc: Long, light: Boolean, unit: Float) = with(scope) {
        val w = size.width
        val h = size.height
        val k = if (light) 0.85f else 1f
        fun col(token: String, a: Float) = Color(resolve(token, fg, acc, light)).copy(alpha = (a * k).coerceIn(0f, 1f))
        val vmax = maxOf(w, h)
        bg.layers.forEach { l ->
            when (l) {
                is BgLayer.Glow -> {
                    val r = (l.r * vmax).coerceAtLeast(1f)
                    drawRect(Brush.radialGradient(0f to col(l.color, l.alpha), l.inner.coerceIn(0f, 0.99f) to col(l.color, l.alpha), 1f to col(l.color, 0f), center = Offset(l.x * w, l.y * h), radius = r))
                }
                is BgLayer.Vignette -> {
                    val r = kotlin.math.hypot(w / 2f, h / 2f)
                    drawRect(Brush.radialGradient(0f to col(l.color, 0f), l.inner to col(l.color, 0f), 1f to col(l.color, l.alpha), center = Offset(w / 2f, h / 2f), radius = r))
                }
                is BgLayer.Fade -> {
                    val rad = Math.toRadians((l.angle - 90).toDouble())
                    val dx = kotlin.math.cos(rad).toFloat()
                    val dy = kotlin.math.sin(rad).toFloat()
                    val half = (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h) / 2f
                    val c = Offset(w / 2f, h / 2f)
                    drawRect(
                        Brush.linearGradient(
                            0f to col(l.from, l.fromAlpha),
                            l.start.coerceIn(0f, 0.99f) to col(l.from, l.fromAlpha),
                            1f to col(l.to, l.toAlpha),
                            start = c - Offset(dx * half, dy * half),
                            end = c + Offset(dx * half, dy * half),
                        ),
                    )
                }
                is BgLayer.Dots -> {
                    val step = l.step * unit
                    val r = l.size * unit
                    val color = col(l.color, l.alpha)
                    var y = l.dy * unit + step / 2f
                    while (y < h + step) {
                        var x = l.dx * unit + step / 2f
                        while (x < w + step) {
                            drawCircle(color, r.coerceAtLeast(0.4f), Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                is BgLayer.Lines -> {
                    val step = (l.step * unit).coerceAtLeast(1.5f)
                    val color = col(l.color, l.alpha)
                    val diag = kotlin.math.hypot(w, h)
                    clipRect {
                        rotate(-(l.angle.toFloat() - 90f), Offset(w / 2f, h / 2f)) {
                            var x = w / 2f - diag
                            while (x < w / 2f + diag) {
                                drawRect(color, Offset(x, h / 2f - diag), Size((l.width * unit).coerceAtLeast(0.6f), diag * 2f))
                                x += step
                            }
                        }
                    }
                }
                is BgLayer.Rings -> {
                    val step = (l.step * unit).coerceAtLeast(1.5f)
                    val color = col(l.color, l.alpha)
                    val center = Offset(l.x * w, l.y * h)
                    var r = step
                    val far = kotlin.math.hypot(maxOf(center.x, w - center.x), maxOf(center.y, h - center.y))
                    while (r < far) {
                        drawCircle(color, r, center, style = Stroke((l.width * unit).coerceAtLeast(0.6f)))
                        r += step
                    }
                }
                is BgLayer.Rays -> {
                    val color = col(l.color, l.alpha)
                    val deg = 360f / l.count
                    val r = kotlin.math.hypot(w, h)
                    val center = Offset(l.x * w, l.y * h)
                    for (i in 0 until l.count) {
                        drawArc(color, i * deg - 90f, deg / 2f, useCenter = true, topLeft = center - Offset(r, r), size = Size(r * 2f, r * 2f))
                    }
                }
                is BgLayer.Spots -> l.spots.forEach { s ->
                    val color = col(s.color, l.alpha)
                    val r = (s.r * unit).coerceAtLeast(0.6f)
                    if (l.ring) drawCircle(color, r, Offset(s.x * w, s.y * h), style = Stroke((0.9f * unit).coerceAtLeast(0.6f)))
                    else drawCircle(color, r, Offset(s.x * w, s.y * h))
                }
            }
        }
    }
}

@Composable
fun PageBgRow(kit: String, selected: String, page: Long, text: Long, accent: Long, light: Boolean, tile: Dp = 66.dp, onPick: (String) -> Unit) {
    val list = PageBackgrounds.forKit(kit)
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PageBgTile(tr("Без фона"), null, selected.isEmpty() || list.none { it.id == selected }, page, text, accent, light, tile, screen) { onPick("") }
        list.forEach { bg ->
            PageBgTile(bg.title, bg, bg.id == selected, page, text, accent, light, tile, screen) { onPick(bg.id) }
        }
    }
}

@Composable
private fun PageBgTile(title: String, bg: PageBg?, selected: Boolean, page: Long, text: Long, accent: Long, light: Boolean, width: Dp, screen: Float, onClick: () -> Unit) {
    val shape = appCorner(12)
    val edge by animateColorAsState(if (selected) AppColors.Accent else AppColors.Line, Motion.fade(200), label = "bg-edge")
    val height = width * 1.45f
    Box(
        Modifier
            .width(width)
            .height(height)
            .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.95f, onClick = onClick)
            .clip(shape)
            .background(Color(page))
            .border(if (selected) 2.dp else 1.dp, edge, shape),
    ) {
        val unit = width.value / screen * 2.2f
        Canvas(Modifier.fillMaxSize()) {
            if (bg != null) PageBackgrounds.draw(this, bg, text, accent, light, unit * density)
            val line = Color(text).copy(alpha = 0.32f)
            val left = 9.dp.toPx()
            val right = size.width - 9.dp.toPx()
            var y = 12.dp.toPx()
            listOf(1f, 0.88f, 1f, 0.74f, 0.94f).forEach { f ->
                drawRect(line, Offset(left, y), Size((right - left) * f, 1.6.dp.toPx()))
                y += 6.dp.toPx()
            }
        }
        if (bg == null) {
            Icon(AppIcons.Close, null, tint = Color(text).copy(alpha = 0.4f), modifier = Modifier.align(Alignment.Center).size(18.dp))
        }
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val weight = if (selected) FontWeight.Bold else FontWeight.Medium
        val room = with(density) { (width - 12.dp).toPx() }
        val nameSize = remember(title, width, selected) {
            val longest = title.split(' ').maxByOrNull { it.length }.orEmpty()
            var s = 10f
            while (s > 6.5f && measurer.measure(longest, androidx.compose.ui.text.TextStyle(fontSize = s.sp, fontWeight = weight), softWrap = false).size.width > room) s -= 0.5f
            s
        }
        Text(
            title,
            color = Color(text),
            fontSize = nameSize.sp,
            lineHeight = (nameSize + 2f).sp,
            fontWeight = weight,
            textAlign = TextAlign.Start,
            maxLines = 2,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(page).copy(alpha = 0.72f))
                .padding(horizontal = 6.dp, vertical = 5.dp),
        )
    }
}
