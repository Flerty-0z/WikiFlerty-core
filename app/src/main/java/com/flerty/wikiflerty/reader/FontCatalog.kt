package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily as ComposeFontFamily
import org.readium.r2.navigator.preferences.FontFamily

enum class FontCategory(val title: String) {
    Serif(tr("С засечками")),
    Sans(tr("Без засечек")),
    Mono(tr("Моно")),
    Own(tr("Свои")),
    Other(tr("Другое")),
}

data class FontEntry(
    val id: String,
    val title: String,
    val category: FontCategory,
    val css: String?,
    val regular: String? = null,
    val italic: String? = null,
    val bold: String? = null,
    val variable: Boolean = false,
    val file: String? = null,
) {
    val own: Boolean get() = file != null
    val bundled: Boolean get() = regular != null
    val supportsItalic: Boolean get() = italic != null

    fun readiumFamily(italicMode: Boolean): FontFamily? = when {
        css == null -> null
        italicMode && supportsItalic -> FontFamily(italicFamilyName)
        else -> FontFamily(css)
    }

    val italicFamilyName: String get() = "$css Italic Mode"
}

object FontCatalog {
    private fun v(id: String, title: String, cat: FontCategory, file: String, italic: String? = null) =
        FontEntry(id, title, cat, css = title, regular = file, italic = italic, variable = true)

    private fun s(id: String, title: String, cat: FontCategory, base: String, italic: Boolean = true, bold: Boolean = true) =
        FontEntry(
            id, title, cat, css = title,
            regular = "$base-Regular.ttf",
            italic = if (italic) "$base-Italic.ttf" else null,
            bold = if (bold) "$base-Bold.ttf" else null,
        )

    val all: List<FontEntry> = listOf(
        v("literata", "Literata", FontCategory.Serif, "Literata.ttf", "Literata-Italic.ttf"),
        s("ptserif", "PT Serif", FontCategory.Serif, "PTSerif"),
        v("lora", "Lora", FontCategory.Serif, "Lora.ttf", "Lora-Italic.ttf"),
        v("ebgaramond", "EB Garamond", FontCategory.Serif, "EBGaramond.ttf", "EBGaramond-Italic.ttf"),
        v("sourceserif", "Source Serif 4", FontCategory.Serif, "SourceSerif4.ttf", "SourceSerif4-Italic.ttf"),
        v("alegreya", "Alegreya", FontCategory.Serif, "Alegreya.ttf", "Alegreya-Italic.ttf"),
        s("spectral", "Spectral", FontCategory.Serif, "Spectral"),
        s("oldstandard", "Old Standard TT", FontCategory.Serif, "OldStandard"),
        v("crimsonpro", "Crimson Pro", FontCategory.Serif, "CrimsonPro.ttf", "CrimsonPro-Italic.ttf"),
        s("ibmplexserif", "IBM Plex Serif", FontCategory.Serif, "IBMPlexSerif"),
        v("vollkorn", "Vollkorn", FontCategory.Serif, "Vollkorn.ttf", "Vollkorn-Italic.ttf"),
        s("tinos", "Tinos", FontCategory.Serif, "Tinos", bold = false),
        FontEntry("serif", tr("Системный с засечками"), FontCategory.Serif, css = "serif"),
        v("onest", "Onest", FontCategory.Sans, "Onest.ttf"),
        v("opensans", "Open Sans", FontCategory.Sans, "OpenSans.ttf", "OpenSans-Italic.ttf"),
        v("rubik", "Rubik", FontCategory.Sans, "Rubik.ttf", "Rubik-Italic.ttf"),
        v("nunito", "Nunito", FontCategory.Sans, "Nunito.ttf", "Nunito-Italic.ttf"),
        v("manrope", "Manrope", FontCategory.Sans, "Manrope.ttf"),
        s("firasans", "Fira Sans", FontCategory.Sans, "FiraSans"),
        s("ptsans", "PT Sans", FontCategory.Sans, "PTSans"),
        FontEntry("sans", tr("Системный без засечек"), FontCategory.Sans, css = "sans-serif"),
        v("jetbrainsmono", "JetBrains Mono", FontCategory.Mono, "JetBrainsMono.ttf", "JetBrainsMono-Italic.ttf"),
        FontEntry("ptmono", "PT Mono", FontCategory.Mono, css = "PT Mono", regular = "PTMono-Regular.ttf"),
        FontEntry("book", tr("Как в книге"), FontCategory.Other, css = null),
    )

