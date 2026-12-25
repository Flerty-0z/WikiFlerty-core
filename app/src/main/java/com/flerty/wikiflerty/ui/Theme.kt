package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.flerty.wikiflerty.reader.FontCatalog
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class GlowSpot(val color: Long, val alpha: Float, val x: Float, val y: Float, val radius: Float)

data class Ambience(
    val topColor: Long? = null,
    val topAlpha: Float = 1f,
    val topHeight: Float = 0.55f,
    val spots: List<GlowSpot> = emptyList(),
    val dots: Boolean = false,
)

enum class UiBase(
    val id: String,
    val title: String,
    val background: Long,
    val panel: Long,
    val panelTop: Long,
    val panelBottom: Long,
    val border: Long,
    val edgeTop: Long,
    val field: Long,
    val line: Long,
    val ambience: Ambience? = null,
    val light: Boolean = false,
    val text: Long = 0xFFF2EBE1,
    val muted: Long = 0xFFB4A797,
    val faint: Long = 0xFF8E8273,
) {
    Cream(
        "cream", tr("Крем"), 0xFF15120F, 0xFF201B17, 0xFF26201B, 0xFF1C1814, 0xFF342C25, 0xFF43392F, 0xFF211C17, 0xFF3A3129,
    ),
    Aurora(
        "aurora", tr("Сияние"), 0xFF0A0D18, 0xFF161B2E, 0xFF1B2240, 0xFF13172A, 0xFF262D48, 0xFF3C4670, 0xFF111528, 0xFF2A3150,
        Ambience(
            spots = listOf(
                GlowSpot(0xFF466EFF, 0.42f, 0.23f, 0.08f, 0.60f),
                GlowSpot(0xFF9262FF, 0.30f, 0.85f, 0.71f, 0.62f),
                GlowSpot(0xFF3CAAFF, 0.18f, 0.38f, 1.01f, 0.55f),
            ),
        ),
        text = 0xFFE8ECF7, muted = 0xFFA3ABC4, faint = 0xFF7B839C,
    ),
    Lamp(
        "lamp", tr("Ночная библиотека"), 0xFF110D09, 0xFF1E1813, 0xFF261E17, 0xFF1A1510, 0xFF33291F, 0xFF4E3F30, 0xFF17120D, 0xFF3A2F24,
        Ambience(
            spots = listOf(
                GlowSpot(0xFFE8A048, 0.34f, 0.77f, 0.08f, 0.62f),
                GlowSpot(0xFFAA5A28, 0.26f, 0.08f, 0.78f, 0.60f),
            ),
        ),
        text = 0xFFF2E6D6, muted = 0xFFBDAA92, faint = 0xFF8F7E68,
    ),
    Deep(
        "deep", tr("Глубина океана"), 0xFF06141D, 0xFF0F2430, 0xFF123040, 0xFF0C1E28, 0xFF1C3A48, 0xFF2E5868, 0xFF0A1B24, 0xFF1F3C4A,
        Ambience(
            topColor = 0xFF072A33,
            spots = listOf(
                GlowSpot(0xFF2EC4B6, 0.36f, 0.26f, 0.09f, 0.57f),
                GlowSpot(0xFF2878C8, 0.26f, 0.87f, 0.88f, 0.57f),
            ),
        ),
        text = 0xFFE3F2F4, muted = 0xFF9BB7BD, faint = 0xFF6F8D94,
    ),
    Dusk(
        "dusk", tr("Сумерки"), 0xFF120A1F, 0xFF1E1530, 0xFF26193D, 0xFF1A1229, 0xFF30244A, 0xFF4A3970, 0xFF160F24, 0xFF372A52,
        Ambience(
            topColor = 0xFF1C1033,
            spots = listOf(
                GlowSpot(0xFFF26EAA, 0.34f, 0.77f, 0.08f, 0.57f),
                GlowSpot(0xFF6E50F0, 0.30f, 0.13f, 0.64f, 0.62f),
            ),
        ),
        text = 0xFFF0E6F7, muted = 0xFFB6A6C8, faint = 0xFF8A7C9E,
    ),
    Neon(
        "neon", tr("Графит и неон"), 0xFF0B0C0E, 0xFF15171B, 0xFF1A1D22, 0xFF121418, 0xFF262A30, 0xFF3A3F47, 0xFF111316, 0xFF2A2E35,
        Ambience(topColor = 0xFFC6F432, topAlpha = 0.10f, topHeight = 0.31f, dots = true),
        text = 0xFFECEEF0, muted = 0xFFA4A9B0, faint = 0xFF7A7F87,
    ),
    Forest(
        "forest", tr("Лес"), 0xFF08130E, 0xFF122219, 0xFF16291F, 0xFF0F1D15, 0xFF20382B, 0xFF32543F, 0xFF0C1A12, 0xFF22392C,
        Ambience(
            topColor = 0xFF0D1F17,
            spots = listOf(
                GlowSpot(0xFF46AA6E, 0.32f, 0.18f, 0.13f, 0.60f),
                GlowSpot(0xFFBED26E, 0.16f, 0.87f, 0.81f, 0.54f),
            ),
        ),
        text = 0xFFE6F0E8, muted = 0xFFA3B8A9, faint = 0xFF76917E,
    ),
    Paper(
        "paper", tr("Бумага"), 0xFFF7F5F0, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF7F5F0, 0xFFE6E1D8, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE9E4DA,
        light = true,
        text = 0xFF26262B, muted = 0xFF77746E, faint = 0xFF9A968E,
    ),
    Mint(
        "mint", tr("Мята"), 0xFFF1F7F4, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFEEF5F1, 0xFFD8E8E0, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFDDEBE4,
        Ambience(
            spots = listOf(
                GlowSpot(0xFF8FE0B8, 0.30f, 0.20f, 0.06f, 0.60f),
                GlowSpot(0xFFB8E6F0, 0.24f, 0.88f, 0.80f, 0.58f),
            ),
        ),
        light = true,
        text = 0xFF1F2D27, muted = 0xFF62786E, faint = 0xFF8A9C93,
    ),
    Lavender(
        "lavender", tr("Лаванда"), 0xFFF5F3FB, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF2EFFA, 0xFFE3DEF2, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE6E1F4,
        Ambience(
            spots = listOf(
                GlowSpot(0xFFC6B4FF, 0.32f, 0.78f, 0.06f, 0.60f),
                GlowSpot(0xFFFFC2DA, 0.24f, 0.12f, 0.78f, 0.58f),
            ),
        ),
        light = true,
        text = 0xFF26223A, muted = 0xFF6E6889, faint = 0xFF958FAE,
    ),
    CreamLight(
        "cream_light", tr("Крем"), 0xFFF6EFE6, 0xFFFFFBF5, 0xFFFFFDF9, 0xFFF8F1E7, 0xFFE6D9C8, 0xFFFFFFFF, 0xFFFFFBF5, 0xFFE9DDCC,
        light = true, text = 0xFF2E241B, muted = 0xFF7A6A58, faint = 0xFFA29280,
    ),
    LibraryDark(
        "library_dark", tr("Библиотека"), 0xFF1A0F08, 0xFF26180D, 0xFF2E1D10, 0xFF1F130A, 0xFF4A3018, 0xFF6B4A28, 0xFF231509, 0xFF46301A,
        text = 0xFFF3E4C8, muted = 0xFFC9AE84, faint = 0xFF957A58,
    ),
    LibraryLight(
        "library_light", tr("Библиотека"), 0xFFF1E5CE, 0xFFFBF3E2, 0xFFFDF7EA, 0xFFF3E7D0, 0xFFD9C09A, 0xFFFFFBF0, 0xFFFAF1DE, 0xFFE2CFAE,
        light = true, text = 0xFF3A2612, muted = 0xFF7A5C38, faint = 0xFFA4885F,
    ),
    ZenLight(
        "zen_light", tr("Японский сад"), 0xFFF3EEE3, 0xFFFBF8F1, 0xFFFDFBF6, 0xFFF6F1E6, 0xFFDCD3C1, 0xFFFFFFFF, 0xFFFBF8F1, 0xFFE4DCCB,
        light = true, text = 0xFF2B2B2B, muted = 0xFF6F6A5F, faint = 0xFF9A9384,
    ),
    ZenDark(
        "zen_dark", tr("Японский сад"), 0xFF1C1B18, 0xFF252420, 0xFF2B2A25, 0xFF201F1B, 0xFF3A382F, 0xFF4E4B40, 0xFF23221E, 0xFF38362E,
        text = 0xFFECE5D6, muted = 0xFFB3AB9A, faint = 0xFF857E70,
    ),
    ComicLight(
        "comic_light", tr("Комикс"), 0xFFFFF6D6, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF111111, 0xFF111111, 0xFFFFFFFF, 0xFFEAE0B8,
        light = true, text = 0xFF111111, muted = 0xFF444444, faint = 0xFF6E6E6E,
    ),
    ComicDark(
        "comic_dark", tr("Комикс"), 0xFF1B1B24, 0xFF262633, 0xFF2C2C3A, 0xFF22222E, 0xFFF2F2F2, 0xFFF2F2F2, 0xFF262633, 0xFF3A3A4C,
        text = 0xFFFFFFFF, muted = 0xFFC9C9D6, faint = 0xFF9A9AAE,
    ),
    NewsLight(
        "news_light", tr("Газета"), 0xFFF2EDE1, 0xFFF7F3EA, 0xFFF7F3EA, 0xFFF7F3EA, 0xFF141414, 0xFF141414, 0xFFFBF8F1, 0xFFCFC7B4,
        light = true, text = 0xFF141414, muted = 0xFF4A4740, faint = 0xFF77736A,
    ),
    NewsDark(
        "news_dark", tr("Газета"), 0xFF121212, 0xFF1A1A1A, 0xFF1A1A1A, 0xFF1A1A1A, 0xFFECE6D8, 0xFFECE6D8, 0xFF202020, 0xFF3A3A3A,
        text = 0xFFECE6D8, muted = 0xFFB8B2A4, faint = 0xFF8A857A,
    ),
    SeaDark(
        "sea_dark", tr("Подводный мир"), 0xFF032A38, 0xFF0C3B4A, 0xFF104656, 0xFF08323F, 0xFF1E5F6E, 0xFF3A8796, 0xFF0A3442, 0xFF1A5463,
        text = 0xFFE6FFFB, muted = 0xFF9FD6D0, faint = 0xFF6FA5A0,
    ),
    SeaLight(
        "sea_light", tr("Подводный мир"), 0xFFDDF6F2, 0xFFF4FFFD, 0xFFFFFFFF, 0xFFEAFAF7, 0xFFB5E3DC, 0xFFFFFFFF, 0xFFF0FCFA, 0xFFC8ECE6,
        light = true, text = 0xFF0D3B44, muted = 0xFF3F6E73, faint = 0xFF6F9A9C,
    ),
    ClayLight(
        "clay_light", tr("Пластилин"), 0xFFEFE6FF, 0xFFFBF8FF, 0xFFFFFFFF, 0xFFF4EEFF, 0xFFE2D6F8, 0xFFFFFFFF, 0xFFF6F1FF, 0xFFE4DAF6,
        light = true, text = 0xFF3B2F5C, muted = 0xFF6F6390, faint = 0xFF9C92B8,
    ),
    ClayDark(
        "clay_dark", tr("Пластилин"), 0xFF2A2442, 0xFF352E54, 0xFF3D355F, 0xFF2F2849, 0xFF463D6E, 0xFF554A82, 0xFF312A4E, 0xFF433A69,
        text = 0xFFF3EEFF, muted = 0xFFBDB3DE, faint = 0xFF8A80AE,
    ),
    FrostDark(
        "frost_dark", tr("Новогодняя сказка"), 0xFF0E1C1B, 0xFF172A27, 0xFF1D332F, 0xFF142522, 0xFF2E4B44, 0xFF4F7468, 0xFF132320, 0xFF2A443D,
        text = 0xFFF2F6F0, muted = 0xFFABC4B8, faint = 0xFF7B968A,
    ),
    FrostLight(
        "frost_light", tr("Новогодняя сказка"), 0xFFE8F0F4, 0xFFF8FBFD, 0xFFFFFFFF, 0xFFF0F5F8, 0xFFC8D7DE, 0xFFFFFFFF, 0xFFF3F8FA, 0xFFD3E0E6,
        light = true, text = 0xFF1D3932, muted = 0xFF55756B, faint = 0xFF89A299,
    ),
    Ink(
        "ink", "E-Ink", 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFFB4B4B4,
        light = true, text = 0xFF000000, muted = 0xFF262626, faint = 0xFF4D4D4D,
    ),
    ;

    companion object {
        fun of(id: String): UiBase {
            return entries.firstOrNull { it.id == id } ?: Cream
        }
    }
}

