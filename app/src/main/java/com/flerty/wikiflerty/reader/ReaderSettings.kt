package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme as ReadiumTheme

enum class PageTheme(
    val id: String,
    val title: String,
    val background: Long,
    val text: Long,
    val readiumBase: ReadiumTheme,
) {
    Dark("dark", tr("Тёмная"), 0xFF101113, 0xFFD6D4CE, ReadiumTheme.DARK),
    Black("black", tr("Чёрная"), 0xFF000000, 0xFFC2C2CA, ReadiumTheme.DARK),
    Night("night", tr("Ночь"), 0xFF0E1420, 0xFFC9D1E0, ReadiumTheme.DARK),
    Sepia("sepia", tr("Сепия"), 0xFF231D16, 0xFFE0D3BC, ReadiumTheme.DARK),
    Paper("paper", tr("Бумага"), 0xFFEFE6D2, 0xFF3B3328, ReadiumTheme.LIGHT),
    Light("light", tr("Светлая"), 0xFFF6F3EC, 0xFF2A2724, ReadiumTheme.LIGHT),
    Ink("ink", "E-Ink", 0xFFFFFFFF, 0xFF000000, ReadiumTheme.LIGHT),
    ;

    val isLight: Boolean get() = readiumBase == ReadiumTheme.LIGHT

    companion object {
        val shown: List<PageTheme> get() = entries.filter { it != Ink }

        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Dark
    }
}

enum class PageAnimation(val id: String, val title: String) {
    Curl("curl", tr("Загиб")),
    Flip("flip", tr("3D-поворот")),
    Cover("cover", tr("Накрытие")),
    Depth("depth", tr("Глубина")),
    Fade("fade", tr("Плавно")),
    None("none", tr("Нет")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Fade
    }
}

enum class ScreenOrientation(val id: String, val title: String) {
    Auto("auto", tr("Авто")),
    Portrait("portrait", tr("Книжный")),
    Landscape("landscape", tr("Альбомный")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Auto
    }
}

enum class QuickButton(val id: String, val title: String, val ai: Boolean = false) {
    Toc("toc", tr("Главы")),
    Font("font", tr("Шрифт")),
    Theme("theme", tr("Тема")),
    Scroll("scroll", tr("Листание")),
    Screen("screen", tr("Экран")),
    Notes("notes", tr("Заметки")),
    Bookmarks("bookmarks", tr("Закладки")),
    People("people", tr("Персонажи")),
    Listen("listen", tr("Слушать")),
    Search("search", tr("Поиск")),
    Auto("auto", tr("Авто")),
    AiPreviously("ai_previously", tr("Ранее в книге"), ai = true),
    AiRecap("ai_recap", tr("Пересказ главы"), ai = true),
    AiQuiz("ai_quiz", tr("Тест по главе"), ai = true),
    AiTeacher("ai_teacher", tr("ИИ-Учитель"), ai = true),
    AiHeroes("ai_heroes", tr("Герои книги"), ai = true),
    AiHistory("ai_history", tr("История ИИ"), ai = true),
    Discuss("discuss", tr("Обсуждение")),
    Ambience("ambience", tr("Атмосфера")),
    Profile("profile", tr("Профиль")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
        val defaults = listOf(Toc, Font, Theme, Notes)
        const val MAX = 5
    }
}

enum class SelectionButton(val id: String, val title: String) {
    Note("note", tr("Заметка")),
    Marker("marker", tr("Маркер")),
    Translate("translate", tr("Перевод")),
    Dictionary("dictionary", tr("В словарь")),
    Ai("ai", tr("Спросить ИИ")),
    Quote("quote", tr("Цитата")),
    Person("person", tr("Персонаж")),
    Copy("copy", tr("Копировать")),
    Chapter("chapter", tr("Глава")),
    Listen("listen", tr("Слушать отсюда")),
    Chat("chat", tr("В чат")),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
        val defaults = listOf(Note, Marker, Translate, Dictionary, Ai)
        val defaultMore = listOf(Quote, Chat, Person, Copy, Chapter, Listen)
        const val MAX = 5
    }
}

