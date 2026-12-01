package com.flerty.wikiflerty.reader

import android.content.Context
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.tr
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ReadingProfile(
    val id: String,
    val name: String,
    val icon: String,
    val values: JSONObject,
    val kit: String? = null,
    val pageBg: String? = null,
    val from: Int = -1,
    val to: Int = -1,
) {
    val scheduled: Boolean get() = from >= 0 && to >= 0 && from != to

    fun covers(minutes: Int): Boolean = scheduled && if (from < to) minutes in from until to else minutes >= from || minutes < to

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("icon", icon)
        put("values", values)
        kit?.let { put("kit", it) }
        pageBg?.let { put("pageBg", it) }
        put("from", from)
        put("to", to)
    }

    companion object {
        fun fromJson(o: JSONObject): ReadingProfile = ReadingProfile(
            id = o.optString("id"),
            name = o.optString("name"),
            icon = o.optString("icon", "book"),
            values = o.optJSONObject("values") ?: JSONObject(),
            kit = o.optString("kit").ifBlank { null },
            pageBg = if (o.has("pageBg")) o.optString("pageBg") else null,
            from = o.optInt("from", -1),
            to = o.optInt("to", -1),
        )
    }
}

class ReadingProfiles(private val app: App) {
    data class State(
        val list: List<ReadingProfile> = emptyList(),
        val active: String? = null,
        val auto: String? = null,
        val before: String? = null,
        val skip: String? = null,
    )

    private val file = File(app.filesDir, "reading_profiles.json")
    private val _state = MutableStateFlow(load())
    val state: StateFlow<State> = _state.asStateFlow()

    fun capture(s: ReaderSettings): JSONObject {
        val all = s.toJson()
        return JSONObject().apply { Keys.forEach { k -> if (all.has(k)) put(k, all.get(k)) } }
    }

    private fun currentKit(): String = com.flerty.wikiflerty.ui.AppStyle.kit.id

    private fun currentBg(): String = app.style.style.value.tune(currentKit()).pageBg

    fun matches(p: ReadingProfile, s: ReaderSettings): Boolean {
        val now = capture(s)
        val same = Keys.all { k -> !p.values.has(k) || p.values.opt(k).toString() == now.opt(k)?.toString() }
        val bg = p.pageBg == null || p.kit != currentKit() || p.pageBg == currentBg()
        return same && bg
    }

    fun apply(p: ReadingProfile, manual: Boolean = true) {
        app.readerSettings.update { s ->
            val merged = s.toJson()
            p.values.keys().forEach { k -> merged.put(k, p.values.get(k)) }
            ReaderSettings.fromJson(merged)
        }
        val applied = capture(app.readerSettings.saved)
        val normal = JSONObject().apply { p.values.keys().forEach { k -> put(k, if (applied.has(k)) applied.get(k) else p.values.get(k)) } }
        if (normal.toString() != p.values.toString()) edit(p.id) { it.copy(values = normal) }
        val bg = p.pageBg
        if (bg != null && p.kit == currentKit() && bg != currentBg()) {
            val kit = currentKit()
            app.style.update { it.withTune(kit, it.tune(kit).copy(pageBg = bg)) }
            ReaderPageBg.changed?.invoke()
        }
        val st = _state.value
        write(if (manual) st.copy(active = p.id, auto = null, before = null, skip = st.auto ?: st.skip) else st.copy(active = p.id))
    }

    fun saveCurrent(id: String) {
        val s = app.readerSettings.saved
        edit(id) { it.copy(values = capture(s), kit = currentKit(), pageBg = currentBg()) }
        write(_state.value.copy(active = id))
    }

    fun create(name: String, icon: String): ReadingProfile {
        val p = ReadingProfile(
            id = "p" + System.currentTimeMillis().toString(36),
            name = name.trim().take(24),
            icon = icon,
            values = capture(app.readerSettings.saved),
            kit = currentKit(),
            pageBg = currentBg(),
        )
        val st = _state.value
        write(st.copy(list = st.list + p, active = p.id))
        return p
    }