enum class ButtonLook(val id: String, val title: String) {
    Soft("soft", tr("Мягкие")),
    Outline("outline", tr("Контур")),
    Filled("filled", tr("Заливка")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Soft
    }
}

enum class BackgroundKind(val id: String, val title: String) {
    None("none", tr("Нет")),
    Image("image", tr("Картинка")),
    Video("video", tr("Видео")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: None
    }
}

data class UiStyle(
    val base: String = UiBase.Cream.id,
    val accent: Long = 0xFFE0B04AL,
    val corners: Float = 0.7f,
    val outline: Boolean = true,
    val buttons: String = ButtonLook.Filled.id,
    val font: String = UI_FONT,
    val textScale: Float = 1f,
    val pressEffect: Boolean = true,
    val background: String = BackgroundKind.None.id,
    val backgroundDim: Float = 0.45f,
    val backgroundBlur: Float = 0f,
    val ambience: Boolean = true,
    val videoVolume: Float = 0.5f,
    val readingSound: String = ReadingSound.Normal.id,
    val animations: Boolean = true,
    val motionSpeed: String = MotionSpeed.Normal.id,
    val motionStyle: String = MotionStyle.Soft.id,
    val press: String = PressStrength.Normal.id,
    val navigation: String = "drawer",
    val kit: String = Kit.Library.id,
    val mode: String = ThemeMode.Dark.id,
    val living: Boolean = true,
    val tunes: Map<String, KitTune> = emptyMap(),
) {
    fun tune(id: String = kit): KitTune = tunes[id] ?: KitTune(living = living)

    fun withTune(id: String, tune: KitTune?): UiStyle = copy(tunes = if (tune == null) tunes - id else tunes + (id to tune))

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 3)
        put("base", base)
        put("accent", String.format("#%08X", accent))
        put("corners", corners.toDouble())
        put("outline", outline)
        put("buttons", buttons)
        put("font", font)
        put("textScale", textScale.toDouble())
        put("pressEffect", pressEffect)
        put("background", background)
        put("backgroundDim", backgroundDim.toDouble())
        put("backgroundBlur", backgroundBlur.toDouble())
        put("ambience", ambience)
        put("videoVolume", videoVolume.toDouble())
        put("readingSound", readingSound)
        put("animations", animations)
        put("motionSpeed", motionSpeed)
        put("motionStyle", motionStyle)
        put("press", press)
        put("navigation", navigation)
        put("kit", kit)
        put("mode", mode)
        put("living", living)
        put("tunes", JSONObject().apply { tunes.forEach { (id, t) -> put(id, t.toJson()) } })
    }

    companion object {
        fun fromJson(json: JSONObject): UiStyle {
            val d = UiStyle()
            if (json.optInt("version", 1) < 2) {
                return d.copy(
                    textScale = json.optDouble("textScale", d.textScale.toDouble()).toFloat().coerceIn(0.8f, 1.3f),
                    background = json.optString("background", d.background),
                    backgroundDim = json.optDouble("backgroundDim", d.backgroundDim.toDouble()).toFloat().coerceIn(0f, 0.9f),
                    backgroundBlur = json.optDouble("backgroundBlur", d.backgroundBlur.toDouble()).toFloat().coerceIn(0f, 30f),
                    videoVolume = json.optDouble("videoVolume", d.videoVolume.toDouble()).toFloat().coerceIn(0f, 1f),
                    readingSound = json.optString("readingSound", d.readingSound),
                    animations = true,
                    motionSpeed = json.optString("motionSpeed", d.motionSpeed),
                    motionStyle = json.optString("motionStyle", d.motionStyle),
                    press = json.optString("press", d.press),
                )
            }
            return UiStyle(
                base = json.optString("base", d.base),
                accent = runCatching { json.getString("accent").removePrefix("#").toLong(16) }.getOrDefault(d.accent),
                corners = json.optDouble("corners", d.corners.toDouble()).toFloat().coerceIn(0f, 1.6f),
                outline = json.optBoolean("outline", d.outline),
                buttons = json.optString("buttons", d.buttons),
                font = json.optString("font", d.font),
                textScale = json.optDouble("textScale", d.textScale.toDouble()).toFloat().coerceIn(0.8f, 1.3f),
                pressEffect = json.optBoolean("pressEffect", d.pressEffect),
                background = json.optString("background", d.background),
                backgroundDim = json.optDouble("backgroundDim", d.backgroundDim.toDouble()).toFloat().coerceIn(0f, 0.9f),
                backgroundBlur = json.optDouble("backgroundBlur", d.backgroundBlur.toDouble()).toFloat().coerceIn(0f, 30f),
                ambience = json.optBoolean("ambience", d.ambience),
                videoVolume = json.optDouble("videoVolume", d.videoVolume.toDouble()).toFloat().coerceIn(0f, 1f),
                readingSound = json.optString("readingSound", d.readingSound),
                animations = if (json.optString("kit") == Kit.Ink.id) json.optBoolean("animations", false) else true,
                motionSpeed = json.optString("motionSpeed", d.motionSpeed),
                motionStyle = json.optString("motionStyle", d.motionStyle),
                navigation = json.optString("navigation", d.navigation),
                kit = json.optString("kit", d.kit),
                mode = json.optString("mode", d.mode),
                living = json.optBoolean("living", d.living),
                tunes = json.optJSONObject("tunes")?.let { obj ->
                    obj.keys().asSequence().mapNotNull { id -> obj.optJSONObject(id)?.let { id to KitTune.fromJson(it) } }.toMap()
                }.orEmpty(),
                press = json.optString(
                    "press",
                    if (json.has("pressEffect") && !json.optBoolean("pressEffect", true)) PressStrength.Off.id else d.press,
                ),
            )
        }
    }
}