data class ReaderSettings(
    val font: String = "literata",
    val fontSize: Double = 1.0,
    val lineHeight: Double = 1.5,
    val margins: Double = 1.0,
    val marginsV: Double = 1.0,
    val bold: Boolean = false,
    val bionic: Boolean = false,
    val dual: Boolean = false,
    val dualMode: String = "under",
    val dualEngine: String = "auto",
    val markWords: Boolean = true,
    val kitStyle: Boolean = true,
    val italic: Boolean = false,
    val justify: Boolean = true,
    val hyphens: Boolean = true,
    val inlineNotes: Boolean = false,
    val photoBg: Long = 0L,
    val photoDim: Float = 0.72f,
    val columns: String = "auto",
    val theme: String = PageTheme.Dark.id,
    val scroll: Boolean = false,
    val pageAnimation: String = PageAnimation.Fade.id,
    val volumeKeys: Boolean = false,
    val edgeTaps: Boolean = true,
    val edgeZone: Double = 0.3,
    val leftTapForward: Boolean = false,
    val brightnessSwipe: Boolean = true,
    val brightness: Double = -1.0,
    val keepScreenOn: Boolean = true,
    val orientation: String = ScreenOrientation.Auto.id,
    val fullscreen: Boolean = true,
    val showFlag: Boolean = true,
    val flagChapter: Boolean = true,
    val flagChapterPages: Boolean = true,
    val flagBookPages: Boolean = false,
    val flagPercent: Boolean = true,
    val flagTimeLeft: Boolean = false,
    val flagClock: Boolean = false,
    val flagBattery: Boolean = false,
    val flagAlign: String = "center",
    val flagSize: Double = 0.8,
    val flagBackground: Boolean = true,
    val progressInPages: Boolean = false,
    val quickButtons: List<String> = QuickButton.defaults.map { it.id },
    val selectionButtons: List<String> = SelectionButton.defaults.map { it.id },
    val selectionMore: List<String> = SelectionButton.defaultMore.map { it.id },
    val translateTo: String = if (com.flerty.wikiflerty.Lang.en) "en" else "ru",
    val sounds: Boolean = true,
    val soundVolume: Double = 0.35,
    val haptics: Boolean = true,
    val markerColor: Long = 0xFFE9C84A,
    val handleStyle: String = "drop",
    val noteColors: List<Long> = com.flerty.wikiflerty.data.NoteColors.presets.map { it.second },
    val heroFlag: Long = 0L,
    val ttsEngine: String = "",
    val ttsVoice: String = "",
    val ttsVoiceLanguage: String = "",
    val ttsSpeed: Double = 1.0,
    val ttsPitch: Double = 1.0,
    val ttsColor: Long = 0xFFF2C46B,
    val ttsWordColor: Long = 0xFF8AB4F8,
    val ttsStrength: Double = 0.3,
    val ttsFollow: Boolean = true,
    val ttsJump: Boolean = false,
    val ttsTap: Boolean = true,
    val autoNight: Boolean = false,
    val nightTheme: String = PageTheme.Black.id,
    val nightFrom: Int = 22 * 60,
    val nightTo: Int = 7 * 60,
    val autoSpeed: Int = 4,
) {
    val dayTheme: PageTheme get() = PageTheme.of(theme)
    val isNightNow: Boolean
        get() {
            if (!autoNight || nightFrom == nightTo) return false
            val now = java.util.Calendar.getInstance()
            val minutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
            return if (nightFrom < nightTo) minutes in nightFrom until nightTo else minutes >= nightFrom || minutes < nightTo
        }
    val pageTheme: PageTheme get() = if (isNightNow) PageTheme.of(nightTheme) else PageTheme.of(theme)
    val animation: PageAnimation get() = PageAnimation.of(pageAnimation)

    fun toEpubPreferences(fonts: List<FontEntry>, clearBg: Boolean = false): EpubPreferences {
        val entry = FontCatalog.find(fonts, font)
        val page = pageTheme
        return EpubPreferences(
            fontFamily = entry.readiumFamily(italic),
            fontSize = fontSize,
            fontWeight = if (bold) 1.5 else null,
            lineHeight = lineHeight,
            pageMargins = if (scroll) margins else margins.coerceAtLeast(0.3),
            textAlign = if (justify) TextAlign.JUSTIFY else TextAlign.START,
            hyphens = hyphens,
            publisherStyles = false,
            theme = page.readiumBase,
            backgroundColor = Color(if (clearBg) 0 else page.background.toInt()),
            textColor = Color(page.text.toInt()),
            scroll = scroll,
            columnCount = when (columns) {
                "1" -> ColumnCount.ONE
                "2" -> ColumnCount.TWO
                else -> ColumnCount.AUTO
            },
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 2)
        put("font", font)
        put("fontSize", fontSize)
        put("lineHeight", lineHeight)
        put("margins", margins)
        put("marginsV", marginsV)
        put("bold", bold)
        put("bionic", bionic)
        put("dual", dual)
        put("dualMode", dualMode)
        put("dualEngine", dualEngine)
        put("markWords", markWords)
        put("kitStyle", kitStyle)
        put("italic", italic)
        put("justify", justify)
        put("hyphens", hyphens)
        put("inlineNotes", inlineNotes)
        put("photoBg", photoBg)
        put("photoDim", photoDim.toDouble())
        put("columns", columns)
        put("theme", theme)
        put("scroll", scroll)
        put("pageAnimation", pageAnimation)
        put("volumeKeys", volumeKeys)
        put("edgeTaps", edgeTaps)
        put("edgeZone", edgeZone)
        put("leftTapForward", leftTapForward)
        put("brightnessSwipe", brightnessSwipe)
        put("brightness", brightness)
        put("keepScreenOn", keepScreenOn)
        put("orientation", orientation)
        put("fullscreen", fullscreen)
        put("showFlag", showFlag)
        put("flagChapter", flagChapter)
        put("flagChapterPages", flagChapterPages)
        put("flagBookPages", flagBookPages)
        put("flagPercent", flagPercent)
        put("flagTimeLeft", flagTimeLeft)
        put("flagClock", flagClock)
        put("flagBattery", flagBattery)
        put("flagAlign", flagAlign)
        put("flagSize", flagSize)
        put("flagRev", 1)
        put("flagBackground", flagBackground)
        put("progressInPages", progressInPages)
        put("quickButtons", JSONArray(quickButtons))
        put("selectionButtons", JSONArray(selectionButtons))
        put("selectionMore", JSONArray(selectionMore))
        put("translateTo", translateTo)
        put("sounds", sounds)
        put("soundVolume", soundVolume)
        put("haptics", haptics)
        put("markerColor", String.format("#%08X", markerColor))
        put("handleStyle", handleStyle)
        put("noteColors", JSONArray(noteColors.map { String.format("#%08X", it) }))
        put("heroFlag", heroFlag)
        put("ttsEngine", ttsEngine)
        put("ttsVoice", ttsVoice)
        put("ttsVoiceLanguage", ttsVoiceLanguage)
        put("ttsSpeed", ttsSpeed)
        put("ttsPitch", ttsPitch)
        put("ttsColor", String.format("#%08X", ttsColor))
        put("ttsWordColor", String.format("#%08X", ttsWordColor))
        put("ttsStrength", ttsStrength)
        put("ttsFollow", ttsFollow)
        put("ttsJump", ttsJump)
        put("ttsTap", ttsTap)
        put("autoNight", autoNight)
        put("nightTheme", nightTheme)
        put("nightFrom", nightFrom)
        put("nightTo", nightTo)
        put("autoSpeed", autoSpeed)
    }

    companion object {
        fun fromJson(json: JSONObject): ReaderSettings {
            val d = ReaderSettings()
            val quick = json.optJSONArray("quickButtons")?.let { arr ->
                (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { QuickButton.of(it) != null && it != QuickButton.Discuss.id } }
            } ?: d.quickButtons
            val animation = when {
                json.has("pageAnimation") -> json.optString("pageAnimation")
                json.has("animatedTurns") && !json.optBoolean("animatedTurns") -> PageAnimation.None.id
                else -> d.pageAnimation
            }
            return ReaderSettings(
                font = json.optString("font", d.font),
                fontSize = json.optDouble("fontSize", d.fontSize).coerceIn(0.5, 2.5),
                lineHeight = json.optDouble("lineHeight", d.lineHeight).coerceIn(1.0, 2.0),
                margins = json.optDouble("margins", d.margins).coerceIn(0.0, 4.0),
                marginsV = json.optDouble("marginsV", d.marginsV).coerceIn(0.0, 3.0),
                bold = json.optBoolean("bold", d.bold),
                bionic = json.optBoolean("bionic", d.bionic),
                dual = json.optBoolean("dual", d.dual),
                dualMode = json.optString("dualMode", d.dualMode).takeIf { it == "under" || it == "tap" || it == "replace" } ?: d.dualMode,
                dualEngine = json.optString("dualEngine", d.dualEngine).takeIf { it == "auto" || it == "ai" || it == "google" } ?: d.dualEngine,
                markWords = true,
                kitStyle = json.optBoolean("kitStyle", d.kitStyle),
                italic = json.optBoolean("italic", d.italic),
                justify = json.optBoolean("justify", d.justify),
                hyphens = json.optBoolean("hyphens", d.hyphens),
                inlineNotes = json.optBoolean("inlineNotes", d.inlineNotes),
                photoBg = json.optLong("photoBg", d.photoBg),
                photoDim = json.optDouble("photoDim", d.photoDim.toDouble()).toFloat().coerceIn(0f, 0.95f),
                columns = json.optString("columns", d.columns).takeIf { it in listOf("auto", "1", "2") } ?: d.columns,
                theme = json.optString("theme", d.theme),
                scroll = json.optBoolean("scroll", d.scroll),
                pageAnimation = animation,
                volumeKeys = json.optBoolean("volumeKeys", d.volumeKeys),
                edgeTaps = json.optBoolean("edgeTaps", d.edgeTaps),
                edgeZone = json.optDouble("edgeZone", d.edgeZone).coerceIn(0.1, 0.45),
                leftTapForward = json.optBoolean("leftTapForward", d.leftTapForward),
                brightnessSwipe = json.optBoolean("brightnessSwipe", d.brightnessSwipe),
                brightness = json.optDouble("brightness", d.brightness),
                keepScreenOn = json.optBoolean("keepScreenOn", d.keepScreenOn),
                orientation = json.optString("orientation", d.orientation),
                fullscreen = json.optBoolean("fullscreen", d.fullscreen),
                showFlag = json.optBoolean("showFlag", d.showFlag),
                flagChapter = json.optBoolean("flagChapter", d.flagChapter),
                flagChapterPages = json.optBoolean("flagChapterPages", d.flagChapterPages),
                flagBookPages = json.optBoolean("flagBookPages", d.flagBookPages),
                flagPercent = json.optBoolean("flagPercent", d.flagPercent),
                flagTimeLeft = json.optBoolean("flagTimeLeft", d.flagTimeLeft),
                flagClock = json.optBoolean("flagClock", d.flagClock),
                flagBattery = json.optBoolean("flagBattery", d.flagBattery),
                flagAlign = json.optString("flagAlign", d.flagAlign).ifBlank { d.flagAlign },
                flagSize = (json.optDouble("flagSize", d.flagSize).takeUnless { it.isNaN() }?.coerceIn(0.8, 1.0) ?: d.flagSize)
                    .let { if (json.optInt("flagRev", 0) < 1 && it == 1.0) 0.8 else it },
                flagBackground = json.optBoolean("flagBackground", d.flagBackground),
                progressInPages = json.optBoolean("progressInPages", d.progressInPages),
                quickButtons = quick,
                selectionButtons = json.optJSONArray("selectionButtons")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { SelectionButton.of(it) != null } }
                } ?: d.selectionButtons,
                selectionMore = json.optJSONArray("selectionMore")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { SelectionButton.of(it) != null } }
                } ?: d.selectionMore,
                translateTo = json.optString("translateTo", d.translateTo).ifBlank { d.translateTo },
                sounds = json.optBoolean("sounds", d.sounds),
                soundVolume = json.optDouble("soundVolume", d.soundVolume).coerceIn(0.05, 1.0),
                haptics = json.optBoolean("haptics", d.haptics),
                markerColor = runCatching { json.getString("markerColor").removePrefix("#").toLong(16) }
                    .getOrDefault(d.markerColor),
                handleStyle = json.optString("handleStyle", d.handleStyle).ifBlank { d.handleStyle },
                heroFlag = json.optLong("heroFlag", 0L),
                noteColors = json.optJSONArray("noteColors")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        runCatching { arr.getString(i).removePrefix("#").toLong(16) }.getOrNull()
                    }
                }?.takeIf { it.isNotEmpty() } ?: d.noteColors,
                ttsEngine = json.optString("ttsEngine", d.ttsEngine),
                ttsVoice = json.optString("ttsVoice", d.ttsVoice),
                ttsVoiceLanguage = json.optString("ttsVoiceLanguage", d.ttsVoiceLanguage),
                ttsSpeed = json.optDouble("ttsSpeed", d.ttsSpeed).coerceIn(0.3, 4.0),
                ttsPitch = json.optDouble("ttsPitch", d.ttsPitch).coerceIn(0.3, 3.0),
                ttsColor = runCatching { json.getString("ttsColor").removePrefix("#").toLong(16) }.getOrDefault(d.ttsColor),
                ttsWordColor = runCatching { json.getString("ttsWordColor").removePrefix("#").toLong(16) }.getOrDefault(d.ttsWordColor),
                ttsStrength = json.optDouble("ttsStrength", d.ttsStrength).coerceIn(0.1, 0.9),
                ttsFollow = true,
                ttsJump = false,
                ttsTap = json.optBoolean("ttsTap", d.ttsTap),
                autoNight = json.optBoolean("autoNight", d.autoNight),
                nightTheme = json.optString("nightTheme", d.nightTheme),
                nightFrom = json.optInt("nightFrom", d.nightFrom).coerceIn(0, 24 * 60 - 1),
                nightTo = json.optInt("nightTo", d.nightTo).coerceIn(0, 24 * 60 - 1),
                autoSpeed = json.optInt("autoSpeed", d.autoSpeed).coerceIn(1, 10),
            )
        }
    }
}

