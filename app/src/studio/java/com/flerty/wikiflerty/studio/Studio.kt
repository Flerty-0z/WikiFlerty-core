package com.flerty.wikiflerty.studio

import android.content.Context
import android.net.Uri
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.ui.NewsRelease
import com.flerty.wikiflerty.ui.Tips
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

object Studio {
    suspend fun prepare(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val app = context.applicationContext as App
        var books = 0
        var files = 0
        runCatching {
            context.assets.list("studio/files")?.forEach { name ->
                val folder = if (name.endsWith(".ttf") || name.endsWith(".otf")) "Шрифты" else "WikiFlerty Studio"
                if (StudioActivity.saveDownload(context, name, folder)) files++
            }
        }
        val dir = File(context.cacheDir, "studio-books").apply { mkdirs() }
        context.assets.list("studio/library")?.sorted()?.forEach { name ->
            val f = File(dir, name)
            context.assets.open("studio/library/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
            val result = app.library.import(Uri.fromFile(f))
            if (result.isSuccess) books++
            f.delete()
        }
        runCatching {
            val names = context.assets.list("studio/audio")?.sorted().orEmpty()
            if (names.isNotEmpty() && app.audiobooks.books.value.isEmpty()) {
                val adir = File(context.filesDir, "studio-audio").apply { mkdirs() }
                val uris = names.map { name ->
                    val f = File(adir, name)
                    context.assets.open("studio/audio/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
                    Uri.fromFile(f)
                }
                app.audiobooks.importFiles(uris, "Тестовая аудиокнига")
            }
            val names2 = context.assets.list("studio/audio2")?.sorted().orEmpty()
            if (names2.isNotEmpty() && app.audiobooks.books.value.none { it.title.startsWith("Повести Белкина") }) {
                val adir = File(context.filesDir, "studio-audio2").apply { mkdirs() }
                val uris = names2.map { name ->
                    val f = File(adir, name)
                    context.assets.open("studio/audio2/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
                    Uri.fromFile(f)
                }
                app.audiobooks.importFiles(uris, "Повести Белкина")?.let { ab ->
                    app.library.books.value.firstOrNull { it.title.startsWith("Повести Белкина") }?.let { tb -> app.audiobooks.update(ab.id) { it.copy(bookId = tb.id) } }
                }
            }
            val names3 = context.assets.list("studio/audio3")?.sorted().orEmpty()
            if (names3.isNotEmpty() && app.audiobooks.books.value.none { it.title.startsWith("Белкин в двух частях") }) {
                val adir = File(context.filesDir, "studio-audio3").apply { mkdirs() }
                val uris = names3.map { name ->
                    val f = File(adir, name)
                    context.assets.open("studio/audio3/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
                    Uri.fromFile(f)
                }
                app.audiobooks.importFiles(uris, "Белкин в двух частях")?.let { ab ->
                    app.library.books.value.firstOrNull { it.title.startsWith("Повести Белкина") }?.let { tb -> app.audiobooks.update(ab.id) { it.copy(bookId = tb.id) } }
                }
            }
        }.onFailure { android.util.Log.w(StudioDriver.TAG, "audio seed failed", it) }
        runCatching { seed(app) }.onFailure { android.util.Log.w(StudioDriver.TAG, "seed failed", it) }
        quiet(context)
        books to files
    }

    private suspend fun seed(app: App) {
        val books = app.library.books.value
        fun book(title: String) = books.firstOrNull { it.title.contains(title, true) }
        withContext(Dispatchers.Main) {
            app.style.update { com.flerty.wikiflerty.ui.Kit.NewYear.applyTo(it.copy(mode = com.flerty.wikiflerty.ui.ThemeMode.Dark.id), false) }
        }
        listOf("Капитанская дочка", "Герой нашего времени", "Отцы и дети").forEachIndexed { i, t ->
            book(t)?.let { app.library.addToSeries(it.id, "Школьная классика", (i + 1).toDouble()) }
        }
        mapOf(
            "Капитанская дочка" to listOf("любимое", "перечитать"),
            "Белая гвардия" to listOf("перечитать", "война"),
            "Герой нашего времени" to listOf("любимое"),
            "Отцы и дети" to listOf("школа"),
            "Муму" to listOf("школа", "короткое"),
            "Вий" to listOf("мистика", "короткое"),
            "Гранатовый браслет" to listOf("любимое", "короткое"),
        ).forEach { (t, tags) -> book(t)?.let { app.library.setTags(it.id, tags) } }
        withContext(Dispatchers.Main) {
            app.libraryPrefs.update { it.copy(seriesShelves = listOf("Школьная классика"), tagShelves = listOf("любимое")) }
        }
        val kd = book("Капитанская дочка") ?: return
        app.dictionary.add("ментор", "Наставник и воспитатель: тот, кто учит, опекает и даёт советы.", "Другого ментора я и не желал.", kd.id, kd.title, null)
        app.dictionary.add("недоросль", "Дворянский юноша, ещё не поступивший на службу; в шутку — недоучка.", "Я жил недорослем, гоняя голубей.", kd.id, kd.title, null)
        app.dictionary.add("борзой", "Порода охотничьих собак: быстрые, поджарые, с узкой мордой.", "мог очень здраво судить о свойствах борзого кобеля", kd.id, kd.title, null)
        app.dictionary.add("надзор", "Присмотр и наблюдение за кем-то, контроль.", "Под его надзором на двенадцатом году выучился я русской грамоте", kd.id, kd.title, null)
        val sav = app.characters.save(kd.id, null, "Савельич", "Дядька Петруши, верный слуга семьи Гринёвых")
        app.characters.edit(sav.id) { it.copy(role = "Слуга и дядька Петра Гринёва", aliases = listOf("Архип Савельич", "дядька")) }
        val bop = app.characters.save(kd.id, null, "Бопре", "Француз-гувернёр, бывший парикмахер и солдат")
        app.characters.edit(bop.id) { it.copy(role = "Учитель Петруши", aliases = listOf("мусье", "француз")) }
    }

    fun calm(app: App) {
        val now = System.currentTimeMillis()
        app.achievements.merge(JSONObject().apply { com.flerty.wikiflerty.data.Achievements.all.forEach { put(it.id, now) } })
        while (true) {
            val q = app.achievements.queue.value
            if (q.isEmpty()) break
            app.achievements.dismiss(q.first().id, q.size)
        }
    }

    fun quiet(context: Context) {
        runCatching { calm(context.applicationContext as App) }
        Tips.markTour(context)
        Tips.markReaderCoach(context)
        Tips.markRelease(context, NewsRelease)
        Tips.markVersion(context, Tips.versionCode(context))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile
    var filming = false
        private set

    fun film(context: Context, scene: String) {
        if (filming) return
        filming = true
        val app = context.applicationContext
        val dir = File(app.getExternalFilesDir(null), "wf").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        fun log(text: String) {
            android.util.Log.i(StudioDriver.TAG, text)
            File(dir, "app.log").appendText(text + "\n")
        }
        FrameProbe.start(app as android.app.Application)
        com.flerty.wikiflerty.tts.ReadAloud.trace = { line -> log("TTS $line") }
        if (scene == "check25" || scene == "check25b" || scene == "check26a") (app as App).readerSettings.update { it.copy(ttsEngine = com.flerty.wikiflerty.tts.NeuralVoices.PIPER) }
        if (scene == "ttsjump" || scene == "memsoak") (app as App).readerSettings.update { it.copy(ttsEngine = com.flerty.wikiflerty.tts.NeuralVoices.SILENT) }
        if (scene == "community" || scene == "profilestats" || scene == "promo3" || scene == "promo5" || scene == "promo6" || scene == "promo8" || scene == "promo9") communityDemo(app as App)
        if (scene == "family" || scene == "profilestats" || scene == "spots" || scene == "effects") familyDemo(app as App)
        val promo = scene.startsWith("promo")
        val club = scene == "clubjoin" || scene == "clubread" || scene == "promo" || scene == "promo2" || scene == "promo4" || scene == "promo5"
        val clubScene = if (promo) "clubread" else scene
        if (scene == "bigpdf") scope.launch(Dispatchers.IO) {
            runCatching {
                val a = app as App
                val f = File(app.cacheDir, "big.pdf")
                app.assets.open("studio/big/big.pdf").use { input -> f.outputStream().use { input.copyTo(it) } }
                val t0 = SystemClock.uptimeMillis()
                val r = a.library.import(Uri.fromFile(f))
                log("BIGPDF import ${SystemClock.uptimeMillis() - t0}ms ok=${r.isSuccess} ${r.exceptionOrNull()?.message} file=${r.getOrNull()?.fileName}")
                val b = r.getOrNull() ?: return@runCatching
                val mapFile = com.flerty.wikiflerty.data.convert.PdfPageMap.file(app, b.id)
                mapFile.writeText(org.json.JSONObject(mapFile.readText()).put("v", 3).toString())
                log("BIGPDF needs=${a.library.needsPdfText(b)}")
                val t1 = SystemClock.uptimeMillis()
                val b2 = a.library.ensurePdfText(b)
                log("BIGPDF rebuild ${SystemClock.uptimeMillis() - t1}ms file=${b2.fileName} needs=${a.library.needsPdfText(b2)}")
                File(a.filesDir, "books/${b.id}.epub").writeText("broken")
                log("BIGPDF broken needs=${a.library.needsPdfText(b2)}")
                val t2 = SystemClock.uptimeMillis()
                val b3 = a.library.ensurePdfText(b2)
                log("BIGPDF repair ${SystemClock.uptimeMillis() - t2}ms file=${b3.fileName} needs=${a.library.needsPdfText(b3)}")
            }.onFailure { log("BIGPDF fail $it") }
        }
        if (scene == "effects" || promo) (app as App).getSharedPreferences("celebrations", 0).edit().putLong("medal-flash", 1L).putLong("cloud-limit-flerty", 1L).putLong("support-until-flerty", 1L).putStringSet("family-flerty", setOf("flerty", "mama_reads")).apply()
        val memory = scope.launch {
            val rt = Runtime.getRuntime()
            val began = SystemClock.uptimeMillis()
            while (true) {
                val used = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
                val native = android.os.Debug.getNativeHeapAllocatedSize() / 1_048_576
                log("MEM t=${(SystemClock.uptimeMillis() - began) / 1000}s java=${used}MB max=${rt.maxMemory() / 1_048_576}MB native=${native}MB threads=${Thread.activeCount()}")
                delay(5000)
            }
        }
        scope.launch {
            runCatching {
                val prepared = prepare(app)
                log("prepared books=${prepared.first} files=${prepared.second}")
                com.flerty.wikiflerty.ui.clubSearchTrace = { log("CLUBSEARCH $it") }
                if (promo) withContext(Dispatchers.IO) { promoDemo(app as App) }
                if (scene == "promo5" || scene == "promo6" || scene == "promo8" || scene == "promo9" || scene == "backs" || scene == "check21" || scene == "check21b" || scene == "check22" || scene == "check23" || scene == "check24" || scene == "check25" || scene == "check25b" || scene == "check26a") withContext(Dispatchers.IO) { runCatching { promo5Demo(app as App) }.onFailure { log("promo5 ${it.message}") } }
                if (club) withContext(Dispatchers.IO) { ClubJoin.setup(app as App, clubScene, ::log) }
                val scenario = scenario(app, scene) ?: error("no scenario $scene")
                var driver = StudioDriver.instance
                val end = SystemClock.uptimeMillis() + 20_000
                while (driver == null && SystemClock.uptimeMillis() < end) {
                    delay(250)
                    driver = StudioDriver.instance
                }
                driver ?: error("driver not running")
                quiet(app)
                app.startActivity(Intent().setClassName(app, "com.flerty.wikiflerty.ui.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                delay(3000)
                quiet(app)
                File(dir, "ready").writeText(SystemClock.uptimeMillis().toString())
                delay(800)
                driver.run(scenario, false) { ok, message ->
                    File(dir, "marks.json").writeText(
                        JSONObject()
                            .put("scene", scene)
                            .put("ok", ok)
                            .put("message", message)
                            .put("startedAt", driver.startedAt)
                            .put("width", app.resources.displayMetrics.widthPixels)
                            .put("height", app.resources.displayMetrics.heightPixels)
                            .put("density", app.resources.displayMetrics.density.toDouble())
                            .put("steps", driver.marks)
                            .toString(1),
                    )
                    if (driver.screen.isNotEmpty()) File(dir, "screen.txt").writeText(driver.screen)
                    log("result ok=$ok $message")
                    memory.cancel()
                    if (club) kotlinx.coroutines.runBlocking(Dispatchers.IO) { ClubJoin.cleanup(app as App, ::log) }
                    if (scene == "memsoak") {
                        runCatching {
                            Runtime.getRuntime().gc()
                            Thread.sleep(800)
                            Runtime.getRuntime().gc()
                            val rt = Runtime.getRuntime()
                            log("MEM final java=${(rt.totalMemory() - rt.freeMemory()) / 1_048_576}MB")
                            android.os.Debug.dumpHprofData(File(dir, "heap.hprof").absolutePath)
                            log("heap dumped ${File(dir, "heap.hprof").length() / 1_048_576}MB")
                        }.onFailure { log("heap dump failed: $it") }
                    }
                    File(dir, "done").writeText(if (ok) "ok" else "fail")
                    filming = false
                }
            }.onFailure {
                log("film failed: $it")
                File(dir, "done").writeText("error $it")
                filming = false
            }
        }
    }

    fun scenario(context: Context, id: String): Scenario? {
        val cached = File(context.filesDir, "scenarios/$id.json").takeIf { it.exists() }?.readText()
        val raw = cached ?: runCatching { context.assets.open("studio/scenarios/$id.json").bufferedReader().readText() }.getOrNull() ?: return null
        return Scenario.parse(id, raw)
    }
}

private suspend fun promoDemo(app: App) {
    val books = app.library.books.value
    fun book(title: String) = books.firstOrNull { it.title.contains(title, true) }
    val done = listOf("Отцы и дети", "Муму", "Вий", "Гранатовый браслет", "Белая гвардия", "Дама с собачкой").mapNotNull { book(it) }
    val now = listOf("Капитанская дочка", "Герой нашего времени").mapNotNull { book(it) }
    val later = books.filter { b -> done.none { it.id == b.id } && now.none { it.id == b.id } }.take(4)
    done.forEachIndexed { i, b -> app.library.setRating(b.id, if (i % 3 == 0) 4.5f else 5f, "") }
    now.forEach { app.library.setStatus(it.id, com.flerty.wikiflerty.data.ReadStatus.Reading) }
    later.forEach { app.library.setStatus(it.id, com.flerty.wikiflerty.data.ReadStatus.Planned) }
    val pool = (done + now).ifEmpty { books }
    if (pool.isEmpty()) return
    val today = java.time.LocalDate.now()
    val rnd = java.util.Random(11)
    val days = JSONObject()
    var d = today
    var i = 0
    while (d.year == today.year) {
        val streak = i < 12
        if (streak || rnd.nextFloat() < 0.55f) {
            val b = pool[(i / 23) % pool.size]
            val minutes = 12 + rnd.nextInt(if (d.dayOfWeek.value >= 6) 70 else 40)
            days.put(d.toString(), JSONObject().put(b.statsKey, JSONObject().put("ms", minutes * 60_000L).put("pages", minutes / 2 + rnd.nextInt(6))))
        }
        d = d.minusDays(1)
        i++
    }
    app.stats.merge(days)
    app.stats.save()
}

private suspend fun promo5Demo(app: App) {
    val lib = app.library
    val until = SystemClock.uptimeMillis() + 15_000
    while (lib.books.value.none { it.title.contains("Отцы и дети", true) } && SystemClock.uptimeMillis() < until) delay(250)
    android.util.Log.i("WFStudio", "promo5 books=${lib.books.value.size}")
    if (lib.books.value.none { it.title == "Мастер и Маргарита" }) {
        val paper = lib.addPaper("Мастер и Маргарита", "Михаил Булгаков", 480, null)
        lib.setStatus(paper.id, com.flerty.wikiflerty.data.ReadStatus.Reading)
        val quotes = listOf(
            Triple(31, "Никогда и ничего не просите! Никогда и ничего, и в особенности у тех, кто сильнее вас.", "Вот это про гордость"),
            Triple(118, "Рукописи не горят.", ""),
            Triple(204, "Тот, кто любит, должен разделять участь того, кого он любит.", "Перечитать эту главу"),
        )
        quotes.forEach { (page, text, thought) ->
            app.notes.create(paper.id, com.flerty.wikiflerty.ui.paperLocator(page, 480), text, thought, com.flerty.wikiflerty.data.NoteColors.default, null)
        }
    }
    lib.books.value.firstOrNull { it.title == "Мастер и Маргарита" }?.let { mm ->
        if (app.paper.sessions.value.isEmpty()) {
            val day = 86_400_000L
            val now = System.currentTimeMillis()
            listOf(Triple(5, 1, 18), Triple(4, 18, 52), Triple(2, 52, 61), Triple(1, 61, 90), Triple(0, 90, 104)).forEach { (ago, a, b) ->
                app.paper.add(mm, a, b, now - ago * day - 3_600_000L, (b - a) * 90_000L, "")
            }
        }
    }
    val kd = lib.books.value.firstOrNull { it.title == "Капитанская дочка" }
    if (kd != null && app.characters.characters.value.none { it.bookId == kd.id && it.name == "Пётр Гринёв" }) {
        val ch = app.characters
        val masha = ch.save(kd.id, null, "Маша Миронова", "Дочь коменданта Белогорской крепости")
        ch.edit(masha.id) { it.copy(role = "Возлюбленная Петра", aliases = listOf("Марья Ивановна", "Маша")) }
        val pug = ch.save(kd.id, null, "Пугачёв", "Предводитель восстания, «вожатый» из бурана")
        ch.edit(pug.id) { it.copy(role = "Самозванец", aliases = listOf("Емельян Пугачёв", "вожатый")) }
        val shv = ch.save(kd.id, null, "Швабрин", "Офицер, сосланный в крепость за дуэль")
        ch.edit(shv.id) { it.copy(role = "Соперник Петра", aliases = listOf("Алексей Иванович")) }
        val pg = ch.save(kd.id, null, "Пётр Гринёв", "Рассказчик, молодой офицер, едет служить в Оренбург")
        ch.edit(pg.id) {
            it.copy(
                role = "Главный герой",
                aliases = listOf("Петруша", "Гринёв", "Пётр Андреич"),
                looks = "Семнадцать лет, недоросль, горячий и честный",
                ties = "Савельич — верный дядька, спасает от беды\nМаша Миронова — любовь всей жизни\nПугачёв — враг, который помнит добро\nШвабрин — соперник и предатель\nБопре — бывший гувернёр",
                quotes = listOf("Береги честь смолоду.", "Не приведи бог видеть русский бунт, бессмысленный и беспощадный!"),
            )
        }
    }
    val finished = lib.books.value.firstOrNull { it.title.contains("Отцы и дети", true) }
    if (finished != null && finished.rounds.isEmpty()) {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        lib.reread(finished.id, com.flerty.wikiflerty.data.ReadRound(now - 400 * day, now - 380 * day, 6 * 3_600_000L, 288, 14, 4.5f))
        lib.reread(finished.id, com.flerty.wikiflerty.data.ReadRound(now - 60 * day, now - 41 * day, 5 * 3_600_000L + 1_800_000L, 288, 11, 5f))
        android.util.Log.i("WFStudio", "promo5 rounds=${lib.books.value.firstOrNull { it.id == finished.id }?.rounds?.size}")
    }
}

private fun familyDemo(app: App) {
    val now = System.currentTimeMillis()
    val gb = 1L shl 30
    val family = com.flerty.wikiflerty.sync.Account.Family(owner = "flerty", members = listOf("mama_reads", "danya"), seats = 4, active = true, until = now + 24L * 86_400_000, pool = 30 * gb, used = 7 * gb + 380L * (1L shl 20), usage = mapOf("flerty" to 4 * gb + 200L * (1L shl 20), "mama_reads" to 2 * gb + 100L * (1L shl 20), "danya" to gb + 80L * (1L shl 20)))
    app.account.demo(
        com.flerty.wikiflerty.sync.Account.State(
            login = "flerty", used = 3 * gb + 120L * (1L shl 20), limit = 30 * gb - 4 * gb, plan = "family", until = now + 24L * 86_400_000,
            base = 500L * (1L shl 20), payOn = true, shopOn = true, loaded = true, family = family, email = "reader@example.com", mailOn = true,
        ),
    )
}

private fun communityDemo(app: App) {
    val now = System.currentTimeMillis()
    fun m(i: Int, login: String, text: String, ago: Long, admin: Boolean = false, reading: String = "", reply: Pair<Int, String>? = null, quote: com.flerty.wikiflerty.sync.Community.Quote? = null, book: com.flerty.wikiflerty.sync.Community.BookRef? = null, reacts: Map<String, List<String>> = emptyMap()) =
        com.flerty.wikiflerty.sync.Community.Msg((now - ago) * 1000 + i, i.toLong(), "general", login, admin, text, now - ago, reading, reply?.let { com.flerty.wikiflerty.sync.Community.Ref((now - 3_600_000L) * 1000 + it.first, it.second, "Кто дочитал «Дракулу»?") }, quote, book, reacts, false)
    val msgs = listOf(
        m(1, "lisa_reads", "Кто дочитал «Дракулу»? Концовка мне показалась слишком быстрой", 3_600_000, reading = "Дракула"),
        m(2, "mark_t", "Согласен, но дневниковый формат держит до конца", 3_500_000, reading = "Три мушкетёра", reacts = mapOf("thumb" to listOf("a", "b", "c", "d"), "heart" to listOf("e", "f"))),
        m(3, "f1erty0z", "Друзья, в чате можно делиться цитатами прямо из книги — выделите текст и нажмите «В чат»", 1_800_000, admin = true, reacts = mapOf("heart" to List(18) { "u$it" }, "flame" to List(7) { "v$it" })),
        m(4, "lisa_reads", "Попробовала, красиво!", 1_200_000, reading = "Мастер и Маргарита", quote = com.flerty.wikiflerty.sync.Community.Quote("Рукописи не горят.", "Мастер и Маргарита", "М. Булгаков", "Глава 24"), reacts = mapOf("heart" to List(9) { "w$it" }, "mark" to listOf("x", "y", "z"))),
        m(5, "flerty", "А мне посоветовали вот это, кто читал?", 240_000, reading = "Шерлок Холмс", book = com.flerty.wikiflerty.sync.Community.BookRef("Остров сокровищ", "Р. Л. Стивенсон", 3)),
        m(6, "mark_t", "Дочитал, финал и правда быстрый, но мне зашло", 180_000, reading = "Три мушкетёра", reply = 1 to "lisa_reads"),
        m(7, "danya", "Попробуй ещё «Убийство в Восточном экспрессе»", 120_000, reading = "Остров сокровищ"),
    )
    val rooms = listOf(
        com.flerty.wikiflerty.sync.Community.Room("general", "Общий", "chat", 12, com.flerty.wikiflerty.sync.Community.Preview(msgs.last().id, "danya", msgs.last().text, msgs.last().at)),
        com.flerty.wikiflerty.sync.Community.Room("reading", "Что читаю", "book", 5, com.flerty.wikiflerty.sync.Community.Preview(1, "mark_t", "Начал «Трёх мушкетёров», пока бодро", now - 1_500_000)),
        com.flerty.wikiflerty.sync.Community.Room("advice", "Посоветуйте книгу", "search", 3, com.flerty.wikiflerty.sync.Community.Preview(2, "sova_night", "Что-то похожее на «Шерлока»?", now - 2_400_000)),
        com.flerty.wikiflerty.sync.Community.Room("audio", "Аудиокниги", "head", 2, com.flerty.wikiflerty.sync.Community.Preview(3, "danya", "Слушаю «Остров сокровищ» на 1.25×", now - 5_400_000)),
        com.flerty.wikiflerty.sync.Community.Room("comics", "Комиксы", "comic", 1, com.flerty.wikiflerty.sync.Community.Preview(4, "alex_k", "«Маленький Немо» — шедевр", now - 9_000_000)),
        com.flerty.wikiflerty.sync.Community.Room("ideas", "Идеи для WikiFlerty", "bulb", 4, com.flerty.wikiflerty.sync.Community.Preview(5, "knigoman", "Тёмная тема для словаря", now - 20_000_000)),
    )
    val state = com.flerty.wikiflerty.sync.Community.State(
        loaded = true, on = true, slow = 10, online = 24, rooms = rooms,
        me = com.flerty.wikiflerty.sync.Community.Me(login = "flerty", accepted = true, admin = true, reports = 2, mentions = listOf(com.flerty.wikiflerty.sync.Community.Mention(9, "general", "mark_t", "@flerty отличная идея с цитатами", now - 300_000))),
        pin = "Вышло большое обновление: сообщество, аудиокниги и комиксы. Пишите идеи в «Идеях»!",
        latest = com.flerty.wikiflerty.sync.Community.Preview(msgs.last().id, "danya", msgs.last().text, msgs.last().at, "general", "Общий"),
        goal = com.flerty.wikiflerty.sync.Community.Goal("2026-11", 100000, 62480, 412),
        quote = com.flerty.wikiflerty.sync.Community.DayQuote(4, "general", "lisa_reads", "Рукописи не горят.", "Мастер и Маргарита", "М. Булгаков", 12),
        sprint = com.flerty.wikiflerty.sync.Community.Sprint(77, "lisa_reads", now - 240_000, now + 1_260_000, 25, listOf(com.flerty.wikiflerty.sync.Community.Runner("lisa_reads", 14), com.flerty.wikiflerty.sync.Community.Runner("mark_t", 11), com.flerty.wikiflerty.sync.Community.Runner("danya", 6)), false, now, false),
    )
    val hide = setOf(com.flerty.wikiflerty.ui.StatsView.RATINGS, com.flerty.wikiflerty.ui.StatsView.THEMES)
    val stats = runCatching { com.flerty.wikiflerty.ui.StatsView.parse("mark_t", com.flerty.wikiflerty.ui.StatsView.snapshot(app), hide) }.getOrNull()
    val profiles = listOf(com.flerty.wikiflerty.sync.Community.Profile("mark_t", false, now - 20L * 86_400_000, "Три мушкетёра", 38, 47, 31, 212, app.achievements.unlocked.value.keys.take(4).toList(), stats = stats, hide = hide))
    app.community.demo(state, com.flerty.wikiflerty.sync.Community.RoomView(msgs = msgs, loaded = true, online = 12, more = false), profiles)
}


private object ClubJoin {
    private const val PASS = "studio-pass-1"
    private var guest = ""
    private val tokens = mutableListOf<String>()

    private fun reg(app: App, login: String): String {
        val sync = java.util.UUID.randomUUID().toString().replace("-", "")
        val t = app.account.studioCall("register", JSONObject().put("login", login).put("password", PASS).put("sync", sync), null).getString("token")
        tokens += t
        return t
    }

    private fun loc(text: String, progression: Double) = JSONObject()
        .put("href", "OEBPS/c1.xhtml").put("type", "application/xhtml+xml")
        .put("locations", JSONObject().put("progression", progression).put("totalProgression", 0.001))
        .put("text", JSONObject().put("highlight", text)).toString()

    suspend fun setup(app: App, scene: String, log: (String) -> Unit) {
        runCatching {
            com.flerty.wikiflerty.data.OpdsStore.suggested.firstOrNull()?.let { c -> if (app.opds.catalogs.value.none { it.url == c.url }) app.opds.add(c) }
            val tag = java.lang.Long.toString(System.currentTimeMillis() % 1_000_000L, 36)
            guest = "studio_g$tag"
            app.account.register(guest, PASS).getOrThrow()
            log("club guest=$guest")
            val host = reg(app, "lisa_$tag")
            val book = app.library.books.value.firstOrNull { it.title.contains("Капитанская") }
            val title = if (scene == "clubread" && book != null) book.title else "Pride and Prejudice"
            val author = if (scene == "clubread" && book != null) book.author else "Jane Austen"
            fun call(op: String, body: JSONObject, t: String) = app.account.studioCall("chat/club/$op", body, t)
            val id = call("create", JSONObject().put("key", app.clubs.key(title, author)).put("title", title).put("author", author), host).getJSONObject("club").getString("id")
            if (scene == "clubread") {
                val mark = reg(app, "mark_$tag")
                call("invite", JSONObject().put("club", id).put("login", "mark_$tag"), host)
                call("answer", JSONObject().put("club", id).put("on", true), mark)
                call("progress", JSONObject().put("club", id).put("p", 0.05).put("ch", 1).put("chTitle", "Сержант гвардии"), host)
                call("progress", JSONObject().put("club", id).put("p", 0.42).put("ch", 6).put("chTitle", "Пугачёвщина"), host)
                call("progress", JSONObject().put("club", id).put("p", 0.17).put("ch", 3).put("chTitle", "Крепость"), mark)
                val n1 = call("note", JSONObject().put("club", id).put("ref", "s1").put("ch", 1).put("p", 0.001).put("loc", loc("Нас было девять человек детей.", 0.12))
                    .put("excerpt", "Нас было девять человек детей. Все мои братья и сестры умерли во младенчестве.").put("text", "Одной фразой — и весь быт XVIII века").put("color", "#FFE0475F"), host).getJSONObject("note")
                val n2 = call("note", JSONObject().put("club", id).put("ref", "s2").put("ch", 1).put("p", 0.002).put("loc", loc("С пятилетнего возраста отдан я был на руки стремянному Савельичу", 0.2))
                    .put("excerpt", "С пятилетнего возраста отдан я был на руки стремянному Савельичу").put("text", "Савельич — лучший персонаж книги, спорим?").put("color", "#FF6E8EFF"), mark).getJSONObject("note")
                call("react", JSONObject().put("club", id).put("id", n1.getLong("id")).put("kind", "heart"), mark)
                call("react", JSONObject().put("club", id).put("id", n2.getLong("id")).put("kind", "flame"), host)
                call("reply", JSONObject().put("club", id).put("id", n2.getLong("id")).put("text", "Согласна, без него Гринёв бы пропал"), host)
                call("note", JSONObject().put("club", id).put("ref", "s3").put("ch", 5).put("p", 0.31).put("loc", "").put("excerpt", "Береги честь смолоду").put("text", "Вот тут меня пробрало").put("color", "#FFE0475F"), host)
                call("note", JSONObject().put("club", id).put("ref", "s4").put("ch", 6).put("p", 0.4).put("loc", "").put("excerpt", "Пугачёв").put("text", "Не ожидала такого поворота").put("color", "#FFE0475F"), host)
            }
            call("invite", JSONObject().put("club", id).put("login", guest), host)
            if (scene == "clubjoin") call("progress", JSONObject().put("club", id).put("p", 0.18).put("ch", 6).put("chTitle", "Chapter 7"), host)
            app.clubs.refresh()
            log("club ready id=$id invites=${app.clubs.invites.value.size}")
            if (scene == "clubread") kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                log("CLUBSEARCH probe " + com.flerty.wikiflerty.ui.clubSearchProbe(app, "Pride and Prejudice", "Jane Austen"))
                log("CLUBSEARCH probe2 " + com.flerty.wikiflerty.ui.clubSearchProbe(app, "Alice's Adventures in Wonderland", "Lewis Carroll"))
            }
        }.onFailure { log("club setup failed: $it") }
    }

    suspend fun cleanup(app: App, log: (String) -> Unit) {
        tokens.forEach { t -> runCatching { app.account.studioCall("delete", JSONObject().put("password", PASS), t) }.onSuccess { log("club helper deleted") }.onFailure { log("club helper delete failed: $it") } }
        if (guest.isNotEmpty() && app.account.state.value.login == guest) {
            app.account.deleteAccount(PASS).onSuccess { log("club guest deleted") }.onFailure { log("club guest delete failed: $it") }
        }
    }
}
