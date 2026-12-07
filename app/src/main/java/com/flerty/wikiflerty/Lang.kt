package com.flerty.wikiflerty

import android.content.Context
import java.util.Locale
import org.json.JSONObject

object Lang {
    val choices = listOf("auto", "ru", "en")

    var choice: String = "auto"
        private set

    var code: String = "ru"
        private set

    val en: Boolean get() = code == "en"

    val locale: Locale get() = if (en) Locale.ENGLISH else Locale.forLanguageTag("ru")

    fun digits(n: Long, sep: Char = '\u00A0'): String {
        val raw = kotlin.math.abs(n).toString()
        val out = StringBuilder()
        raw.forEachIndexed { i, c ->
            if (i > 0 && (raw.length - i) % 3 == 0) out.append(sep)
            out.append(c)
        }
        return if (n < 0) "-$out" else out.toString()
    }

    private var words: Map<String, String> = emptyMap()

    private val russianSide = setOf("ru", "uk", "be", "kk", "ky", "uz", "tg", "hy", "az", "ka", "tk", "mn")

    fun init(context: Context) {
        choice = context.getSharedPreferences("lang", Context.MODE_PRIVATE).getString("choice", "auto") ?: "auto"
        code = resolve(choice)
        words = if (code == "ru") emptyMap() else load(context, code)
    }

    fun resolve(choice: String): String = when (choice) {
        "ru", "en" -> choice
        else -> if (Locale.getDefault().language.lowercase() in russianSide) "ru" else "en"
    }

    fun set(context: Context, value: String) {
        context.getSharedPreferences("lang", Context.MODE_PRIVATE).edit().putString("choice", value).commit()
        init(context)
    }

    private fun load(context: Context, code: String): Map<String, String> = runCatching {
        val text = context.assets.open("i18n/$code.json").bufferedReader().use { it.readText() }
        val obj = JSONObject(text)
        val out = HashMap<String, String>(obj.length() * 2)
        obj.keys().forEach { k -> obj.optString(k).takeIf { it.isNotEmpty() }?.let { out[k] = it } }
        out
    }.getOrElse { emptyMap() }

    fun word(s: String): String = if (code == "ru") s else words[s] ?: s

    fun plural(n: Int, one: String, few: String, many: String): String {
        if (code == "ru") {
            val m10 = n % 10
            val m100 = n % 100
            return when {
                m10 == 1 && m100 != 11 -> one
                m10 in 2..4 && m100 !in 12..14 -> few
                else -> many
            }
        }
        return if (n == 1) word(one) else word(many)
    }

    val aiLanguage: String get() = if (en) "English" else "русский"
}

fun tr(s: String): String = Lang.word(s)

fun tr(s: String, vararg args: Any?): String {
    var out = Lang.word(s)
    args.forEachIndexed { i, a -> out = out.replace("{$i}", a?.toString() ?: "null") }
    return out
}