enum class PropPlace(val id: String, val title: String) {
    Between("between", tr("Между")),
    Scatter("scatter", tr("Вразброс")),
    Edges("edges", tr("По краям")),
    Start("start", tr("В начале")),
    End("end", tr("В конце")),
    Custom("custom", tr("Свой")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Between
    }
}

data class PropPin(val id: String, val variant: Int, val after: String)

data class KitTune(
    val bookStyle: Boolean = true,
    val living: Boolean = true,
    val particles: Boolean = true,
    val props: Boolean = true,
    val propPlace: String = PropPlace.Between.id,
    val propEvery: Int = 2,
    val pins: Map<String, List<PropPin>> = emptyMap(),
    val texture: Boolean = true,
    val textureAmount: Float = 0.5f,
    val pageBg: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("bookStyle", bookStyle)
        put("living", living)
        put("particles", particles)
        put("props", props)
        put("propPlace", propPlace)
        put("propEvery", propEvery)
        put("texture", texture)
        put("textureAmount", textureAmount.toDouble())
        put("textureV", 2)
        put("pageBg", pageBg)
        put("pins", JSONObject().apply {
            pins.forEach { (plank, list) ->
                put(plank, org.json.JSONArray().apply { list.forEach { pin -> put(JSONObject().put("id", pin.id).put("v", pin.variant).put("a", pin.after)) } })
            }
        })
    }

    companion object {
        fun fromJson(json: JSONObject): KitTune {
            val d = KitTune()
            return KitTune(
                bookStyle = json.optBoolean("bookStyle", d.bookStyle),
                living = json.optBoolean("living", d.living),
                particles = json.optBoolean("particles", d.particles),
                props = json.optBoolean("props", d.props),
                propPlace = json.optString("propPlace", d.propPlace),
                propEvery = json.optInt("propEvery", d.propEvery).coerceIn(1, 6),
                texture = json.optBoolean("texture", d.texture),
                textureAmount = json.optDouble("textureAmount", d.textureAmount.toDouble()).toFloat().coerceIn(0.1f, 1.5f)
                    .let { if (json.optInt("textureV") < 2 && kotlin.math.abs(it - 1f) < 0.001f) d.textureAmount else it },
                pageBg = json.optString("pageBg", ""),
                pins = json.optJSONObject("pins")?.let { obj ->
                    obj.keys().asSequence().associateWith { plank ->
                        val arr = obj.optJSONArray(plank)
                        (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                            arr?.optJSONObject(i)?.let { o -> PropPin(o.optString("id"), o.optInt("v"), o.optString("a")) }
                        }
                    }
                }.orEmpty(),
            )
        }
    }
}

