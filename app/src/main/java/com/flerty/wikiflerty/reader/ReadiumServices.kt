package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import android.content.Context
import java.io.File
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.contentServiceFactory
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.TransformingContainer
import org.readium.r2.shared.util.resource.map
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

class ReadiumServices(context: Context) {
    private val appContext: Context = context.applicationContext
    private val probe = context.packageName.endsWith(".studio")
    private val httpClient = DefaultHttpClient()

    private val assetRetriever = AssetRetriever(
        contentResolver = context.contentResolver,
        httpClient = httpClient,
    )

    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = null,
        ),
    )

    suspend fun open(file: File, split: Boolean = false): Result<Publication> {
        val t0 = android.os.SystemClock.uptimeMillis()
        if (split) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ChapterSplit.prepare(file) }
        if (probe) android.util.Log.i("WFStudio", "split ${android.os.SystemClock.uptimeMillis() - t0}ms parts=" + ChapterSplit.active.values.sumOf { it.parts.size })
        val tail = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SideNotes.find(file) }
        val asset = assetRetriever.retrieve(file).getOrElse {
            return Result.failure(Exception(tr("Не удалось прочитать {0}: файл повреждён или в необычном формате", file.extension.uppercase())))
        }
        var tuned = false
        val publication = publicationOpener.open(
            asset,
            allowUserInteraction = false,
            onCreatePublication = tune@{
                if (tuned) return@tune
                tuned = true
                val parts = split && ChapterSplit.active.isNotEmpty()
                val spine = manifest.readingOrder.map(::readable) + tail.mapNotNull { path ->
                    manifest.resources.firstOrNull { ChapterSplit.decoded(it.url()) == path }?.let(::readable)
                }
                val pages = (spine + manifest.resources).filter { it.mediaType?.isHtml == true }.mapTo(HashSet()) { ChapterSplit.decoded(it.url()) }
                val page: (Url) -> Boolean = { url -> isPage(url) || ChapterSplit.decoded(url).let { it in pages || it.contains(".wfp") } }
                val own = manifest.metadata.identifier?.startsWith(OWN) == true
                val clean = CleanContainer(container, file, if (own) ({ false }) else page)
                container = UserFontsContainer(TransformingContainer(if (parts) ChapterSplit.container(clean) else clean) { url, resource -> if (page(url)) boot(resource, url) else resource }, appContext)
                manifest = manifest.copy(
                    readingOrder = if (parts) ChapterSplit.readingOrder(spine) else spine,
                    resources = if (tail.isEmpty()) manifest.resources else manifest.resources.filterNot { ChapterSplit.decoded(it.url()) in tail },
                    tableOfContents = if (parts) ChapterSplit.toc(manifest.tableOfContents) else manifest.tableOfContents,
                )
                servicesBuilder.contentServiceFactory = org.readium.r2.shared.publication.services.content.DefaultContentService.createFactory(
                    listOf(com.flerty.wikiflerty.tts.SafeContent),
                )
            },
        ).getOrElse {
            asset.close()
            return Result.failure(Exception(tr("Не удалось прочитать {0}: файл повреждён или в необычном формате", file.extension.uppercase())))
        }
        if (probe) android.util.Log.i("WFStudio", "opened ${android.os.SystemClock.uptimeMillis() - t0}ms")
        return Result.success(publication)
    }
}

internal const val BOOT = "<script>(function(){" +
    "var st=document.createElement('style');st.id='wf-boot';st.textContent='html{visibility:hidden !important}';" +
    "(document.head||document.documentElement).appendChild(st);" +
    "var wr=document.createElement('style');wr.textContent='body{overflow-wrap:break-word;word-wrap:break-word}" +
    "html.wf-solo:root:not(#wf-z) body img,html.wf-solo:root:not(#wf-z) body svg{width:100%!important;max-width:100%!important;height:auto!important;max-height:calc(100vh - 40px)!important;object-fit:contain!important;display:block!important;margin:0 auto!important}" +
    "html.wf-solo:root:not(#wf-z)[style*=readium-scroll-on] body img,html.wf-solo:root:not(#wf-z)[style*=readium-scroll-on] body svg{max-height:none!important}';(document.head||document.documentElement).appendChild(wr);" +
    "function solo(){try{var b=document.body;if(!b)return;var n=b.querySelectorAll('img,svg image').length;if(n===1){if(!((b.innerText||'').replace(/\\s+/g,'').length>2)){document.documentElement.classList.add('wf-solo');}}}catch(e){}}" +
    "function show(){var h=document.getElementById('wf-boot');if(h){h.parentNode.removeChild(h);}}" +
    "setTimeout(show,1500);" +
    "document.addEventListener('DOMContentLoaded',function(){" +
    "try{var b=window.WikiFlertySelection;if(b){if(b.boot){(0,eval)(b.boot());}}}catch(e){}" +
    "solo();show();});" +
    "})();</script>"

