package com.flerty.wikiflerty.sync

import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Reviews(private val app: App) {
    data class Review(val login: String, val text: String, val spoiler: Boolean, val at: Long, val stars: Float, val likes: Int, val liked: Boolean)
    data class Mine(val stars: Float, val published: Boolean, val text: String, val hidden: Boolean)
    data class Summary(val key: String, val avg: Float, val count: Int, val dist: List<Int>, val reviews: List<Review>, val total: Int, val mine: Mine?)

    private val _cache = MutableStateFlow<Map<String, Summary>>(emptyMap())
    val cache: StateFlow<Map<String, Summary>> = _cache.asStateFlow()

    fun key(book: Book): String = app.community.bookRoom(book.title, book.author)

    private fun put(s: Summary) {
        _cache.value = _cache.value + (s.key to s)
    }

    private fun body(book: Book): JSONObject = JSONObject().put("key", key(book)).put("title", book.title).put("author", book.author)

    suspend fun load(book: Book): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching { parse(app.account.chat("rate/get", body(book))).also(::put) }
    }

    suspend fun list(book: Book, from: Int): Result<List<Review>> = withContext(Dispatchers.IO) {
        runCatching { app.account.chat("rate/list", body(book).put("upto", from)).optJSONArray("reviews").objects().map(::parseReview) }
    }

    suspend fun rate(book: Book, stars: Float?): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            if (app.account.state.value.login == null) error("auth")
            parse(app.account.chat("rate/set", body(book).put("p", (stars ?: 0f).toDouble()))).also(::put)
        }
    }

    suspend fun publish(book: Book, text: String, spoiler: Boolean): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching { parse(app.account.chat("rate/review", body(book).put("on", true).put("text", text).put("kind", if (spoiler) "spoiler" else ""))).also(::put) }
    }

    suspend fun unpublish(book: Book): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching { parse(app.account.chat("rate/review", body(book).put("on", false))).also(::put) }
    }

    suspend fun like(book: Book, review: Review): Result<Review> = withContext(Dispatchers.IO) {
        runCatching {
            val r = parseReview(app.account.chat("rate/like", body(book).put("login", review.login)))
            _cache.value[key(book)]?.let { s -> put(s.copy(reviews = s.reviews.map { if (it.login == r.login) r else it })) }
            r
        }
    }

    suspend fun report(book: Book, review: Review): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            app.account.chat("rate/report", body(book).put("login", review.login).put("reason", "other"))
            Unit
        }
    }

    private fun parse(j: JSONObject): Summary {
        val dist = j.optJSONArray("dist")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: List(5) { 0 }
        val mine = j.optJSONObject("mine")?.let { Mine(it.optDouble("stars", 0.0).toFloat(), it.optBoolean("published"), it.optString("text"), it.optBoolean("hidden")) }
        return Summary(
            key = j.optString("key"),
            avg = j.optDouble("avg", 0.0).toFloat(),
            count = j.optInt("count"),
            dist = dist,
            reviews = j.optJSONArray("reviews").objects().map(::parseReview),
            total = j.optInt("total"),
            mine = mine,
        )
    }

    private fun parseReview(j: JSONObject): Review = Review(
        login = j.optString("login"),
        text = j.optString("text"),
        spoiler = j.optBoolean("spoiler"),
        at = j.optLong("at"),
        stars = j.optDouble("stars", 0.0).toFloat(),
        likes = j.optInt("likes"),
        liked = j.optBoolean("liked"),
    )

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
