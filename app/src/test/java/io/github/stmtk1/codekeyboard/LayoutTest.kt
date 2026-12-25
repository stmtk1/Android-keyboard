package io.github.stmtk1.codekeyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private fun keys(japanese: Boolean, landscape: Boolean = false) =
        Layout.rows(japanese, upper = false, landscape = landscape).flatten()

    private fun List<Key>.typed() = mapNotNull { (it.action as? Action.Text)?.text }

    @Test
    fun `よく使う記号は画面を切り替えずに1回で押せる`() {
        for (landscape in listOf(false, true)) {
            val direct = keys(false, landscape).typed()
            for (s in "(){}[]<>\\|=+-*/&!\"':;,._") assertTrue("$s", s.toString() in direct)
            assertTrue(keys(false, landscape).any { it.action == Action.Backspace })
        }
    }

    @Test
    fun `ASCIIの記号と数字と英字がすべて入力できる`() {
        for (japanese in listOf(false, true)) for (landscape in listOf(false, true)) {
            val all = keys(japanese, landscape).flatMap { listOf(it.action, it.alt) }.mapNotNull {
                when (it) {
                    is Action.Text -> it.text
                    is Action.Letter -> it.char.toString()
                    else -> null
                }
            }
            for (c in '!'..'~') assertTrue("$c 日本語=$japanese 横=$landscape", c.toString() in all)
        }
    }

    @Test
    fun `どの行も同じキーを2つ持たない`() {
        for (japanese in listOf(false, true)) {
            val labels = keys(japanese).map { it.label }
            assertEquals(labels.size, labels.toSet().size)
        }
    }
}
