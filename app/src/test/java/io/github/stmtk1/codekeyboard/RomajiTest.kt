package io.github.stmtk1.codekeyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class RomajiTest {
    private fun type(s: String) = Romaji().apply { s.forEach(::input) }

    @Test
    fun `ローマ字をかなにする`() {
        val cases = mapOf(
            "hensuu" to "へんすう",
            "kansuu" to "かんすう",
            "shougi" to "しょうぎ",
            "syougi" to "しょうぎ",
            "tten" to "ってん",
            "konnnichiha" to "こんにちは",
            "ri-chi" to "りーち",
            "anaguma" to "あなぐま",
            "sannankou" to "さんあんこう",
            "sannnankou" to "さんなんこう",
            "paasa" to "ぱあさ",
            "dhirekutori" to "でぃれくとり",
            "xtu" to "っ",
            "kakko" to "かっこ",
        )
        for ((input, expected) in cases) assertEquals(input, expected, type(input).reading)
    }

    @Test
    fun `途中のローマ字は表示に残る`() {
        val r = type("ky")
        assertEquals("ky", r.display)
        r.input('o')
        assertEquals("きょ", r.display)
    }

    @Test
    fun `末尾のnは読みではんになる`() {
        val r = type("kin")
        assertEquals("きn", r.display)
        assertEquals("きん", r.reading)
    }

    @Test
    fun `一文字ずつ消せる`() {
        val r = type("kak")
        r.backspace()
        assertEquals("か", r.display)
        r.backspace()
        assertEquals(true, r.isEmpty)
        r.backspace()
        assertEquals(true, r.isEmpty)
    }

    @Test
    fun `先頭だけ確定すると残りが読みになる`() {
        val r = type("kyouhaharen")
        r.consume(4)
        assertEquals("はれん", r.reading)
    }

    @Test
    fun `かなにできない文字も失わない`() {
        assertEquals("あq", type("aq").display)
        assertEquals("kt".length, type("kt").display.length)
    }
}
