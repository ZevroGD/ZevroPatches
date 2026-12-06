package app.template.patches.chatgpt

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ChatGptThemeTest {
    private val zstdVector =
        "28b52ffd60bb00ad040044086f61692d6461726b2023323120746f6b656e3b20737572666163652023333020626f7264" +
        "65723b2028292a2b2c2d2e2f303132333435363738393a3b3c3d3e3f404142434445464748494a4b4c4d4e4f50515253" +
        "5455565758595a5b5c5d5e5f606162636465666768696a6b6c6d6e6f70717273747576772331362063616e7661732023" +
        "0500902937b996694f4532309be5e8"

    private fun hex(text: String) = ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private val expected = (
        "oai-dark #212121 token; surface #303030 border; ".repeat(6) +
            (40..119).map { it.toChar() }.joinToString("") +
            "#161616 canvas ".repeat(5)
        ).toByteArray(Charsets.ISO_8859_1)

    @Test
    fun readsAFrameThatUsesSequencesAndHuffmanCoding() {
        assertContentEquals(expected, Zstd.decompress(hex(zstdVector)))
    }

    @Test
    fun storedFramesRoundTrip() {
        val data = ByteArray(300_000) { (it * 31 + it / 7).toByte() }
        assertContentEquals(data, Zstd.decompress(Zstd.storeRaw(data)))
        assertContentEquals(ByteArray(0), Zstd.decompress(Zstd.storeRaw(ByteArray(0))))
    }

    @Test
    fun recolorReplacesWholeColorsOnly() {
        val input = "\u000e#212121@oai light-dark(#FFFFFF, #212121)) \"#21212180\" x#212121 \"#303030\"".toByteArray(Charsets.ISO_8859_1)
        val (out, count) = recolor(input, mapOf("#212121" to "#000000", "#303030" to "#1C1C1C"))
        assertEquals(
            "\u000e#000000@oai light-dark(#FFFFFF, #000000)) \"#21212180\" x#212121 \"#1C1C1C\"",
            String(out, Charsets.ISO_8859_1),
        )
        assertEquals(4, count)
        assertEquals(input.size, out.size)
    }
}