    private const val DEFAULT_ID = "literata"

    fun available(context: Context): List<FontEntry> {
        val files = runCatching { context.assets.list("fonts")?.toSet() }.getOrNull().orEmpty()
        return all.map { entry ->
            entry.copy(
                italic = entry.italic?.takeIf { it in files },
                bold = entry.bold?.takeIf { it in files },
            )
        }.filter { it.regular == null || it.regular in files } + UserFonts.list(context)
    }

    fun find(fonts: List<FontEntry>, id: String): FontEntry =
        fonts.firstOrNull { it.id == id }
            ?: UserFonts.entries.value.firstOrNull { it.id == id }
            ?: fonts.firstOrNull { it.id == DEFAULT_ID }
            ?: fonts.first { it.id == "serif" }

    private val previewCache = java.util.concurrent.ConcurrentHashMap<String, ComposeFontFamily>()

    private val scaleCache = java.util.concurrent.ConcurrentHashMap<String, Float>()
    private const val SAMPLE = "Съешь же ещё этих мягких французских булок, да выпей чаю. Quick brown fox 0123456789"

    private fun typeface(context: Context, entry: FontEntry?): Typeface? = when {
        entry == null -> Typeface.DEFAULT
        entry.regular != null -> runCatching { Typeface.createFromAsset(context.assets, "fonts/${entry.regular}") }.getOrNull()
        entry.id == "serif" -> Typeface.SERIF
        else -> Typeface.SANS_SERIF
    }

    private fun metrics(tf: Typeface?): Pair<Float, Float>? {
        tf ?: return null
        val p = android.graphics.Paint().apply {
            typeface = tf
            textSize = 100f
        }
        val fm = p.fontMetrics
        return p.measureText(SAMPLE) to (fm.descent - fm.ascent)
    }

    fun uiScale(context: Context, id: String): Float = scaleCache.getOrPut(id) {
        runCatching {
            val ref = metrics(typeface(context, all.firstOrNull { it.id == "nunito" }?.takeIf { e -> e.regular != null && runCatching { context.assets.open("fonts/${e.regular}").close() }.isSuccess }))
                ?: metrics(Typeface.DEFAULT)!!
            val own = metrics(if (id == "system") Typeface.DEFAULT else typeface(context, all.firstOrNull { it.id == id })) ?: return@runCatching 1f
            minOf(ref.first / own.first, ref.second / own.second).coerceIn(0.8f, 1.04f)
        }.getOrDefault(1f)
    }

    fun warm(context: Context) {
        available(context).filter { it.bundled }.forEach { runCatching { preview(context, it) } }
        all.forEach { runCatching { uiScale(context, it.id) } }
        runCatching { uiScale(context, "system") }
    }

    fun preview(context: Context, entry: FontEntry): ComposeFontFamily {
        entry.file?.let { path ->
            return previewCache.getOrPut(path) {
                runCatching { ComposeFontFamily(androidx.compose.ui.text.font.Typeface(Typeface.createFromFile(path))) }.getOrDefault(ComposeFontFamily.Serif)
            }
        }
        val file = entry.regular ?: return when (entry.id) {
            "sans" -> ComposeFontFamily.SansSerif
            "book" -> ComposeFontFamily.Default
            else -> ComposeFontFamily.Serif
        }
        return previewCache.getOrPut(file) {
            runCatching {
                ComposeFontFamily(androidx.compose.ui.text.font.Typeface(Typeface.createFromAsset(context.assets, "fonts/$file")))
            }.getOrDefault(ComposeFontFamily.Serif)
        }
    }
}
