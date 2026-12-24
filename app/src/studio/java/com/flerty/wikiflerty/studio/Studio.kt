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
    suspend fun prepare(context: Context, scene: String = ""): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val app = context.applicationContext as App
        if (scene.startsWith("promowinter")) return@withContext winter(context, app, scene) to 0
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

    private suspend fun winter(context: Context, app: App, scene: String): Int {
        val ids = ArrayList<String>()
        val dir = File(context.cacheDir, "studio-winter").apply { mkdirs() }
        context.assets.list("studio/winter")?.sorted()?.forEach { name ->
            val f = File(dir, name)
            context.assets.open("studio/winter/$name").use { input -> f.outputStream().use { input.copyTo(it) } }
            app.library.import(Uri.fromFile(f)).getOrNull()?.let { ids += it.id }
            f.delete()
        }
        context.assets.list("studio/winterimg")?.forEach { name ->
            context.assets.open("studio/winterimg/$name").use { input -> File(context.filesDir, name).outputStream().use { input.copyTo(it) } }
        }
        withContext(Dispatchers.Main) {
            app.style.update { com.flerty.wikiflerty.ui.Kit.NewYear.applyTo(it.copy(mode = com.flerty.wikiflerty.ui.ThemeMode.Dark.id), false) }
            app.libraryPrefs.update { it.copy(bookOrder = ids, sort = com.flerty.wikiflerty.data.LibrarySort.Manual) }
        }
        val books = app.library.books.value
        books.firstOrNull { it.title.startsWith("Ночь перед") }?.let { b ->
            android.graphics.BitmapFactory.decodeFile(File(context.filesDir, "night_spine.jpg").path)?.let { com.flerty.wikiflerty.ui.Spines.save(context, b.id, it) }
        }
        val kd = books.firstOrNull { it.title == "Капитанская дочка" }
        if (kd != null) {
            val ch = app.characters
            suspend fun hero(name: String, note: String, role: String, names: List<String>, tint: Long) {
                val c = ch.save(kd.id, null, name, note)
                ch.edit(c.id) { it.copy(role = role, aliases = names, color = tint) }
            }
            hero("Савельич", "Дядька Петруши, верный слуга семьи Гринёвых", "Слуга и дядька Петра Гринёва", listOf("дядька"), 0L)
            hero("Пугачёв", "Предводитель восстания, «вожатый» из бурана", "Самозванец", listOf("Пугачев", "Емельян Пугачёв"), 0xFFEF6B6BL)
            hero("Марья Ивановна", "Дочь коменданта Белогорской крепости", "Возлюбленная Петра", listOf("Маша Миронова", "Маша"), 0xFFF08FA8L)
            hero("Швабрин", "Офицер, сосланный в крепость за дуэль", "Соперник Петра", listOf("Алексей Иванович"), 0xFF6FA8F5L)
        }
        if (scene.startsWith("promowinterpage")) runCatching { page(context, app) }.onFailure { android.util.Log.w(StudioDriver.TAG, "page seed failed", it) }
        quiet(context)
        return ids.size
    }

    private suspend fun page(context: Context, app: App) {
        val books = app.library.books.value
        fun book(title: String) = books.firstOrNull { it.title.startsWith(title) }
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now()
        val done = listOf("Белый Клык", "Маленькая принцесса", "Анна Каренина", "Приключения Шерлока", "Гордость и", "Остров сокровищ", "Евгений Онегин", "Дракула", "Портрет Дориана").mapNotNull { book(it) }
        done.forEachIndexed { i, b ->
            app.library.setRating(b.id, if (i % 4 == 3) 4.5f else 5f, "")
            val end = today.withDayOfYear((today.dayOfYear - 6) * (i + 1) / done.size).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            app.library.setDates(b.id, end - 12 * 86_400_000L, end)
        }
        listOf("Зов предков", "Моби Дик", "Вишнёвый сад", "Преступление").mapNotNull { book(it) }.forEach { app.library.setStatus(it.id, com.flerty.wikiflerty.data.ReadStatus.Planned) }
        val now = System.currentTimeMillis()
        book("Ночь перед")?.let { app.library.applyProgress(it.id, null, 0.62, now - 90_000_000L); app.library.setRating(it.id, 5f, ""); app.library.setStatus(it.id, com.flerty.wikiflerty.data.ReadStatus.Reading) }
        val kd = book("Капитанская") ?: return
        app.library.applyProgress(kd.id, null, 0.37, now - 600_000L)
        val pool = done + kd
        val rnd = java.util.Random(24)
        val days = JSONObject()
        var d = today
        var i = 0
        while (d.year == today.year) {
            if (i < 16 || rnd.nextFloat() < 0.62f) {
                val b = if (i < 6) kd else pool[(i / 38) % pool.size]
                val minutes = if (i < 16) 38 + rnd.nextInt(30) else 14 + rnd.nextInt(if (d.dayOfWeek.value >= 6) 70 else 44)
                days.put(d.toString(), JSONObject().put(b.statsKey, JSONObject().put("ms", minutes * 60_000L).put("pages", minutes * 9 / 10 + rnd.nextInt(8))))
            }
            d = d.minusDays(1)
            i++
        }
        app.stats.merge(days)
        app.stats.save()
        listOf(
            Triple("недоросль", "Дворянский юноша, ещё не поступивший на службу. В шутку — недоучка.", "Я жил недорослем, гоняя голубей."),
            Triple("буран", "Сильная метель в степи.", "Ну, барин, беда: буран!"),
            Triple("тулуп", "Длинная меховая шуба, не крытая сукном.", "Заячий тулуп пришёлся вожатому не впору."),
            Triple("ямщик", "Возница на почтовых и ямских лошадях.", "Ямщик поскакал, но всё поглядывал на восток."),
            Triple("черевички", "Нарядные женские сапожки на каблуке.", "Кузнец Вакула летит за черевичками для Оксаны."),
            Triple("кибитка", "Крытая дорожная повозка, зимой — сани с верхом.", "Кибитка тихо подвигалась, то въезжая на сугроб, то обрушаясь в овраг."),
        ).forEach { (word, meaning, line) -> app.dictionary.add(word, meaning, line, kd.id, kd.title, null) }
        withContext(Dispatchers.Main) { app.libraryPrefs.update { it.copy(dailyGoalMinutes = 30, dailyGoalPages = true, yearGoalBooks = 10) } }
        app.readerSettings.update { it.copy(fontSize = 1.25) }
        app.characters.characters.value.firstOrNull { it.bookId == kd.id && it.name == "Марья Ивановна" }?.let { c ->
            app.characters.edit(c.id) {
                it.copy(
                    looks = "Лет восемнадцати, круглолицая, румяная, светло-русые волосы гладко зачёсаны за уши",
                    ties = "Пётр Гринёв — жених\nВасилиса Егоровна — мать\nШвабрин — держал её под замком\nСавельич — вёз письма и берёг",
                    quotes = listOf("Без их благословения не будет тебе счастия.", "Я приехала просить милости, а не правосудия."),
                )
            }
            app.characters.setAvatar(c.id, Uri.fromFile(File(context.filesDir, "audio_masha.jpg")))
        }
        val tints = com.flerty.wikiflerty.data.NoteColors.presets.map { it.second }
        suspend fun note(title: String, page: Int, text: String, thought: String, tint: Int) {
            val b = book(title) ?: return
            app.notes.create(b.id, com.flerty.wikiflerty.ui.paperLocator(page, 400), text, thought, tints[tint], null)
        }
        note("Анна Каренина", 1, "Все счастливые семьи похожи друг на друга, каждая несчастливая семья несчастлива по-своему.", "Лучшее начало романа", 3)
        note("Преступление", 210, "Человек он умный, но чтоб умно поступать — одного ума мало.", "", 2)
        note("Евгений Онегин", 96, "Мы все учились понемногу чему-нибудь и как-нибудь.", "Про меня", 1)
        note("Мёртвые души", 262, "И какой же русский не любит быстрой езды?", "Выучить весь отрывок", 5)
        note("Капитанская", 3, "Береги честь смолоду.", "Главная мысль всей книги", 0)
        val sound = File(context.filesDir, "winter.mp3")
        context.assets.open("studio/winteraudio/01.mp3").use { input -> sound.outputStream().use { input.copyTo(it) } }
        suspend fun audio(key: String, title: String, author: String, names: List<String>, at: Int, ms: Long, link: String?) {
            val made = app.audiobooks.importFiles(listOf(Uri.fromFile(sound)), title) ?: return
            val r = java.util.Random(title.hashCode().toLong())
            val tracks = names.map { made.tracks.first().copy(title = it, durationMs = 900_000L + r.nextInt(740_000)) }
            app.audiobooks.update(made.id) { a ->
                a.copy(title = title, author = author, tracks = tracks, chapters = tracks.mapIndexed { n, t -> com.flerty.wikiflerty.audio.AudioChapter(t.title, n, 0) }, track = at, positionMs = ms, bookId = link, lastPlayedAt = now - 3_600_000L)
            }
            app.audiobooks.cover(made.id).apply { parentFile?.mkdirs() }.writeBytes(File(context.filesDir, "audio_$key.jpg").readBytes())
        }
        audio("sherlock", "Приключения Шерлока Холмса", "Артур Конан Дойл", listOf("Скандал в Богемии", "Союз рыжих", "Голубой карбункул", "Пёстрая лента"), 1, 300_000, null)
        audio("queen", "Снежная королева", "Ганс Христиан Андерсен", listOf("Зеркало и его осколки", "Мальчик и девочка", "Цветник", "Принц и принцесса", "Маленькая разбойница"), 2, 420_000, null)
        audio("nut", "Щелкунчик", "Эрнст Гофман", listOf("Сочельник", "Подарки", "Любимец", "Чудеса", "Битва", "Болезнь", "Сказка о твёрдом орехе", "Столица", "Заключение"), 3, 512_000, null)
        audio("kd", "Капитанская дочка", "Александр Пушкин", listOf("Сержант гвардии", "Вожатый", "Крепость", "Поединок", "Любовь", "Пугачёвщина", "Приступ", "Незваный гость", "Разлука", "Осада города", "Мятежная слобода", "Сирота", "Арест", "Суд"), 5, 634_000, kd.id)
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
        Gallery.watch(app)
        if (scene.startsWith("perf")) StackProbe.start(::log)
        com.flerty.wikiflerty.tts.ReadAloud.trace = { line -> log("TTS $line") }
        if (scene == "perfcheckaot" || scene == "check25" || scene == "check25b" || scene == "check26a") (app as App).readerSettings.update { it.copy(ttsEngine = com.flerty.wikiflerty.tts.NeuralVoices.PIPER) }
        if (scene == "ttsjump" || scene == "memsoak") (app as App).readerSettings.update { it.copy(ttsEngine = com.flerty.wikiflerty.tts.NeuralVoices.SILENT) }
        val promo = scene.startsWith("promo")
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
                val prepared = prepare(app, scene)
                log("prepared books=${prepared.first} files=${prepared.second}")
                if (promo && !scene.startsWith("promowinter")) withContext(Dispatchers.IO) { promoDemo(app as App) }
                if (scene == "promo5" || scene == "promo6" || scene == "promo8" || scene == "promo9" || scene == "backs" || scene == "check21" || scene == "check21b" || scene == "check22" || scene == "check23" || scene == "check24" || scene == "check25" || scene == "check25b" || scene == "check26a") withContext(Dispatchers.IO) { runCatching { promo5Demo(app as App) }.onFailure { log("promo5 ${it.message}") } }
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

internal suspend fun promoDemo(app: App) {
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


