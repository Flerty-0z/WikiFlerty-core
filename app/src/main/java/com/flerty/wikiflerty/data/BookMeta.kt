package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import org.readium.r2.shared.publication.Publication

class FileMeta(
    val description: String = "",
    val facts: Map<String, String> = emptyMap(),
    val series: List<BookSeries> = emptyList(),
) {
    fun over(base: FileMeta): FileMeta = FileMeta(
        description.ifBlank { base.description },
        base.facts + facts.filterValues { it.isNotBlank() },
        series.ifEmpty { base.series },
    )
}

object BookMetaReader {
    const val Version = 1

    private val isbnShape = Regex("(97[89])?\\d{9}[\\dXx]")
    private val yearShape = Regex("(1[4-9]\\d\\d|20\\d\\d)")

    fun plain(html: String): String =
        runCatching { android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_LEGACY).toString() }.getOrDefault(html)
            .replace(Regex("[ \\t\\u00A0]+"), " ")
            .replace(Regex("\\s*\\n\\s*\\n\\s*"), "\n\n")
            .trim()

    fun languageName(code: String): String {
        val clean = code.trim()
        if (clean.isEmpty()) return ""
        val name = runCatching { Locale.forLanguageTag(clean).getDisplayLanguage(com.flerty.wikiflerty.Lang.locale) }.getOrDefault("")
        return name.ifBlank { clean }.replaceFirstChar { it.uppercase() }
    }

    fun isbn(raw: String?): String? {
        val digits = raw.orEmpty().substringAfterLast(':').replace(Regex("[\\s\\-–]"), "")
        return digits.takeIf { isbnShape.matches(it) }?.uppercase()
    }

    fun year(raw: String?): String? = raw?.let { yearShape.find(it)?.value }

    fun genres(raw: List<String>): List<String> = raw
        .flatMap { it.split(',', ';', '/', '|') }
        .map { it.trim() }
        .filter { it.length in 2..40 }
        .map { Fb2Genres.name(it) ?: it }
        .filterNot { it.matches(Regex("[a-z0-9]*_[a-z0-9_]*")) }
        .map { it.replaceFirstChar { c -> c.uppercase() } }
        .distinctBy { it.lowercase() }
        .take(8)

    fun read(publication: Publication, file: File?): FileMeta {
        val m = publication.metadata
        val facts = LinkedHashMap<String, String>()
        m.publishers.joinToString(", ") { it.name.trim() }.takeIf { it.isNotBlank() }?.let { facts[BookFacts.Publisher] = it }
        year(m.published?.toString()?.take(4))?.let { facts[BookFacts.Year] = it }
        m.languages.firstOrNull()?.let { languageName(it) }?.takeIf { it.isNotBlank() }?.let { facts[BookFacts.Language] = it }
        m.translators.joinToString(", ") { it.name.trim() }.takeIf { it.isNotBlank() }?.let { facts[BookFacts.Translator] = it }
        isbn(m.identifier)?.let { facts[BookFacts.Isbn] = it }
        genres(m.subjects.map { it.name }).takeIf { it.isNotEmpty() }?.let { facts[BookFacts.Genres] = it.joinToString("|") }
        val series = m.belongsToSeries
            .mapNotNull { c -> c.name.trim().takeIf { it.isNotEmpty() }?.let { BookSeries(it, c.position) } }
            .ifEmpty { file?.let { runCatching { calibreSeries(it) }.getOrNull() }.orEmpty() }
        return FileMeta(plain(m.description.orEmpty()), facts, series)
    }

    private fun attr(tag: String, name: String): String? =
        Regex("$name\\s*=\\s*([\"'])(.*?)\\1").find(tag)?.groupValues?.get(2)
            ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")

    private fun calibreSeries(file: File): List<BookSeries> {
        ZipFile(file).use { zip ->
            val container = zip.getEntry("META-INF/container.xml") ?: return emptyList()
            val path = Regex("full-path\\s*=\\s*[\"']([^\"']+)[\"']").find(zip.getInputStream(container).bufferedReader().use { it.readText() })?.groupValues?.get(1)
                ?: return emptyList()
            val entry = zip.getEntry(path) ?: return emptyList()
            if (entry.size > 2_000_000) return emptyList()
            val opf = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            var name: String? = null
            var index: Double? = null
            Regex("<meta\\b[^>]*>").findAll(opf).forEach { tag ->
                when (attr(tag.value, "name")) {
                    "calibre:series" -> name = attr(tag.value, "content")?.trim()
                    "calibre:series_index" -> index = attr(tag.value, "content")?.trim()?.toDoubleOrNull()
                }
            }
            val found = name?.takeIf { it.isNotEmpty() } ?: return emptyList()
            return listOf(BookSeries(found, index?.takeIf { it > 0 }))
        }
    }
}

