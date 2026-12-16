package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.drawscope.withTransform

enum class AppIconStyle(
    val id: String,
    val title: String,
    val from: Long,
    val to: Long,
    val book: Long,
    val ribbon: Long,
    val pixel: Boolean,
) {
    Cream("cream", tr("Крем"), 0xFF2A2420, 0xFF1A1714, 0xFFF2E8DA, 0xFFD65C7C, false),
    Night("night", tr("Ночь"), 0xFF0A0D18, 0xFF161B2E, 0xFF8FB3FF, 0xFFC9D8FF, false),
    Neon("neon", tr("Неон"), 0xFF0E0F12, 0xFF16181D, 0xFFB6F35A, 0xFF5AF3E0, false),
    Ocean("ocean", tr("Океан"), 0xFF06283A, 0xFF0B4A5E, 0xFF6FE3F0, 0xFFFFFFFF, false),
    Forest("forest", tr("Лес"), 0xFF0F1F17, 0xFF1A3326, 0xFF7ED3A0, 0xFFE9D58A, false),
    Paper("paper", tr("Бумага"), 0xFFF3EBDD, 0xFFE6D9C3, 0xFF6B4A2F, 0xFFC4553A, false),
    Minimal("minimal", tr("Минимал"), 0xFFFFFFFF, 0xFFF1F1F1, 0xFF111111, 0xFF111111, false),
    Gold("gold", tr("Золото"), 0xFF1A1408, 0xFF3A2A0C, 0xFFE8B64C, 0xFFFFF0C2, false),
    Pixel("pixel", tr("Ретро"), 0xFF2B1B4A, 0xFF3D2766, 0xFFFF7AB6, 0xFFFFD84D, true);

    val alias: String get() = "com.flerty.wikiflerty.icon." + id.replaceFirstChar { it.uppercase() }

    companion object {
        const val SPINE_A = "M31.6,40 L39.4,40 Q41,40 41,41.6 L41,72 L30,72 L30,41.6 Q30,40 31.6,40 Z"
        const val SPINE_B = "M45.6,34 L55.4,34 Q57,34 57,35.6 L57,72 L44,72 L44,35.6 Q44,34 45.6,34 Z"
        const val SPINE_C = "M68.65,36.59 L79.32,39.25 L70.85,73.21 L60.18,70.55 Z"
        const val SHELF = "M28,74 L80,74 Q82,74 82,76 L82,76.5 Q82,78.5 80,78.5 L28,78.5 Q26,78.5 26,76.5 L26,76 Q26,74 28,74 Z"
        const val BANDS = "M46.5,42 L54.5,42 L54.5,44.4 L46.5,44.4 Z M46.5,62 L54.5,62 L54.5,64.4 L46.5,64.4 Z"
        const val PIXEL_A = "M30,40 h11 v32 h-11 z"
        const val PIXEL_B = "M44,34 h13 v38 h-13 z"
        const val PIXEL_C = "M60,40 h4 v-2 h7 v34 h-11 z"
        const val PIXEL_SHELF = "M26,74 h56 v4 h-56 z"
        const val PIXEL_BANDS = "M47,42 h7 v2 h-7 z M47,62 h7 v2 h-7 z"

        fun current(context: Context): AppIconStyle {
            val pm = context.packageManager
            return entries.firstOrNull { style ->
                when (pm.getComponentEnabledSetting(ComponentName(context.packageName, style.alias))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> style == Cream
                    else -> false
                }
            } ?: Cream
        }

        fun apply(context: Context, target: AppIconStyle) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, target.alias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != target }.forEach { other ->
                pm.setComponentEnabledSetting(
                    ComponentName(context.packageName, other.alias),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun AppIconPreview(style: AppIconStyle, size: androidx.compose.ui.unit.Dp, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val paths = androidx.compose.runtime.remember(style) {
        val parse = { d: String -> androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath() }
        if (style.pixel) {
            listOf(AppIconStyle.PIXEL_A, AppIconStyle.PIXEL_B, AppIconStyle.PIXEL_C, AppIconStyle.PIXEL_SHELF, AppIconStyle.PIXEL_BANDS).map(parse)
        } else {
            listOf(AppIconStyle.SPINE_A, AppIconStyle.SPINE_B, AppIconStyle.SPINE_C, AppIconStyle.SHELF, AppIconStyle.BANDS).map(parse)
        }
    }
    androidx.compose.foundation.Canvas(modifier.then(androidx.compose.ui.Modifier.size(size))) {
        val s = this.size.minDimension
        val r = s * 0.24f
        drawRoundRect(
            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(androidx.compose.ui.graphics.Color(style.from), androidx.compose.ui.graphics.Color(style.to)),
                start = androidx.compose.ui.geometry.Offset.Zero,
                end = androidx.compose.ui.geometry.Offset(s, s),
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        )
        val k = s / 76f
        withTransform({
            translate(-16f * k, -16f * k)
            scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero)
        }) {
            val ink = androidx.compose.ui.graphics.Color(style.book)
            drawPath(paths[0], ink)
            drawPath(paths[1], androidx.compose.ui.graphics.Color(style.ribbon))
            drawPath(paths[2], ink)
            drawPath(paths[3], ink)
            drawPath(paths[4], ink.copy(alpha = 0.55f))
        }
    }
}