class ReaderSettingsStore(context: Context) {
    private val file = File(context.filesDir, "reader_settings.json")

    private val _settings = MutableStateFlow(load())
    private val _effective = MutableStateFlow(effective(_settings.value))
    val settings: StateFlow<ReaderSettings> = _effective.asStateFlow()
    val saved: ReaderSettings get() = _settings.value

    var onChanged: (() -> Unit)? = null

    init {
        com.flerty.wikiflerty.ui.EInk.listen { _effective.value = effective(_settings.value) }
    }

    private fun effective(s: ReaderSettings): ReaderSettings =
        if (com.flerty.wikiflerty.ui.EInk.on) s.copy(theme = PageTheme.Ink.id, autoNight = false, pageAnimation = PageAnimation.None.id) else s

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        if (write(transform(_settings.value))) onChanged?.invoke()
    }

    fun replace(settings: ReaderSettings) {
        write(settings)
    }

    private fun write(updated: ReaderSettings): Boolean {
        if (updated == _settings.value) return false
        _settings.value = updated
        _effective.value = effective(updated)
        runCatching {
            val tmp = File(file.parentFile, "reader_settings.json.tmp")
            tmp.writeText(updated.toJson().toString())
            if (!tmp.renameTo(file)) {
                file.writeText(updated.toJson().toString())
                tmp.delete()
            }
        }
        return true
    }

    private fun load(): ReaderSettings = runCatching {
        if (file.exists()) ReaderSettings.fromJson(JSONObject(file.readText())) else ReaderSettings()
    }.getOrElse { ReaderSettings() }
}

