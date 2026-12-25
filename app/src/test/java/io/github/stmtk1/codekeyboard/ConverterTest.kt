package io.github.stmtk1.codekeyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

class ConverterTest {
    private fun top(reading: String, count: Int) = converter.convert(reading).take(count).map { it.text }

    @Test
    fun `文を変換する`() {
        val cases = mapOf(
            "きょうはいいてんきですね" to "今日はいい天気ですね",
            "へんすうをしょきかする" to "変数を初期化する",
            "はいれつのようそをとりだす" to "配列の要素を取り出す",
            "しけんびしゃであなぐまにくむ" to "四間飛車で穴熊に組む",
            "ここでてんぱいした" to "ここで聴牌した",
            "わたしのなまえはなかのです" to "私の名前は中野です",
        )
        for ((reading, expected) in cases) assertTrue("$reading: ${top(reading, 5)}", expected in top(reading, 5))
    }

    @Test
    fun `専門用語がすべて上位に出る`() {
        val missing = ArrayList<String>()
        File("../dict/terms").listFiles()!!.filter { it.extension == "tsv" }.forEach { file ->
            file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
                val (reading, surfaces) = line.split("\t")
                val first = surfaces.split("|").first()
                if (first !in top(reading, 10)) missing += "$reading→$first ${top(reading, 10)}"
            }
        }
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun `専門用語は途中まで打つと予測に出る`() {
        assertTrue(top("こくしむ", 10).toString(), "国士無双" in top("こくしむ", 10))
        assertTrue(top("しけんび", 10).toString(), "四間飛車" in top("しけんび", 10))
        assertTrue(top("さいきかん", 10).toString(), "再帰関数" in top("さいきかん", 10))
    }

    @Test
    fun `活用の途中の形は予測に出ない`() {
        val texts = converter.convert("かく").map { it.text }
        assertTrue(texts.toString(), "隠さ" !in texts && "角っ" !in texts)
    }

    @Test
    fun `ふつうの言葉を専門用語が押しのけない`() {
        for ((reading, expected) in mapOf("かんせい" to "完成", "はし" to "橋", "おや" to "親", "こ" to "子")) {
            assertTrue("$reading: ${top(reading, 8)}", expected in top(reading, 8))
        }
    }

    @Test
    fun `学習した表記が先頭に来る`() {
        assertEquals("角", converter.convert("かく", listOf("角")).first().text)
    }

    @Test
    fun `候補の長さは読みを超えず、読みとカタカナを必ず含む`() {
        for (reading in listOf("あ", "ん", "ー", "っ", "ゔ", "きょうは", "あqあ", "ぬるぽが")) {
            val all = converter.convert(reading)
            assertTrue(all.all { it.length in 1..reading.length && it.text.isNotEmpty() })
            assertTrue(all.any { it.text == reading } && all.any { it.text == toKatakana(reading) })
            assertEquals(all.size, all.map { it.text }.toSet().size)
        }
        assertTrue(converter.convert("").isEmpty())
    }

    @Test
    fun `長い読みでもすぐに変換できる`() {
        val long = "きょうはいいてんきですね".repeat(5)
        converter.convert(long)
        val start = System.nanoTime()
        converter.convert(long)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("$ms ms", ms < 1000)
        assertTrue(converter.convert("あ".repeat(300)).isNotEmpty())
    }

    companion object {
        private val converter = File(System.getProperty("dictionary.dir")!!).let { dir ->
            Converter(
                Dictionary(
                    ByteBuffer.wrap(File(dir, "dict.bin").readBytes()),
                    ByteBuffer.wrap(File(dir, "conn.bin").readBytes()),
                ),
            )
        }
    }
}
