package com.flerty.wikiflerty.data

import java.io.File

object Safe {
    private fun spare(file: File) = File(file.path + ".bak")

    private fun whole(text: String): Boolean {
        val t = text.trim { it.isWhitespace() || it == '\u0000' }
        return t.length >= 2 && (t.first() == '{' && t.last() == '}' || t.first() == '[' && t.last() == ']')
    }

    private fun read(file: File): String? = runCatching { if (file.exists()) file.readText() else null }.getOrNull()?.takeIf { whole(it) }

    fun has(file: File): Boolean = file.exists() || spare(file).exists()

    fun text(file: File): String {
        read(file)?.let { return it }
        val old = read(spare(file))
        if (file.exists() && file.length() > 0) runCatching { file.copyTo(File(file.path + ".bad"), overwrite = true) }
        if (old != null) {
            runCatching { write(file, old) }
            return old
        }
        return file.readText()
    }

    private fun write(file: File, text: String) {
        val tmp = File(file.path + ".tmp")
        java.io.FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) runCatching { out.fd.sync() }
        }
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun put(file: File, text: String, spare: Boolean = true) {
        synchronized(this) {
            if (spare && file.length() > 1) {
                val old = spare(file)
                if (!file.renameTo(old)) runCatching { file.copyTo(old, overwrite = true) }
                try {
                    write(file, text)
                } catch (e: Throwable) {
                    if (!file.exists()) runCatching { old.copyTo(file) }
                    throw e
                }
            } else write(file, text)
        }
    }
}
