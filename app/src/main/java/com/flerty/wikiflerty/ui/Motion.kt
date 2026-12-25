package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import kotlin.math.roundToInt

enum class MotionSpeed(val id: String, val title: String, val hint: String, val factor: Float) {
    Fast("fast", tr("Быстро"), tr("Короткие и резвые переходы"), 0.65f),
    Normal("normal", tr("Обычно"), tr("Сбалансированная скорость"), 1f),
    Smooth("smooth", tr("Плавно"), tr("Медленные, мягкие переходы"), 1.45f);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Normal
    }
}

enum class MotionStyle(val id: String, val title: String, val hint: String) {
    Soft("soft", tr("Мягкий"), tr("Плавное ускорение и торможение")),
    Bouncy("bouncy", tr("Пружинистый"), tr("С лёгким отскоком в конце")),
    Strict("strict", tr("Строгий"), tr("Чёткие движения без отскока"));

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Soft
    }
}

enum class PressStrength(val id: String, val title: String, val hint: String, val factor: Float) {
    Off("off", tr("Выключен"), tr("Кнопки не сжимаются"), 0f),
    Light("light", tr("Слабый"), tr("Едва заметное сжатие"), 0.55f),
    Normal("normal", tr("Обычный"), tr("Заметное сжатие с пружинкой"), 1f),
    Strong("strong", tr("Сильный"), tr("Глубокое сжатие"), 1.8f);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Normal
    }
}

enum class ReadingSound(val id: String, val title: String, val hint: String, val factor: Float) {
    Normal("normal", tr("Как в меню"), tr("Звук фона не меняется во время чтения"), 1f),
    Quiet("quiet", tr("Тише"), tr("Во время чтения звук плавно стихает"), 0.3f),
    Off("off", tr("Выключить"), tr("Во время чтения звук плавно выключается"), 0f);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Normal
    }
}

const val FINE = 0.0005f

object Motion {
    val enabled: Boolean get() = AppStyle.animations
    val speed: MotionSpeed get() = MotionSpeed.of(AppStyle.motionSpeed)
    val kind: MotionStyle get() = MotionStyle.of(AppStyle.motionStyle)

    private val bouncy = CubicBezierEasing(0.34f, 1.36f, 0.64f, 1f)
    private val strict = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    val easing: Easing
        get() = when (kind) {
            MotionStyle.Soft -> FastOutSlowInEasing
            MotionStyle.Bouncy -> bouncy
            MotionStyle.Strict -> strict
        }

    fun ms(base: Int): Int = if (!enabled) 0 else (base * speed.factor).roundToInt()

    fun <T> tween(durationMillis: Int, delayMillis: Int = 0, easing: Easing? = null): TweenSpec<T> =
        androidx.compose.animation.core.tween(ms(durationMillis), ms(delayMillis), easing ?: this.easing)

    fun <T> loop(durationMillis: Int, delayMillis: Int = 0): TweenSpec<T> =
        androidx.compose.animation.core.tween(if (enabled) ms(durationMillis).coerceAtLeast(1) else durationMillis, if (enabled) ms(delayMillis) else delayMillis, easing)

    fun <T> fade(durationMillis: Int): TweenSpec<T> =
        androidx.compose.animation.core.tween(ms(durationMillis), 0, FastOutSlowInEasing)

    fun <T> spring(): FiniteAnimationSpec<T> = if (!enabled) {
        snap()
    } else {
        spring(
            dampingRatio = when (kind) {
                MotionStyle.Soft -> 0.75f
                MotionStyle.Bouncy -> 0.45f
                MotionStyle.Strict -> 1f
            },
            stiffness = when (speed) {
                MotionSpeed.Fast -> Spring.StiffnessMedium
                MotionSpeed.Normal -> 500f
                MotionSpeed.Smooth -> Spring.StiffnessLow
            },
        )
    }

    fun springFine(): FiniteAnimationSpec<Float> = when (val s = spring<Float>()) {
        is androidx.compose.animation.core.SpringSpec -> spring(s.dampingRatio, s.stiffness, FINE)
        else -> s
    }

    fun pressScale(base: Float): Float {
        if (!enabled) return 1f
        val factor = PressStrength.of(AppStyle.press).factor
        return (1f - (1f - base) * factor).coerceIn(0.8f, 1f)
    }
}

suspend fun androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.dip(to: Float) {
    animateTo(to, androidx.compose.animation.core.tween(Motion.ms(90), easing = FastOutSlowInEasing))
}

fun androidx.compose.foundation.lazy.LazyItemScope.motionItem(): androidx.compose.ui.Modifier =
    androidx.compose.ui.Modifier.animateItem(
        fadeInSpec = if (Motion.enabled) Motion.fade(260) else null,
        placementSpec = if (Motion.enabled && LiveResize.active == 0) Motion.tween(320) else null,
        fadeOutSpec = if (Motion.enabled) Motion.fade(180) else null,
    ).scrollReveal()

fun androidx.compose.foundation.lazy.grid.LazyGridItemScope.motionItem(): androidx.compose.ui.Modifier =
    androidx.compose.ui.Modifier.animateItem(
        fadeInSpec = if (Motion.enabled) Motion.fade(260) else null,
        placementSpec = if (Motion.enabled && LiveResize.active == 0) Motion.tween(320) else null,
        fadeOutSpec = if (Motion.enabled) Motion.fade(180) else null,
    ).scrollReveal()