const val DefaultAccent = 0xFFD9772AL

val AccentChoices = listOf(
    0xFFD9772A, 0xFFE0A04A, 0xFFC4553A, 0xFFD45D79, 0xFFB0603A,
    0xFF6E8B3D, 0xFF2E8B6F, 0xFF3E7CB1, 0xFF6C5BC7, 0xFF8A6A4F,
)

enum class ThemeMode(val id: String, val title: String) {
    Light("light", tr("Светлая")),
    Dark("dark", tr("Тёмная")),
    System("system", tr("Как в системе")),
    ;

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Dark
    }
}

enum class Decor { None, Library, Zen, Comic, News, Sea, Clay, Frost }

enum class Kit(
    val id: String,
    val title: String,
    val dark: UiBase,
    val light: UiBase,
    val accent: Long,
    val accentLight: Long,
    val corners: Float,
    val buttons: ButtonLook,
    val motion: MotionStyle,
    val decor: Decor,
    val lightFirst: Boolean = false,
) {
    Library("library", tr("Старинная библиотека"), UiBase.LibraryDark, UiBase.LibraryLight, 0xFFE0B04A, 0xFF9C6A1C, 0.7f, ButtonLook.Filled, MotionStyle.Soft, Decor.Library),
    Zen("zen", tr("Японский сад"), UiBase.ZenDark, UiBase.ZenLight, 0xFFE0675A, 0xFFC0392B, 0.45f, ButtonLook.Outline, MotionStyle.Soft, Decor.Zen, lightFirst = true),
    Comic("comic", tr("Комикс"), UiBase.ComicDark, UiBase.ComicLight, 0xFFFFCC00, 0xFFFF3B3B, 0.8f, ButtonLook.Filled, MotionStyle.Bouncy, Decor.Comic, lightFirst = true),
    News("news", tr("Утренняя газета"), UiBase.NewsDark, UiBase.NewsLight, 0xFFFF4A4A, 0xFFC8102E, 0f, ButtonLook.Filled, MotionStyle.Strict, Decor.News, lightFirst = true),
    Sea("sea", tr("Подводный мир"), UiBase.SeaDark, UiBase.SeaLight, 0xFF45E6CF, 0xFF0A8F87, 1.2f, ButtonLook.Soft, MotionStyle.Soft, Decor.Sea),
    Clay("clay", tr("Пластилин"), UiBase.ClayDark, UiBase.ClayLight, 0xFFFF8FB6, 0xFFF0508A, 1.7f, ButtonLook.Filled, MotionStyle.Bouncy, Decor.Clay, lightFirst = true),
    NewYear("newyear", tr("Новогодняя сказка"), UiBase.FrostDark, UiBase.FrostLight, 0xFFF25C5C, 0xFFCF2F3A, 1f, ButtonLook.Filled, MotionStyle.Soft, Decor.Frost),
    Ink("ink", "E-Ink", UiBase.Ink, UiBase.Ink, 0xFF000000, 0xFF000000, 0.5f, ButtonLook.Filled, MotionStyle.Strict, Decor.None),
    ;

    fun applyTo(style: UiStyle, light: Boolean) = style.copy(
        kit = id,
        accent = if (light) accentLight else accent,
        corners = corners,
        buttons = buttons.id,
        motionStyle = motion.id,
        ambience = true,
    )

    companion object {
        val shown: List<Kit> get() = entries.filter { it != Ink }

        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Library
    }
}