internal const val COMIC = "<style id='wf-comic'>" +
    "html:root:not(#wf-z){--RS__pageGutter:14px!important;--USER__pageMargins:1!important;--RS__maxLineLength:100vw!important}" +
    "html:root:not(#wf-z) body{max-width:none!important;width:auto!important}" +
    "html:root:not(#wf-z) body div.page{margin:0!important;padding:0!important}" +
    "html:root:not(#wf-z) body div.page img{width:100%!important;max-width:100%!important;max-height:calc(100vh - 40px)!important;height:auto!important;object-fit:contain!important}" +
    "html:root:not(#wf-z)[style*='readium-scroll-on'] body div.page{margin:0 0 4px!important}" +
    "html:root:not(#wf-z)[style*='readium-scroll-on'] body div.page img{width:100%!important;max-height:none!important;height:auto!important}" +
    "html:root:not(#wf-z)[style*='readium-scroll-on'] body{padding-top:28px!important;padding-bottom:28px!important}" +
    "html.wf-webtoon:root:not(#wf-z){--RS__pageGutter:0px!important;--RS__scrollPaddingTop:0px!important;--RS__scrollPaddingBottom:0px!important;--RS__scrollPaddingLeft:0px!important;--RS__scrollPaddingRight:0px!important}" +
    "html.wf-webtoon:root:not(#wf-z) body{padding:0!important;margin:0!important}" +
    "html.wf-webtoon:root:not(#wf-z) body div.page{margin:0!important;padding:0!important;line-height:0!important}" +
    "html.wf-webtoon:root:not(#wf-z) body div.page img{width:100%!important;max-width:100%!important;max-height:none!important;margin:0!important}" +
    "</style>"

object PageGate {
    private const val LIMIT = 1_500L

    @Volatile var on = true
    @Volatile var guard = true
    @Volatile var soon = true

    private class Pass(val first: String, val at: Long, val done: kotlinx.coroutines.CompletableDeferred<Unit>)

    @Volatile private var pass: Pass? = null

    fun open(href: String?) {
        release()
        if (!on || href == null) return
        val first = Url(href)?.let(ChapterSplit::decoded) ?: return
        pass = Pass(first, android.os.SystemClock.uptimeMillis(), kotlinx.coroutines.CompletableDeferred())
    }

    fun release() {
        val p = pass ?: return
        pass = null
        p.done.complete(Unit)
    }

    suspend fun pass(url: Url) {
        val p = pass ?: return
        val left = LIMIT - (android.os.SystemClock.uptimeMillis() - p.at)
        if (left <= 0 || ChapterSplit.decoded(url).let { it == p.first || it.endsWith("/" + p.first) || p.first.endsWith("/$it") }) return
        kotlinx.coroutines.withTimeoutOrNull(left) { p.done.await() }
    }
}

private class UserFontsContainer(
    private val inner: org.readium.r2.shared.util.data.Container<Resource>,
    private val context: Context,
) : org.readium.r2.shared.util.data.Container<Resource> {
    override val entries: Set<Url> get() = inner.entries

    override fun get(url: Url): Resource? {
        val text = url.toString()
        if (text.contains(UserFonts.PATH)) {
            UserFonts.file(context, text)?.let { return org.readium.r2.shared.util.file.FileResource(it) }
        }
        return inner[url]?.let { SafeResource(it) }
    }

    override fun close() = inner.close()
}

private class SafeResource(private val inner: Resource) : Resource {
    override val sourceUrl: org.readium.r2.shared.util.AbsoluteUrl? get() = inner.sourceUrl
    override suspend fun properties(): Try<Resource.Properties, org.readium.r2.shared.util.data.ReadError> = guard { inner.properties() }
    override suspend fun length(): Try<Long, org.readium.r2.shared.util.data.ReadError> = guard { inner.length() }
    override suspend fun read(range: LongRange?): Try<ByteArray, org.readium.r2.shared.util.data.ReadError> = guard { inner.read(range) }
    override fun close() {
        runCatching { inner.close() }
    }

