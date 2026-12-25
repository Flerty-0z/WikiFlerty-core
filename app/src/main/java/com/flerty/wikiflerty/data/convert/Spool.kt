package com.flerty.wikiflerty.data.convert

import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile

internal class Spool private constructor() {
    class Slice(private val data: ByteArray?, private val spool: Spool?, private val at: Long, val size: Int) {
        fun writeTo(out: OutputStream) {
            if (data != null) out.write(data) else spool!!.copy(at, size, out)
        }
    }

    private var file: File? = null
    private var raf: RandomAccessFile? = null

    private fun put(data: ByteArray): Slice {
        val f = raf ?: File.createTempFile("book", ".tmp").let { t ->
            file = t
            RandomAccessFile(t, "rw").also { raf = it }
        }
        val at = f.length()
        f.seek(at)
        f.write(data)
        return Slice(null, this, at, data.size)
    }

    private fun copy(at: Long, size: Int, out: OutputStream) {
        val f = raf ?: throw java.io.IOException("spool closed")
        val buf = ByteArray(1 shl 16)
        var left = size
        f.seek(at)
        while (left > 0) {
            val n = f.read(buf, 0, minOf(left, buf.size))
            if (n < 0) throw java.io.EOFException()
            out.write(buf, 0, n)
            left -= n
        }
    }

    private fun close() {
        runCatching { raf?.close() }
        file?.delete()
    }

    companion object {
        private const val SMALL = 32 * 1024
        private val current = ThreadLocal<Spool?>()

        fun hold(data: ByteArray): Slice {
            val s = current.get()
            return if (s == null || data.size < SMALL) Slice(data, null, 0, data.size) else s.put(data)
        }

        fun <T> use(block: () -> T): T {
            if (current.get() != null) return block()
            val s = Spool()
            current.set(s)
            return try {
                block()
            } finally {
                current.set(null)
                s.close()
            }
        }
    }
}