object AppStyle {
    private var stored by mutableStateOf(UiStyle())
    private var inkSource: UiStyle? = null
    private var inkStyle: UiStyle? = null

    var current: UiStyle
        get() {
            val s = stored
            if (!EInk.on) return s
            val cached = inkStyle
            if (cached != null && inkSource === s) return cached
            return EInk.style(s).also {
                inkSource = s
                inkStyle = it
            }
        }
        internal set(value) {
            stored = value
        }

    val saved: UiStyle get() = stored

    var systemDark by mutableStateOf(true)

    private val kitId = androidx.compose.runtime.derivedStateOf { current.kit }
    private val modeId = androidx.compose.runtime.derivedStateOf { current.mode }
    private val cornersValue = androidx.compose.runtime.derivedStateOf { current.corners }
    private val accentValue = androidx.compose.runtime.derivedStateOf { current.accent }
    private val outlineValue = androidx.compose.runtime.derivedStateOf { current.outline }
    private val buttonsId = androidx.compose.runtime.derivedStateOf { current.buttons }
    private val tuneValue = androidx.compose.runtime.derivedStateOf { current.tune() }
    private val animationsValue = androidx.compose.runtime.derivedStateOf { current.animations }
    private val speedId = androidx.compose.runtime.derivedStateOf { current.motionSpeed }
    private val motionId = androidx.compose.runtime.derivedStateOf { current.motionStyle }
    private val pressId = androidx.compose.runtime.derivedStateOf { current.press }
    private val textScaleValue = androidx.compose.runtime.derivedStateOf { current.textScale }
    private val backgroundId = androidx.compose.runtime.derivedStateOf { current.background }

