package com.flerty.wikiflerty.audio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncBriefTest {
    @Test
    fun counts() {
        for (n in listOf(0, 1, 7, 9694)) {
            val f = File.createTempFile("map", ".json")
            f.writeText(
                "{\"v\":2,\"coverage\":0.9312,\"points\":[" + (0 until n).joinToString(",") {
                    "{\"l\":{\"href\":\"ch$it.xhtml\",\"text\":{\"highlight\":\"Он сказал: \\\"ms\\\": ${"слово ".repeat(it % 60)}\"}},\"ms\":${it * 1200},\"e\":${it * 1200 + 900}}"
                } + "]}",
            )
            val b = SyncBriefs.read(f)
            assertEquals(n, b.count)
            assertEquals(0.9312f, b.coverage, 0.0001f)
            f.delete()
        }
    }
}
