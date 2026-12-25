package io.github.stmtk1.codekeyboard

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `新しく選んだ表記が先に来て、再起動しても残る`() {
        val file = folder.root.resolve("history.tsv")
        val h = History(file)
        h.learn("かく", "書く")
        h.learn("かく", "角")
        assertEquals(listOf("角", "書く"), h.find("かく"))
        assertEquals(listOf("角", "書く"), History(file).find("かく"))
    }

    @Test
    fun `消すと何も残らない`() {
        val file = folder.root.resolve("history.tsv")
        History(file).apply {
            learn("ふ", "歩")
            clear()
            assertEquals(emptyList<String>(), find("ふ"))
        }
        assertEquals(emptyList<String>(), History(file).find("ふ"))
    }

    @Test
    fun `壊れたファイルでも動く`() {
        val file = folder.root.resolve("history.tsv")
        file.writeText("\n\t\nこわれた\nと\tと金\n")
        assertEquals(listOf("と金"), History(file).find("と"))
    }
}