    val kit: Kit get() = Kit.of(kitId.value)
    val decor: Decor get() = kit.decor
    val light: Boolean get() = when (ThemeMode.of(modeId.value)) {
        ThemeMode.Light -> true
        ThemeMode.Dark -> false
        ThemeMode.System -> !systemDark
    }
    val base: UiBase get() = if (light) kit.light else kit.dark
    val bottomNav: Boolean get() = true
    val buttons: ButtonLook get() = ButtonLook.of(buttonsId.value)
    val corners: Float get() = cornersValue.value
    val accent: Long get() = accentValue.value
    val outline: Boolean get() = outlineValue.value
    val tune: KitTune get() = tuneValue.value
    val animations: Boolean get() = animationsValue.value
    val motionSpeed: String get() = speedId.value
    val motionStyle: String get() = motionId.value
    val press: String get() = pressId.value
    val textScale: Float get() = textScaleValue.value
    val background: String get() = backgroundId.value
}

class StyleStore(context: Context) {
    private val file = File(context.filesDir, "ui_style.json")
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val _style = MutableStateFlow(load())
    val style: StateFlow<UiStyle> = _style.asStateFlow()

    val backgroundImage = File(context.filesDir, "ui_background.jpg")
    val backgroundVideo = File(context.filesDir, "ui_background.mp4")
    val backgroundTick = MutableStateFlow(0)