    private inline fun <T> guard(block: () -> Try<T, org.readium.r2.shared.util.data.ReadError>): Try<T, org.readium.r2.shared.util.data.ReadError> =
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Try.failure(org.readium.r2.shared.util.data.ReadError.Decoding(e))
        }
}

private class CleanContainer(
    private val inner: org.readium.r2.shared.util.data.Container<Resource>,
    private val file: File,
    private val page: (Url) -> Boolean,
) : org.readium.r2.shared.util.data.Container<Resource> {
    override val entries: Set<Url> get() = inner.entries

    private val folded: Map<String, Url> by lazy { inner.entries.associateBy { ChapterSplit.decoded(it).lowercase() } }

    override fun get(url: Url): Resource? {
        val found = inner[url] ?: folded[ChapterSplit.decoded(url).lowercase()]?.let { inner[it] } ?: return null
        return if (page(url)) CleanResource(found, file, url) else found
    }

    override fun close() = inner.close()
}

private val good: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

private class CleanResource(private val inner: Resource, private val file: File, private val url: Url) : Resource {
    private var ready: ByteArray? = null

    override val sourceUrl: org.readium.r2.shared.util.AbsoluteUrl? get() = inner.sourceUrl
    override suspend fun properties(): Try<Resource.Properties, org.readium.r2.shared.util.data.ReadError> = inner.properties()
    override suspend fun length(): Try<Long, org.readium.r2.shared.util.data.ReadError> = whole().map { it.size.toLong() }

    private suspend fun whole(): Try<ByteArray, org.readium.r2.shared.util.data.ReadError> {
        ready?.let { return Try.success(it) }
        val raw = try {
            inner.read()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Try.failure(org.readium.r2.shared.util.data.ReadError.Decoding(e))
        }
        val bytes = raw.getOrElse { e ->
            com.flerty.wikiflerty.data.convert.ZipRescue.partial(file, ChapterSplit.decoded(url)) ?: return Try.failure(e)
        }
        val key = file.name + "|" + file.length() + "|" + url
        if (raw.isSuccess && key in good) return Try.success(bytes.also { ready = it })
        val fixed = CleanPage.fix(bytes)
        if (fixed === bytes) {
            if (good.size > 20_000) good.clear()
            good += key
        }
        return Try.success(fixed.also { ready = it })
    }

    override suspend fun read(range: LongRange?): Try<ByteArray, org.readium.r2.shared.util.data.ReadError> = whole().map { b ->
        if (range == null) b else {
            val from = range.first.coerceIn(0, b.size.toLong()).toInt()
            b.copyOfRange(from, (range.last + 1).coerceIn(from.toLong(), b.size.toLong()).toInt())
        }
    }

    override fun close() {
        ready = null
        runCatching { inner.close() }
    }
}

internal const val OWN = "urn:wikiflerty:"

private fun isPage(url: Url): Boolean {
    val path = url.toString().substringBefore('#').substringBefore('?').lowercase()
    return path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm")
}

private fun boot(resource: Resource, url: Url): Resource {
    return resource.map { bytes ->
        PageGate.pass(url)
        val raw = String(bytes, Charsets.UTF_8)
        val text = com.flerty.wikiflerty.data.convert.LongParagraphs.split(raw)
        val at = text.indexOf("</head>", ignoreCase = true)
        if (at < 0 || text.contains("id='wf-boot'")) Try.success(if (text === raw) bytes else text.toByteArray(Charsets.UTF_8))
        else {
            val extra = if (text.contains("<div class=\"page\" id=\"page")) COMIC else ""
            Try.success((text.substring(0, at) + BOOT + extra + text.substring(at)).toByteArray(Charsets.UTF_8))
        }
    }
}

private fun readable(link: org.readium.r2.shared.publication.Link): org.readium.r2.shared.publication.Link {
    val type = link.mediaType
    if (type?.type == "image") return link
    if (type != null && ((type.isHtml && type.subtype != "html") || type.isBitmap || type.isAudio || type.isVideo || type.matches(org.readium.r2.shared.util.mediatype.MediaType.PDF))) return link
    val path = link.href.toString().substringBefore('#').substringBefore('?').lowercase()
    val html = path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm") || path.endsWith(".xml") || type == null || type.subtype.contains("xml") || type.subtype.contains("html")
    return if (html) link.copy(mediaType = org.readium.r2.shared.util.mediatype.MediaType.XHTML) else link
}

class ReaderSession(
    val bookId: String,
    val publication: Publication,
    val initialLocator: Locator?,
    val idleSince: Long? = null,
    val peekFrom: Locator? = null,
)
