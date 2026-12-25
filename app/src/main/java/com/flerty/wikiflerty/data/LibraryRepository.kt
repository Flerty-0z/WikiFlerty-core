package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.flerty.wikiflerty.reader.ReadiumServices
import com.flerty.wikiflerty.data.convert.BookConverter
import com.flerty.wikiflerty.data.convert.PdfSupport
import com.flerty.wikiflerty.data.convert.ZipRescue
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.cover

class LibraryRepository(
    private val context: Context,
    private val readium: ReadiumServices,
) {
    private val booksDir = File(context.filesDir, "books").apply { mkdirs() }
    private val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
    private val libraryFile = File(context.filesDir, "library.json")
    private val mutex = Mutex()

    private val _books = MutableStateFlow(load())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    @Volatile private var indexed: List<Book>? = null
    @Volatile private var index: Map<String, Book> = emptyMap()

    fun find(id: String?): Book? {
        if (id == null) return null
        val list = _books.value
        if (list !== indexed) {
            index = list.associateBy { it.id }
            indexed = list
        }
        return index[id]
    }

    fun bookFile(book: Book): File = File(booksDir, book.fileName)

    fun originalFile(book: Book): File? {
        val stem = book.fileName.substringBeforeLast('.') + ".orig."
        return booksDir.listFiles()?.firstOrNull { it.name.startsWith(stem) && it.length() > 0 }
    }

    private fun dropOriginal(id: String) {
        booksDir.listFiles()?.filter { it.name.startsWith("$id.orig.") }?.forEach { it.delete() }
    }

    private fun keepOriginal(id: String, source: File, shownName: String?, kind: BookConverter.Kind) {
        if (kind == BookConverter.Kind.Cbz || kind == BookConverter.Kind.Cbr) return
        val name = shownName?.lowercase().orEmpty()
        val ext = when {
            name.endsWith(".fb2.zip") -> "fb2.zip"
            name.contains('.') -> name.substringAfterLast('.').filter { it.isLetterOrDigit() }.take(8)
            else -> kind.name.lowercase()
        }.ifBlank { kind.name.lowercase() }
        runCatching { if (!source.renameTo(File(booksDir, "$id.orig.$ext"))) source.copyTo(File(booksDir, "$id.orig.$ext"), overwrite = true) }
    }

    var onBookAdded: (suspend (Book) -> Unit)? = null

    fun coverFile(book: Book): File? = book.coverFileName?.let { File(coversDir, it) }

    suspend fun import(uri: Uri): Result<Book> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val file = File(booksDir, "$id.epub")
        val source = File(booksDir, "$id.src")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception(tr("Не удалось прочитать файл")))
            input.use { stream -> source.outputStream().use { stream.copyTo(it) } }
            val shownName = displayName(uri)
            val wrapped = BookConverter.unwrap(source, shownName)
            val hint = BookConverter.hint(wrapped.fbd)
            var kind = BookConverter.detect(source, wrapped.name)
            var mended = false
            fun mend(): Boolean {
                if (mended || !ZipRescue.smells(source)) return false
                val fixed = File(booksDir, "$id.fix")
                mended = true
                if (!ZipRescue.run(source, fixed)) return false
                source.delete()
                if (!fixed.renameTo(source)) {
                    fixed.copyTo(source, overwrite = true)
                    fixed.delete()
                }
                kind = BookConverter.detect(source, wrapped.name)
                rescued += id
                return kind != BookConverter.Kind.Unknown
            }
            if (kind == BookConverter.Kind.Unknown) mend()
            var converted: FileMeta? = null
            when (kind) {
                BookConverter.Kind.Epub -> if (!source.renameTo(file)) {
                    source.copyTo(file, overwrite = true)
                    source.delete()
                }
                BookConverter.Kind.Fb2, BookConverter.Kind.Fb2Zip, BookConverter.Kind.Txt, BookConverter.Kind.Html, BookConverter.Kind.Mht, BookConverter.Kind.Md,
                BookConverter.Kind.Docx, BookConverter.Kind.Odt, BookConverter.Kind.Rtf, BookConverter.Kind.Mobi, BookConverter.Kind.Cbz, BookConverter.Kind.Cbr -> {
                    val name = shownName?.substringBeforeLast('.')?.removeSuffix(".fb2")?.replace('_', ' ')?.trim()?.takeIf { it.isNotBlank() } ?: tr("Без названия")
                    if (kind != BookConverter.Kind.Cbz && kind != BookConverter.Kind.Cbr) {
                        val rt = Runtime.getRuntime()
                        val need = BookConverter.weight(source, kind)
                        if (need > rt.maxMemory() - (rt.totalMemory() - rt.freeMemory())) rt.gc()
                        val free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory())
                        if (need > free) {
                            source.delete()
                            return@withContext Result.failure(Exception(tr("Файл слишком большой для телефона")))
                        }
                    }
                    try {
                        val key = fingerprintOf(source).take(24)
                        converted = try {
                            BookConverter.toEpub(source, kind, file, name, key, wrapped.name, hint)
                        } catch (e: Exception) {
                            if (e is com.flerty.wikiflerty.data.convert.DrmException || !mend() || kind == BookConverter.Kind.Epub) throw e
                            BookConverter.toEpub(source, kind, file, name, key, wrapped.name, hint)
                        }
                        keepOriginal(id, source, shownName, kind)
                    } catch (e: Throwable) {
                        file.delete()
                        if (e is com.flerty.wikiflerty.data.convert.NotABookException || e is com.flerty.wikiflerty.data.convert.DrmException) return@withContext Result.failure(Exception(e.message))
                        val own = (e as? IllegalArgumentException)?.message?.takeIf { m -> m.any { it in 'а'..'я' || it in 'А'..'Я' } }
                        if (own != null) return@withContext Result.failure(Exception(own))
                        if (e is OutOfMemoryError) return@withContext Result.failure(Exception(tr("Файл слишком большой для телефона")))
                        return@withContext Result.failure(Exception(tr("Не удалось прочитать {0}: файл повреждён или в необычном формате", kind.label)))
                    } finally {
                        source.delete()
                    }
                }
                BookConverter.Kind.Pdf -> {
                    file.delete()
                    return@withContext importPdf(id, source, uri, hint)
                }
                BookConverter.Kind.Unknown -> {
                    source.delete()
                    return@withContext Result.failure(Exception(tr("Этот формат не поддерживается. Подойдут EPUB, FB2, MOBI, AZW3, DOCX, ODT, RTF, TXT, HTML, PDF и комиксы CBZ/CBR")))
                }
            }
            var opened = readium.open(file)
            if (converted == null && kind == BookConverter.Kind.Epub && !mended && opened.fold({ !readable(it) }, { true })) {
                opened.getOrNull()?.close()
                mended = true
                val fixed = File(booksDir, "$id.fix")
                if (ZipRescue.run(file, fixed)) {
                    fixed.copyTo(file, overwrite = true)
                    rescued += id
                }
                fixed.delete()
                opened = readium.open(file)
            }
            val publication = opened.getOrElse {
                file.delete()
                dropOriginal(id)
                return@withContext Result.failure(it)
            }
            if (kind == BookConverter.Kind.Epub && !readable(publication)) {
                publication.close()
                file.delete()
                dropOriginal(id)
                return@withContext Result.failure(Exception(tr("Не удалось прочитать {0}: файл повреждён или в необычном формате", "EPUB")))
            }
            val fingerprint = fingerprintOf(file)
            try {
                val title = publication.metadata.title?.trim()?.takeIf { it.isNotEmpty() && !placeholderName(it) }
                    ?: displayName(uri)?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
                    ?: tr("Без названия")
                val author = publication.metadata.authors.joinToString(", ") { it.name }.takeUnless { placeholderName(it) }.orEmpty()
                val sameText = author.isNotBlank() && !placeholderName(title)

                _books.value.firstOrNull {
                    it.fingerprint == fingerprint || (sameText && it.title == title && it.author == author)
                }?.let { existing ->
                    file.delete()
                    dropOriginal(id)
                    return@withContext Result.success(existing)
                }

                val coverName = coverOf(publication)?.let { bitmap ->
                    val name = "$id.jpg"
                    File(coversDir, name).outputStream().use { out ->
                        bitmap.scaledToHeight(900).compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    name
                }

                val meta = (converted ?: FileMeta()).over(runCatching { BookMetaReader.read(publication, file) }.getOrNull() ?: FileMeta())
                writeDescription(id, meta.description)
                val book = Book(
                    id = id,
                    title = title,
                    author = author,
                    fileName = file.name,
                    coverFileName = coverName,
                    addedAt = System.currentTimeMillis(),
                    lastReadAt = null,
                    progress = 0.0,
                    locatorJson = null,
                    fingerprint = fingerprint,
                    facts = meta.facts,
                    series = meta.series,
                    scan = BookMetaReader.Version,
                )
                update { it + book }
                recallEdits(book)
                onBookAdded?.invoke(book)
                Result.success(_books.value.firstOrNull { it.id == book.id } ?: book)
            } finally {
                publication.close()
            }
        } catch (e: Throwable) {
            file.delete()
            source.delete()
            File(booksDir, "$id.fix").delete()
            dropOriginal(id)
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(Exception(trouble(e)))
        }
    }

    val rescued: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    private fun trouble(e: Throwable): String {
        val text = e.message.orEmpty()
        return when {
            e is OutOfMemoryError -> tr("Книга слишком большая для памяти телефона")
            text.contains("ENOSPC") || text.contains("No space left") -> tr("Не хватает места на телефоне")
            text.any { it in 'а'..'я' } -> tr(text)
            else -> tr("Не удалось прочитать файл")
        }
    }

    private suspend fun coverOf(publication: org.readium.r2.shared.publication.Publication): Bitmap? {
        suspend fun load(link: org.readium.r2.shared.publication.Link): Bitmap? {
            val res = publication.get(link) ?: return null
            val bytes = try {
                res.read().getOrNull()
            } finally {
                res.close()
            } ?: return null
            return shrunk(bytes)
        }
        return try {
            publication.linkWithRel("cover")?.takeIf { it.mediaType?.isBitmap == true }?.let { load(it) } ?: firstPicture(publication)?.let { load(it) } ?: publication.cover()
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private suspend fun firstPicture(publication: org.readium.r2.shared.publication.Publication): org.readium.r2.shared.publication.Link? {
        val page = publication.readingOrder.firstOrNull() ?: return null
        if (page.mediaType?.isBitmap == true) return page
        val res = publication.get(page) ?: return null
        val html = try {
            res.read().getOrNull()
        } finally {
            res.close()
        }?.toString(Charsets.UTF_8) ?: return null
        val size = com.flerty.wikiflerty.reader.TextCount.of(html)
        if (size.images != 1 || size.text > 40) return null
        val tag = Regex("<(?:img|image)\\b[^>]*>", RegexOption.IGNORE_CASE).find(html)?.value ?: return null
        val src = Regex("(?:src|href)\\s*=\\s*[\"']([^\"']+)[\"']").find(tag)?.groupValues?.get(1) ?: return null
        val url = org.readium.r2.shared.util.Url(com.flerty.wikiflerty.data.convert.Entities.unescape(src)) ?: return null
        return publication.linkWithHref(page.url().resolve(url))?.takeIf { it.mediaType?.isBitmap == true }
    }

    private fun shrunk(bytes: ByteArray): Bitmap? {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (o.outHeight / (sample * 2) >= 900 && o.outWidth / (sample * 2) >= 300) sample *= 2
        while (o.outWidth.toLong() / sample * (o.outHeight / sample) > 24_000_000L) sample *= 2
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private suspend fun readable(publication: org.readium.r2.shared.publication.Publication): Boolean {
        for (link in publication.readingOrder) {
            if (link.mediaType?.type == "image") return true
            val res = publication.get(link) ?: continue
            val bytes = try {
                res.read().getOrNull()
            } finally {
                res.close()
            } ?: continue
            if (com.flerty.wikiflerty.reader.TextCount.of(String(bytes, Charsets.UTF_8)).let { it.text > 0 || it.images > 0 }) return true
        }
        return false
    }

    fun pdfFile(book: Book): File = File(booksDir, "${book.id}.pdf")

    private fun buildPdfText(id: String, pdf: File, fallbackTitle: String, identifier: String): com.flerty.wikiflerty.data.convert.PdfTextResult? {
        val epub = File(booksDir, "$id.epub")
        val part = File(booksDir, "$id.epub.part")
        part.delete()
        return try {
            com.flerty.wikiflerty.data.convert.PdfTextConverter.convert(context, pdf, part, fallbackTitle, identifier)?.takeIf { validEpub(part) }?.also { result ->
                if (!part.renameTo(epub)) {
                    part.copyTo(epub, overwrite = true)
                    part.delete()
                }
                val mapFile = com.flerty.wikiflerty.data.convert.PdfPageMap.file(context, id)
                mapFile.parentFile?.mkdirs()
                val tmp = File(mapFile.path + ".part")
                tmp.writeText(result.map.toJson().toString())
                if (!tmp.renameTo(mapFile)) { tmp.copyTo(mapFile, overwrite = true); tmp.delete() }
                pdfFailMark(id).delete()
            } ?: run {
                part.delete()
                markPdfFail(id)
                null
            }
        } catch (e: Throwable) {
            part.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            markPdfFail(id)
            null
        }
    }

    private fun pdfFailMark(id: String) = File(context.filesDir, "pdf_text/$id.fail")

    private fun markPdfFail(id: String) {
        runCatching { pdfFailMark(id).apply { parentFile?.mkdirs() }.writeText(com.flerty.wikiflerty.data.convert.PdfTextConverter.VERSION.toString()) }
    }

    private fun pdfFailed(id: String): Boolean =
        runCatching { pdfFailMark(id).readText().trim().toInt() >= com.flerty.wikiflerty.data.convert.PdfTextConverter.VERSION }.getOrDefault(false)

    private fun validEpub(file: File): Boolean = file.length() > 0 && runCatching {
        java.util.zip.ZipFile(file).use { z -> z.getEntry("META-INF/container.xml") != null }
    }.getOrDefault(false)

    private suspend fun importPdf(id: String, source: File, uri: Uri, hint: BookConverter.Hint? = null): Result<Book> {
        val file = File(booksDir, "$id.pdf")
        try {
            if (!source.renameTo(file)) {
                source.copyTo(file, overwrite = true)
                source.delete()
            }
            val meta = runCatching { PdfSupport.inspect(file) }.getOrElse { e ->
                file.delete()
                val locked = e is SecurityException || e.message?.contains("password", true) == true
                return Result.failure(Exception(if (locked) tr("PDF защищён паролем") else tr("Не удалось открыть PDF: файл повреждён")))
            }
            if (meta.pages <= 0) {
                file.delete()
                return Result.failure(Exception(tr("В PDF нет страниц")))
            }
            val fingerprint = fingerprintOf(file)
            val fileTitle = displayName(uri)?.substringBeforeLast('.')?.replace('_', ' ')?.trim()?.takeIf { it.isNotBlank() }
            _books.value.firstOrNull { it.fingerprint == fingerprint }?.let { existing ->
                file.delete()
                return Result.success(existing)
            }
            val text = buildPdfText(id, file, hint?.title ?: meta.title ?: fileTitle ?: tr("Без названия"), fingerprint.take(24))
            val title = hint?.title ?: text?.title ?: meta.title ?: fileTitle ?: tr("Без названия")
            val author = hint?.authors?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: text?.author ?: meta.author.orEmpty()
            val coverName = PdfSupport.cover(file, 600)?.takeUnless { PdfSupport.isBlank(it) }?.let { bitmap ->
                val name = "$id.jpg"
                File(coversDir, name).outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out) }
                bitmap.recycle()
                name
            }
            val book = Book(
                id = id,
                title = title,
                author = author,
                fileName = if (text != null) "$id.epub" else file.name,
                coverFileName = coverName,
                addedAt = System.currentTimeMillis(),
                lastReadAt = null,
                progress = 0.0,
                locatorJson = null,
                fingerprint = fingerprint,
                positions = if (text != null) 0 else meta.pages,
                pdf = true,
            )
            update { it + book }
            recallEdits(book)
            onBookAdded?.invoke(book)
            return Result.success(_books.value.firstOrNull { it.id == book.id } ?: book)
        } catch (e: Throwable) {
            file.delete()
            File(booksDir, "$id.epub").delete()
            source.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            return Result.failure(if (e is OutOfMemoryError) Exception(tr("Книга слишком большая для памяти телефона")) else Exception(tr("Не удалось открыть PDF")))
        }
    }

    fun needsPdfText(book: Book): Boolean = when {
        !book.isPdf -> false
        !book.pdf -> true
        book.pdfText -> {
            val epub = bookFile(book)
            when {
                !validEpub(epub) -> pdfFile(book).exists()
                pdfFailed(book.id) -> false
                else -> (com.flerty.wikiflerty.data.convert.PdfPageMap.load(context, book.id)?.version ?: 0) < com.flerty.wikiflerty.data.convert.PdfTextConverter.VERSION
            }
        }
        else -> pdfFile(book).exists() && !pdfFailed(book.id) && com.flerty.wikiflerty.data.convert.PdfPageMap.load(context, book.id) != null
    }

    suspend fun ensurePdfText(book: Book): Book = withContext(Dispatchers.IO) {
        if (!needsPdfText(book)) return@withContext book
        val pdf = pdfFile(book)
        if (!pdf.exists()) return@withContext book
        val oldMap = com.flerty.wikiflerty.data.convert.PdfPageMap.load(context, book.id)
        val oldPage = book.locatorJson?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
            ?.let { com.flerty.wikiflerty.reader.PdfLocators.pageOf(it, oldMap, oldMap?.pages ?: book.positions) }
        val text = buildPdfText(book.id, pdf, book.title, (book.fingerprint ?: book.id).take(24))
        if (text == null && validEpub(File(booksDir, "${book.id}.epub")) && oldMap != null) {
            update { list -> list.map { if (it.id == book.id) it.copy(pdf = true, fileName = "${book.id}.epub") else it } }
            return@withContext _books.value.firstOrNull { it.id == book.id } ?: book
        }
        val total = text?.map?.pages ?: book.positions
        val blankCover = book.coverFileName == "${book.id}.jpg" && runCatching {
            android.graphics.BitmapFactory.decodeFile(File(coversDir, "${book.id}.jpg").path)?.let { PdfSupport.isBlank(it) }
        }.getOrNull() == true
        if (blankCover) File(coversDir, "${book.id}.jpg").delete()
        update { list ->
            list.map {
                if (it.id != book.id) {
                    it
                } else {
                    it.copy(
                        pdf = true,
                        fileName = if (text != null) "${book.id}.epub" else pdf.name,
                        coverFileName = if (blankCover) null else it.coverFileName,
                        locatorJson = oldPage?.let { p -> com.flerty.wikiflerty.reader.PdfLocators.pageLocator(p, total).toJSON().toString() } ?: it.locatorJson,
                    )
                }
            }
        }
        _books.value.firstOrNull { it.id == book.id } ?: book
    }

    suspend fun addPaper(title: String, author: String, pages: Int, cover: Uri?): Book = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val coverName = cover?.let { saveCover(id, it) }
        val book = Book(
            id = id,
            title = title.trim().ifBlank { tr("Без названия") },
            author = author.trim(),
            fileName = "$id.paper",
            coverFileName = coverName,
            addedAt = System.currentTimeMillis(),
            lastReadAt = null,
            progress = 0.0,
            locatorJson = null,
            fingerprint = "paper:$id",
            positions = pages.coerceAtLeast(1),
            paper = true,
            metaChangedAt = System.currentTimeMillis(),
        )
        update { it + book }
        book
    }

    suspend fun restorePaper(fingerprint: String, title: String, author: String, progress: Double, lastReadAt: Long, meta: org.json.JSONObject?) {
        if (_books.value.any { it.fingerprint == fingerprint }) return
        val id = UUID.randomUUID().toString()
        val base = Book(
            id = id,
            title = title,
            author = author,
            fileName = "$id.paper",
            coverFileName = null,
            addedAt = System.currentTimeMillis(),
            lastReadAt = lastReadAt.takeIf { it > 0 },
            progress = progress,
            locatorJson = null,
            fingerprint = fingerprint,
            paper = true,
        )
        val book = meta?.let { base.withMeta(it) } ?: base
        update { it + book.copy(paper = true) }
    }

    suspend fun editPaper(bookId: String, title: String, author: String, pages: Int, cover: Uri?) {
        val coverName = cover?.let { withContext(Dispatchers.IO) { saveCover(bookId, it) } }
        editMeta(bookId) { b ->
            val total = pages.coerceAtLeast(1)
            b.copy(
                title = title.trim().ifBlank { b.title },
                author = author.trim(),
                positions = total,
                coverFileName = coverName ?: b.coverFileName,
                coverRemoved = if (coverName != null) false else b.coverRemoved,
                progress = if (b.positions > 0) (b.progress * b.positions / total).coerceIn(0.0, 1.0) else b.progress,
            )
        }
    }

    suspend fun editInfo(bookId: String, title: String, author: String, description: String) {
        editMeta(bookId) { b ->
            b.copy(
                title = title.trim().ifBlank { b.title },
                author = author.trim(),
                customDescription = description.trim(),
                edited = true,
            )
        }
    }

    fun customCover(book: Book): File? {
        val name = book.coverFileName ?: return null
        if (!book.paper && name == "${book.id}.jpg") return null
        return File(coversDir, name).takeIf { it.exists() }
    }

    suspend fun applyCover(bookId: String, bytes: ByteArray, at: Long) {
        val name = "$bookId-$at.jpg"
        val file = File(coversDir, name)
        withContext(Dispatchers.IO) {
            file.writeBytes(bytes)
            file.setLastModified(at)
        }
        val old = _books.value.firstOrNull { it.id == bookId }?.let { coverFile(it) }
        update { list -> list.map { if (it.id == bookId) it.copy(coverFileName = name, coverRemoved = false) else it } }
        withContext(Dispatchers.IO) { old?.takeIf { it.name != name }?.delete() }
    }

    suspend fun setCover(bookId: String, cover: Uri) {
        val name = withContext(Dispatchers.IO) { saveCover(bookId, cover) } ?: return
        val old = _books.value.firstOrNull { it.id == bookId }?.let { coverFile(it) }
        editMeta(bookId) { it.copy(coverFileName = name, coverRemoved = false) }
        withContext(Dispatchers.IO) { old?.takeIf { it.name != name }?.delete() }
    }

    suspend fun removeCover(bookId: String) {
        val old = _books.value.firstOrNull { it.id == bookId }?.let { coverFile(it) }
        editMeta(bookId) { it.copy(coverFileName = null, coverRemoved = true) }
        withContext(Dispatchers.IO) { old?.delete() }
    }

    suspend fun setPaperPage(bookId: String, page: Int) {
        val now = System.currentTimeMillis()
        editMeta(bookId) { b ->
            val total = b.positions.coerceAtLeast(1)
            val p = page.coerceIn(0, total)
            val done = p >= total
            b.copy(
                progress = p.toDouble() / total,
                lastReadAt = now,
                status = when {
                    done -> ReadStatus.Finished
                    p > 0 && b.status != ReadStatus.Finished -> ReadStatus.Reading
                    p > 0 -> ReadStatus.Reading
                    else -> b.status
                },
                finishedAt = if (done) (b.finishedAt ?: now) else b.finishedAt,
            )
        }
    }

    private fun saveCover(id: String, uri: Uri): String? = runCatching {
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
        var sample = 1
        while (options.outHeight / (sample * 2) >= 900) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        val bitmap = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching null
        val name = "$id-${System.currentTimeMillis()}.jpg"
        File(coversDir, name).outputStream().use { out -> bitmap.scaledToHeight(900).compress(Bitmap.CompressFormat.JPEG, 88, out) }
        name
    }.getOrNull()

    private val infoDir = File(context.filesDir, "bookinfo").apply { mkdirs() }

    private fun writeDescription(id: String, description: String) {
        runCatching { File(infoDir, "$id.json").writeText(org.json.JSONObject().put("v", 2).put("description", description).toString()) }
    }

    private fun cachedDescription(id: String): String? = runCatching {
        val cache = File(infoDir, "$id.json")
        if (!cache.exists()) return@runCatching null
        val j = org.json.JSONObject(cache.readText())
        if (j.optInt("v") >= 2 || j.optString("description").isNotBlank()) j.optString("description") else null
    }.getOrNull()

    suspend fun info(book: Book): BookInfo = withContext(Dispatchers.IO) {
        val current = _books.value.firstOrNull { it.id == book.id } ?: book
        fun pack(description: String) = BookInfo(description, current.fact(BookFacts.Publisher), current.fact(BookFacts.Year), current.fact(BookFacts.Language))
        if (book.paper || (book.isPdf && !book.pdfText)) return@withContext pack("")
        cachedDescription(book.id)?.let { return@withContext pack(it) }
        val meta = runCatching {
            val publication = readium.open(bookFile(book)).getOrThrow()
            try {
                BookMetaReader.read(publication, bookFile(book))
            } finally {
                publication.close()
            }
        }.getOrNull() ?: return@withContext pack("")
        writeDescription(book.id, meta.description)
        pack(meta.description)
    }

    suspend fun ensureScan() = withContext(Dispatchers.IO) {
        val marker = File(context.filesDir, "scan_current.txt")
        marker.takeIf { it.exists() }?.readText()?.trim()?.let { stuck ->
            marker.delete()
            update { list -> list.map { if (it.id == stuck) it.copy(scan = BookMetaReader.Version) else it } }
        }
        val pending = _books.value.filter { it.scan < BookMetaReader.Version }
        pending.chunked(12).forEach { chunk ->
            val found = HashMap<String, FileMeta?>()
            for (book in chunk) {
                found[book.id] = if (book.paper || (book.isPdf && !book.pdfText)) {
                    FileMeta()
                } else {
                    runCatching { marker.writeText(book.id) }
                    runCatching {
                        val file = bookFile(book)
                        val publication = readium.open(file).getOrThrow()
                        try {
                            BookMetaReader.read(publication, file)
                        } finally {
                            publication.close()
                        }
                    }.getOrNull().also { marker.delete() }
                }
                found[book.id]?.description?.takeIf { it.isNotBlank() }?.let { writeDescription(book.id, it) }
                kotlinx.coroutines.yield()
            }
            update { list ->
                list.map { b ->
                    if (b.id !in found) b
                    else {
                        val meta = found[b.id]
                        b.copy(
                            facts = meta?.facts.orEmpty() + b.facts,
                            series = b.series.ifEmpty { meta?.series.orEmpty() },
                            scan = BookMetaReader.Version,
                        )
                    }
                }
            }
        }
    }

    suspend fun editDetails(bookId: String, facts: Map<String, String>, series: List<BookSeries>) = editMeta(bookId) { b ->
        b.copy(facts = b.facts + facts.mapValues { it.value.trim() }, series = series.filter { it.name.isNotBlank() }.distinctBy { it.name.lowercase() })
    }

    suspend fun removeFromSeries(bookId: String, name: String) = editMeta(bookId) { b ->
        b.copy(series = b.series.filterNot { it.name.equals(name, true) })
    }

    suspend fun reorderSeries(name: String, ids: List<String>) {
        ids.forEachIndexed { i, id ->
            editMeta(id) { b ->
                b.copy(series = b.series.map { if (it.name.equals(name, true)) it.copy(number = (i + 1).toDouble()) else it })
            }
        }
    }

    suspend fun addToSeries(bookId: String, name: String, number: Double?) = editMeta(bookId) { b ->
        b.copy(series = b.series.filterNot { it.name.equals(name, true) } + BookSeries(name, number))
    }

    suspend fun fillDetails(bookId: String, description: String?, facts: Map<String, String>, series: List<BookSeries>) = editMeta(bookId) { b ->
        val missing = facts.filter { (k, v) -> v.isNotBlank() && b.fact(k).isBlank() }
        val hasDescription = !b.customDescription.isNullOrBlank() || !cachedDescription(b.id).isNullOrBlank()
        b.copy(
            facts = b.facts + missing,
            customDescription = if (!hasDescription && !description.isNullOrBlank()) description.trim() else b.customDescription,
        )
    }

    suspend fun setTags(bookId: String, tags: List<String>) = editMeta(bookId) { b ->
        b.copy(tags = tags.map { it.replace('|', ' ').trim().trimStart('#').trim() }.filter { it.removePrefix("!").isNotBlank() }.distinctBy { it.removePrefix("!").lowercase() })
    }

    suspend fun setGenres(bookId: String, genres: List<String>) = editMeta(bookId) { b ->
        val clean = genres.map { it.replace('|', ' ').trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        b.copy(facts = if (clean.isEmpty()) b.facts - BookFacts.Genres else b.facts + (BookFacts.Genres to clean.joinToString("|")))
    }

    suspend fun renameTag(from: String, to: String?) {
        val now = System.currentTimeMillis()
        val target = to?.trim()?.trimStart('#')?.trim()?.takeIf { it.isNotEmpty() }
        update { list ->
            list.map { b ->
                if (b.tags.none { it.removePrefix("!").equals(from, true) }) b
                else b.copy(
                    tags = b.tags
                        .mapNotNull { t -> if (t.removePrefix("!").equals(from, true)) target?.let { if (t.startsWith("!")) "!$it" else it } else t }
                        .distinctBy { it.removePrefix("!").lowercase() },
                    metaChangedAt = now,
                )
            }
        }
    }

    suspend fun addTag(bookId: String, tag: String) = editMeta(bookId) { b ->
        if (b.tags.any { it.removePrefix("!").equals(tag, true) }) b else b.copy(tags = b.tags + tag)
    }

    suspend fun ensureFingerprints() = withContext(Dispatchers.IO) {
        val missing = _books.value.filter { it.fingerprint == null }
        if (missing.isEmpty()) return@withContext
        val computed = missing.associate { it.id to runCatching { fingerprintOf(bookFile(it)) }.getOrNull() }
        update { list -> list.map { b -> computed[b.id]?.let { b.copy(fingerprint = it) } ?: b } }
    }

    suspend fun applyProgress(bookId: String, locatorJson: String?, progress: Double, lastReadAt: Long) {
        update { list ->
            list.map {
                if (it.id == bookId && lastReadAt > (it.lastReadAt ?: 0L)) {
                    it.copy(
                        locatorJson = locatorJson ?: it.locatorJson,
                        progress = progress,
                        lastReadAt = lastReadAt,
                        status = if (it.status == ReadStatus.New && progress > 0.0) ReadStatus.Reading else it.status,
                    )
                } else {
                    it
                }
            }
        }
    }

    private fun placeholderName(text: String): Boolean {
        val t = text.trim().lowercase().trim('[', ']', '(', ')', '.', ' ')
        return t.isEmpty() || t in setOf("unknown", "untitled", "no title", tr("без названия"), tr("неизвестно"), tr("неизвестный"), tr("неизвестный автор"), "unknown author", "author", tr("автор"), "title", tr("название"), tr("аноним"), "anonymous", "n/a", "none")
    }

    private fun fingerprintOf(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private val rememberedDir = File(context.filesDir, "remembered").apply { mkdirs() }

    private fun rememberEdits(book: Book) {
        val print = book.fingerprint ?: return
        runCatching {
            val all = book.metaJson()
            val keep = org.json.JSONObject().put("metaChangedAt", System.currentTimeMillis())
            listOf("editTitle", "editAuthor", "description", "facts", "series").forEach { k -> if (all.has(k)) keep.put(k, all.get(k)) }
            if (keep.length() > 1) File(rememberedDir, "$print.json").writeText(keep.toString())
        }
    }

    private suspend fun recallEdits(book: Book) {
        val print = book.fingerprint ?: return
        val file = File(rememberedDir, "$print.json")
        if (!file.exists()) return
        val json = runCatching { org.json.JSONObject(file.readText()) }.getOrNull()
        file.delete()
        if (json != null) applyMeta(book.id, json)
    }

    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        rememberEdits(book)
        update { list -> list.filterNot { it.id == book.id } }
        bookFile(book).delete()
        dropOriginal(book.fileName.substringBeforeLast('.'))
        coverFile(book)?.delete()
        File(context.filesDir, "spines/${book.id}.jpg").delete()
        File(context.filesDir, "backs/${book.id}.jpg").delete()
        if (book.isPdf) {
            pdfFile(book).delete()
            File(context.filesDir, "pdfmeta").listFiles()?.filter { it.name.startsWith(book.id) }?.forEach { it.delete() }
            pdfFailMark(book.id).delete()
        }
        File(infoDir, "${book.id}.json").delete()
        File(context.filesDir, "textlen/${book.id}.txt").delete()
        File(context.filesDir, "return/${book.id}.txt").delete()
    }

    fun sweep() {
        val old = System.currentTimeMillis() - 3_600_000L
        booksDir.listFiles()?.filter { f -> (f.name.endsWith(".src") || f.name.endsWith(".fix") || f.name.endsWith(".in") || f.name.endsWith(".part")) && f.lastModified() < old }?.forEach { it.delete() }
        context.cacheDir.listFiles()?.filter { it.isFile && it.name.startsWith("book") && it.name.endsWith(".tmp") && it.lastModified() < old }?.forEach { it.delete() }
    }

    suspend fun markOpened(bookId: String) {
        val now = System.currentTimeMillis()
        update { list -> list.map { if (it.id == bookId) it.copy(lastReadAt = now) else it } }
    }

    suspend fun saveProgress(bookId: String, locator: Locator, override: Double? = null) {
        val json = locator.toJSON().toString()
        val now = System.currentTimeMillis()
        update(3_000) { list ->
            list.map {
                if (it.id != bookId) {
                    it
                } else {
                    val progress = override ?: locator.locations.totalProgression ?: it.progress
                    val started = (it.status == ReadStatus.New || it.status == ReadStatus.Planned) && progress > 0.0
                    it.copy(
                        locatorJson = json,
                        progress = progress,
                        lastReadAt = now,
                        status = if (started) ReadStatus.Reading else it.status,
                        metaChangedAt = if (started) now else it.metaChangedAt,
                    )
                }
            }
        }
    }

    suspend fun setStatus(bookId: String, status: ReadStatus) = editMeta(bookId) {
        it.copy(status = status, finishedAt = if (status == ReadStatus.Finished) System.currentTimeMillis() else it.finishedAt)
    }

    suspend fun setRating(bookId: String, rating: Float?, review: String) = editMeta(bookId) {
        it.copy(
            rating = rating,
            review = review.trim(),
            ratedAt = System.currentTimeMillis(),
            status = ReadStatus.Finished,
            finishedAt = it.finishedAt ?: System.currentTimeMillis(),
        )
    }

    suspend fun setFavorite(bookId: String, favorite: Boolean) = editMeta(bookId) { it.copy(favorite = favorite) }

    suspend fun setPageCount(bookId: String, pages: Int) = editMeta(bookId) { it.copy(pageCount = pages.coerceAtLeast(0)) }

    suspend fun setDates(bookId: String, started: Long?, finished: Long?) = editMeta(bookId) {
        it.copy(startedAt = started, finishedAt = if (it.status == ReadStatus.Finished) finished ?: it.finishedAt else it.finishedAt)
    }

    suspend fun reread(bookId: String, round: ReadRound) = editMeta(bookId) {
        it.copy(
            rounds = it.rounds + round,
            roundSince = java.time.LocalDate.now().toString(),
            status = ReadStatus.Reading,
            finishedAt = null,
            startedAt = null,
            progress = 0.0,
            locatorJson = null,
            lastReadAt = System.currentTimeMillis(),
        )
    }

    suspend fun setShelves(bookId: String, shelves: List<String>) = editMeta(bookId) { it.copy(shelves = shelves.distinct()) }

    suspend fun renameShelf(from: String, to: String?) {
        val now = System.currentTimeMillis()
        update { list ->
            list.map { b ->
                if (from !in b.shelves) b else b.copy(
                    shelves = b.shelves.mapNotNull { if (it == from) to else it }.distinct(),
                    metaChangedAt = now,
                )
            }
        }
    }

    suspend fun setPositions(bookId: String, positions: Int) {
        if (positions <= 0 || _books.value.firstOrNull { it.id == bookId }?.positions == positions) return
        update { list -> list.map { if (it.id == bookId) it.copy(positions = positions) else it } }
    }

    suspend fun applyMeta(bookId: String, meta: org.json.JSONObject) {
        update { list ->
            list.map {
                if (it.id == bookId && meta.optLong("metaChangedAt") > it.metaChangedAt) it.withMeta(meta) else it
            }
        }
    }

    private suspend fun editMeta(bookId: String, change: (Book) -> Book) {
        val now = System.currentTimeMillis()
        update { list -> list.map { if (it.id == bookId) change(it).copy(metaChangedAt = now) else it } }
    }

    private suspend fun update(wait: Long = 400, transform: (List<Book>) -> List<Book>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = transform(_books.value)
            if (updated === _books.value || updated == _books.value) return@withLock
            _books.value = updated
            scheduleSave(wait)
        }
    }

    private val writer = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val saveLock = Any()
    private var pendingSave: kotlinx.coroutines.Job? = null
    private val jsonCache = HashMap<String, Pair<Book, String>>()

    private var pendingAt = 0L

    private fun scheduleSave(wait: Long) {
        synchronized(saveLock) {
            val now = android.os.SystemClock.elapsedRealtime()
            val due = if (pendingSave?.isActive == true) minOf(pendingAt, now + wait) else now + wait
            pendingSave?.cancel()
            pendingAt = due
            pendingSave = writer.launch {
                kotlinx.coroutines.delay((due - now).coerceAtLeast(0))
                persist()
            }
        }
    }

    fun flush() {
        synchronized(saveLock) {
            pendingSave?.cancel()
            pendingSave = null
        }
        persist()
    }

    private fun persist() = synchronized(jsonCache) { runCatching { save(_books.value) } }

    private fun load(): List<Book> = try {
        if (!Safe.has(libraryFile)) {
            emptyList()
        } else {
            val array = JSONObject(Safe.text(libraryFile)).optJSONArray("books") ?: JSONArray()
            (0 until array.length()).mapNotNull { i ->
                runCatching { Book.fromJson(array.getJSONObject(i)) }.getOrNull()
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(books: List<Book>) {
        val alive = HashSet<String>(books.size * 2)
        val text = StringBuilder(books.size * 600 + 64)
        text.append("{\"version\":1,\"books\":[")
        books.forEachIndexed { i, book ->
            alive += book.id
            val cached = jsonCache[book.id]
            val json = if (cached != null && cached.first === book) cached.second else book.toJson().toString().also { jsonCache[book.id] = book to it }
            if (i > 0) text.append(',')
            text.append(json)
        }
        text.append("]}")
        jsonCache.keys.retainAll(alive)
        Safe.put(libraryFile, text.toString())
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment

    private fun Bitmap.scaledToHeight(maxHeight: Int): Bitmap {
        if (height <= maxHeight) return this
        val width = (width * maxHeight.toFloat() / height).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(this, width, maxHeight, true)
    }
}

data class BookInfo(val description: String = "", val publisher: String = "", val year: String = "", val language: String = "") {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().put("description", description).put("publisher", publisher).put("year", year).put("language", language)

    companion object {
        fun fromJson(j: org.json.JSONObject) = BookInfo(j.optString("description"), j.optString("publisher"), j.optString("year"), j.optString("language"))
    }
}