    init {
        val loaded = _style.value
        if (Kit.shown.none { it.id == loaded.kit }) {
            val fixed = Kit.Library.applyTo(loaded, ThemeMode.of(loaded.mode) == ThemeMode.Light)
            _style.value = fixed
            runCatching { com.flerty.wikiflerty.data.Safe.put(file, fixed.toJson().toString()) }
        }
        AppStyle.current = _style.value
    }

    var onChanged: (() -> Unit)? = null

    fun update(transform: (UiStyle) -> UiStyle) {
        if (write(transform(_style.value))) onChanged?.invoke()
    }

    fun replace(style: UiStyle) {
        write(style)
    }

    private fun write(updated: UiStyle): Boolean {
        if (updated == _style.value) return false
        _style.value = updated
        AppStyle.current = updated
        saver.execute { if (_style.value === updated) runCatching { com.flerty.wikiflerty.data.Safe.put(file, updated.toJson().toString()) } }
        return true
    }

    private fun load(): UiStyle = runCatching {
        if (com.flerty.wikiflerty.data.Safe.has(file)) UiStyle.fromJson(JSONObject(com.flerty.wikiflerty.data.Safe.text(file))) else UiStyle()
    }.getOrElse { UiStyle() }
}

object AppColors {
    private val base get() = AppStyle.base
    val Background: Color get() = Color(base.background)
    val Panel: Color get() = Color(base.panel)
    val PanelTop: Color get() = Color(base.panelTop)
    val PanelBottom: Color get() = Color(base.panelBottom)
    val PanelBorder: Color get() = Color(base.border)
    val EdgeTop: Color get() = Color(base.edgeTop)
    val Field: Color get() = Color(base.field)
    val Line: Color get() = Color(base.line)
    private val light get() = AppStyle.light
    val Text: Color get() = Color(base.text)
    val Muted: Color get() = Color(base.muted)
    val Faint: Color get() = Color(base.faint)
    val Good: Color get() = if (EInk.on) Color.Black else if (light) Color(0xFF2E8B57) else Color(0xFF7ED3A0)
    val Warn: Color get() = if (EInk.on) Color(0xFF333333) else if (light) Color(0xFFC07514) else Color(0xFFF2B36B)
    val Bad: Color get() = if (EInk.on) Color.Black else if (light) Color(0xFFD0443E) else Color(0xFFF08A8A)
    val Info: Color get() = if (EInk.on) Color.Black else if (light) Color(0xFF3D6EF5) else Color(0xFF8AB4F8)
    val Shade: Color get() = Color(base.text)