object AutoScroll {
    private val pageSeconds = listOf(60, 45, 35, 28, 22, 18, 14, 11, 8, 6)
    private val pixels = listOf(12, 18, 25, 33, 42, 52, 64, 78, 95, 115)

    fun pageDelayMs(speed: Int): Long = pageSeconds[(speed - 1).coerceIn(0, 9)] * 1000L
    fun pixelsPerSecond(speed: Int): Int = pixels[(speed - 1).coerceIn(0, 9)]
    fun label(speed: Int, scroll: Boolean): String =
        if (scroll) tr("Скорость {0}", speed) else tr("{0} с/стр", pageSeconds[(speed - 1).coerceIn(0, 9)])
}

fun ReaderSettings.selectionLayout(): Pair<List<SelectionButton>, List<SelectionButton>> {
    val main = selectionButtons.distinct().mapNotNull { SelectionButton.of(it) }.take(SelectionButton.MAX)
    val more = (selectionMore.mapNotNull { SelectionButton.of(it) } + SelectionButton.entries).distinct().filterNot { it in main }
    return main to more
}

fun ReaderSettings.withSelection(main: List<SelectionButton>, more: List<SelectionButton>): ReaderSettings =
    copy(selectionButtons = main.map { it.id }, selectionMore = more.map { it.id })