    fun edit(id: String, transform: (ReadingProfile) -> ReadingProfile) {
        val st = _state.value
        write(st.copy(list = st.list.map { if (it.id == id) transform(it) else it }))
    }

    fun delete(id: String) {
        val st = _state.value
        write(
            st.copy(
                list = st.list.filterNot { it.id == id },
                active = st.active.takeIf { it != id },
                auto = st.auto.takeIf { it != id },
                before = st.before.takeIf { it != id },
                skip = st.skip.takeIf { it != id },
            ),
        )
    }

    fun tick() {
        val st = _state.value
        val cal = java.util.Calendar.getInstance()
        val minutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        val due = st.list.firstOrNull { it.covers(minutes) }
        if (due == null) {
            val back = st.auto?.let { st.before?.let { b -> st.list.firstOrNull { it.id == b } } }
            if (st.auto != null || st.skip != null) write(st.copy(auto = null, before = null, skip = null))
            back?.let { apply(it, manual = false) }
            return
        }
        if (due.id == st.skip || due.id == st.auto) return
        write(st.copy(auto = due.id, before = if (st.auto == null) st.active else st.before))
        apply(due, manual = false)
    }

    private fun write(st: State) {
        if (st == _state.value) return
        _state.value = st
        runCatching {
            val o = JSONObject()
            o.put("list", JSONArray(st.list.map { it.toJson() }))
            st.active?.let { o.put("active", it) }
            st.auto?.let { o.put("auto", it) }
            st.before?.let { o.put("before", it) }
            st.skip?.let { o.put("skip", it) }
            val tmp = File(file.parentFile, "reading_profiles.json.tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(o.toString())
                tmp.delete()
            }
        }
    }

    private fun load(): State = runCatching {
        if (!file.exists()) return@runCatching defaults()
        val o = JSONObject(file.readText())
        val arr = o.optJSONArray("list") ?: JSONArray()
        State(
            list = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(ReadingProfile::fromJson) },
            active = o.optString("active").ifBlank { null },
            auto = o.optString("auto").ifBlank { null },
            before = o.optString("before").ifBlank { null },
            skip = o.optString("skip").ifBlank { null },
        )
    }.getOrElse { defaults() }

    private fun defaults(): State {
        val base = app.readerSettings.saved
        fun of(s: ReaderSettings) = capture(s)
        val day = ReadingProfile("day", tr("Днём"), "sun", of(base.copy(theme = PageTheme.Paper.id, brightness = -1.0, autoNight = false)))
        val road = ReadingProfile(
            "road", tr("В дороге"), "phone",
            of(base.copy(fontSize = (base.fontSize * 1.15).coerceAtMost(2.5), lineHeight = maxOf(base.lineHeight, 1.6), keepScreenOn = true, orientation = ScreenOrientation.Portrait.id, brightness = -1.0)),
        )
        val night = ReadingProfile(
            "night", tr("Перед сном"), "moon",
            of(base.copy(theme = PageTheme.Black.id, brightness = 0.25, fontSize = (base.fontSize * 1.1).coerceAtMost(2.5), pageAnimation = PageAnimation.Fade.id, autoNight = false)),
        )
        return State(list = listOf(day, road, night))
    }

    companion object {
        val TextKeys = listOf("font", "fontSize", "lineHeight", "margins", "bold", "italic", "justify", "hyphens", "columns", "bionic")
        val ThemeKeys = listOf("theme", "brightness", "autoNight", "nightTheme", "nightFrom", "nightTo")
        val ScreenKeys = listOf("scroll", "pageAnimation", "orientation", "keepScreenOn", "fullscreen")
        val Keys = TextKeys + ThemeKeys + ScreenKeys
        val Icons = listOf("sun", "moon", "book", "phone", "fire", "snow", "bulb", "eye", "heart", "ereader")
    }
}