    val Accent: Color get() {
        val kit = AppStyle.kit
        val a = AppStyle.accent
        return Color(
            when {
                AppStyle.light && a == kit.accent -> kit.accentLight
                !AppStyle.light && a == kit.accentLight -> kit.accent
                else -> a
            },
        )
    }
    val OnAccent: Color get() = if (Accent.luminance() > 0.4f) Color(0xFF0D1424) else Color.White
    val AccentSoft: Color get() = Accent.copy(alpha = if (EInk.on) 0.12f else 0.18f)
    val AccentLight: Color get() = Color.White.copy(alpha = 0.22f).compositeOver(Accent)
    val AccentDark: Color get() = Color.Black.copy(alpha = 0.2f).compositeOver(Accent)
    val AccentTint: Color get() = Accent.copy(alpha = 0.12f).compositeOver(Field)
    val AccentTintStrong: Color get() = Accent.copy(alpha = 0.2f).compositeOver(Panel)
}

fun appCorner(radius: Int): RoundedCornerShape = RoundedCornerShape((radius * AppStyle.corners).dp)

const val UI_FONT = "jetbrainsmono"

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun WikiFlertyTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    if (AppStyle.systemDark != systemDark) androidx.compose.runtime.SideEffect { AppStyle.systemDark = systemDark }
    val light = AppStyle.light
    androidx.compose.runtime.SideEffect {
        val activity = view.context as? android.app.Activity ?: return@SideEffect
        if (activity is com.flerty.wikiflerty.reader.ReaderActivity) return@SideEffect
        val window = activity.window
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    val scheme = if (light) androidx.compose.material3.lightColorScheme() else darkColorScheme()
    val colors = scheme.copy(
        primary = AppColors.Accent,
        onPrimary = AppColors.OnAccent,
        primaryContainer = AppColors.AccentTintStrong,
        onPrimaryContainer = AppColors.Text,
        secondary = AppColors.Accent,
        secondaryContainer = AppColors.AccentTintStrong,
        onSecondaryContainer = AppColors.Text,
        background = AppColors.Background,
        onBackground = AppColors.Text,
        surface = AppColors.Background,
        onSurface = AppColors.Text,
        surfaceVariant = AppColors.Panel,
        onSurfaceVariant = AppColors.Muted,
        surfaceContainerLowest = AppColors.Background,
        surfaceContainerLow = AppColors.Field,
        surfaceContainer = AppColors.Panel,
        surfaceContainerHigh = AppColors.PanelTop,
        surfaceContainerHighest = AppColors.PanelBorder,
        outline = AppColors.Line,
        outlineVariant = AppColors.PanelBorder,
    )
    val typography = remember {
        Typography().withFont(FontCatalog.all.firstOrNull { it.id == UI_FONT }?.let { FontCatalog.preview(context, it) })
    }
    val fontFit = remember { FontCatalog.uiScale(context, UI_FONT) }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * AppStyle.textScale * fontFit),
        androidx.compose.foundation.LocalOverscrollFactory provides null,
    ) {
        MaterialTheme(colorScheme = colors, typography = typography) {
            CompositionLocalProvider(
                androidx.compose.foundation.LocalIndication provides NoRipple,
                androidx.compose.material3.LocalRippleConfiguration provides null,
            ) {
                KitTexture.Ticker()
                content()
            }
        }
    }
}

private object NoRipple : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode =
        object : androidx.compose.ui.Modifier.Node(), androidx.compose.ui.node.DrawModifierNode {
            override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
                drawContent()
            }
        }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 7
}

private fun Typography.withFont(family: androidx.compose.ui.text.font.FontFamily?): Typography {
    fun TextStyle.f() = copy(
        fontFamily = family ?: fontFamily,
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        ),
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    )
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}