object Fb2Genres {
    private val names = mapOf(
        "sf" to tr("Научная фантастика"), "sf_history" to tr("Альтернативная история"), "sf_action" to tr("Боевая фантастика"),
        "sf_epic" to tr("Эпическая фантастика"), "sf_heroic" to tr("Героическая фантастика"), "sf_detective" to tr("Детективная фантастика"),
        "sf_cyberpunk" to tr("Киберпанк"), "sf_space" to tr("Космическая фантастика"), "sf_social" to tr("Социальная фантастика"),
        "sf_horror" to tr("Ужасы"), "sf_humor" to tr("Юмористическая фантастика"), "sf_fantasy" to tr("Фэнтези"),
        "sf_fantasy_city" to tr("Городское фэнтези"), "sf_postapocalyptic" to tr("Постапокалипсис"), "sf_mystic" to tr("Мистика"),
        "sf_stimpank" to tr("Стимпанк"), "sf_technofantasy" to tr("Технофэнтези"), "sf_etc" to tr("Фантастика"),
        "fantasy" to tr("Фэнтези"), "dark_fantasy" to tr("Тёмное фэнтези"), "historical_fantasy" to tr("Историческое фэнтези"),
        "humor_fantasy" to tr("Юмористическое фэнтези"), "popadanec" to tr("Попаданцы"), "popadancy" to tr("Попаданцы"),
        "litrpg" to tr("ЛитРПГ"), "love_sf" to tr("Любовная фантастика"), "love_fantasy" to tr("Любовное фэнтези"),
        "det_classic" to tr("Классический детектив"), "det_police" to tr("Полицейский детектив"), "det_action" to tr("Боевик"),
        "det_irony" to tr("Иронический детектив"), "det_history" to tr("Исторический детектив"), "det_espionage" to tr("Шпионский детектив"),
        "det_crime" to tr("Криминальный детектив"), "det_political" to tr("Политический детектив"), "det_maniac" to tr("Маньяки"),
        "det_hard" to tr("Крутой детектив"), "thriller" to tr("Триллер"), "detective" to tr("Детектив"),
        "prose_classic" to tr("Классическая проза"), "prose_history" to tr("Историческая проза"), "prose_contemporary" to tr("Современная проза"),
        "prose_counter" to tr("Контркультура"), "prose_rus_classic" to tr("Русская классика"), "prose_su_classics" to tr("Советская классика"),
        "prose_military" to tr("Военная проза"), "prose" to tr("Проза"), "foreign_prose" to tr("Зарубежная проза"),
        "love_contemporary" to tr("Современные любовные романы"), "love_history" to tr("Исторические любовные романы"),
        "love_detective" to tr("Остросюжетные любовные романы"), "love_short" to tr("Короткие любовные романы"),
        "love_erotica" to tr("Эротика"), "love" to tr("Любовные романы"),
        "adv_western" to tr("Вестерн"), "adv_history" to tr("Исторические приключения"), "adv_indian" to tr("Приключения про индейцев"),
        "adv_maritime" to tr("Морские приключения"), "adv_geo" to tr("Путешествия и география"), "adv_animal" to tr("Природа и животные"),
        "adventure" to tr("Приключения"),
        "child_tale" to tr("Сказки"), "child_verse" to tr("Детские стихи"), "child_prose" to tr("Детская проза"),
        "child_sf" to tr("Детская фантастика"), "child_det" to tr("Детские детективы"), "child_adv" to tr("Детские приключения"),
        "child_education" to tr("Детская образовательная литература"), "children" to tr("Детская литература"),
        "poetry" to tr("Поэзия"), "dramaturgy" to tr("Драматургия"),
        "antique_ant" to tr("Античная литература"), "antique_european" to tr("Европейская старинная литература"),
        "antique_russian" to tr("Древнерусская литература"), "antique_east" to tr("Древневосточная литература"),
        "antique_myths" to tr("Мифы и легенды"), "antique" to tr("Старинная литература"),
        "sci_history" to tr("История"), "sci_psychology" to tr("Психология"), "sci_culture" to tr("Культурология"),
        "sci_religion" to tr("Религиоведение"), "sci_philosophy" to tr("Философия"), "sci_politics" to tr("Политика"),
        "sci_business" to tr("Деловая литература"), "sci_juris" to tr("Юриспруденция"), "sci_linguistic" to tr("Языкознание"),
        "sci_medicine" to tr("Медицина"), "sci_phys" to tr("Физика"), "sci_math" to tr("Математика"), "sci_chem" to tr("Химия"),
        "sci_biology" to tr("Биология"), "sci_tech" to tr("Техника"), "science" to tr("Научная литература"), "sci_popular" to tr("Научпоп"),
        "comp_www" to tr("Интернет"), "comp_programming" to tr("Программирование"), "comp_hard" to tr("Компьютерное железо"),
        "comp_soft" to tr("Программы"), "comp_db" to tr("Базы данных"), "comp_osnet" to tr("ОС и сети"), "computers" to tr("Компьютеры"),
        "ref_encyc" to tr("Энциклопедии"), "ref_dict" to tr("Словари"), "ref_ref" to tr("Справочники"), "ref_guide" to tr("Руководства"),
        "reference" to tr("Справочная литература"),
        "nonf_biography" to tr("Биографии и мемуары"), "nonf_publicism" to tr("Публицистика"), "nonf_criticism" to tr("Критика"),
        "nonfiction" to tr("Документальная литература"), "design" to tr("Искусство и дизайн"),
        "religion_rel" to tr("Религия"), "religion_esoterics" to tr("Эзотерика"), "religion_self" to tr("Самосовершенствование"),
        "religion" to tr("Религия"),
        "humor_anecdote" to tr("Анекдоты"), "humor_prose" to tr("Юмористическая проза"), "humor_verse" to tr("Юмористические стихи"),
        "humor" to tr("Юмор"),
        "home_cooking" to tr("Кулинария"), "home_pets" to tr("Домашние животные"), "home_crafts" to tr("Хобби и ремёсла"),
        "home_entertain" to tr("Развлечения"), "home_health" to tr("Здоровье"), "home_garden" to tr("Сад и огород"),
        "home_diy" to tr("Сделай сам"), "home_sport" to tr("Спорт"), "home_sex" to tr("Эротика и секс"), "home" to tr("Дом и семья"),
        "ya" to "Young Adult", "young_adult" to "Young Adult", "network_literature" to tr("Сетевая литература"),
        "fanfiction" to tr("Фанфик"), "comics" to tr("Комиксы"), "manga" to tr("Манга"),
    )

    fun name(code: String): String? = names[code.trim().lowercase()]

    fun common(): List<String> = names.values.distinct()
}
