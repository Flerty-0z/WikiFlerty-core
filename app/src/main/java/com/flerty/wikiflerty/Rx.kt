package com.flerty.wikiflerty

private class RxMatch(private val r: java.util.regex.MatchResult) : MatchResult {
    override val range: IntRange get() = r.start() until r.end()
    override val value: String get() = r.group()
    override val groupValues: List<String> get() = List(r.groupCount() + 1) { r.group(it) ?: "" }
    override val groups: MatchGroupCollection = object : AbstractCollection<MatchGroup?>(), MatchGroupCollection {
        override val size: Int get() = r.groupCount() + 1
        override fun iterator(): Iterator<MatchGroup?> = (0 until size).map { get(it) }.iterator()
        override fun get(index: Int): MatchGroup? = r.group(index)?.let { MatchGroup(it, r.start(index) until r.end(index)) }
    }
    override fun next(): MatchResult? = null
}

fun Regex.scan(input: CharSequence, startIndex: Int = 0): Sequence<MatchResult> = sequence {
    val m = toPattern().matcher(input)
    if (!m.find(startIndex)) return@sequence
    do yield(RxMatch(m.toMatchResult())) while (m.find())
}

fun Regex.swap(input: CharSequence, transform: (MatchResult) -> CharSequence): String {
    val m = toPattern().matcher(input)
    if (!m.find()) return input.toString()
    val sb = StringBuilder(input.length + 64)
    var last = 0
    do {
        sb.append(input, last, m.start())
        sb.append(transform(RxMatch(m.toMatchResult())))
        last = m.end()
    } while (m.find())
    sb.append(input, last, input.length)
    return sb.toString()
}
