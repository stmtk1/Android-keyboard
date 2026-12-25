package io.github.stmtk1.codekeyboard

/** ローマ字をかなに変換しながら、変換前の文字列（読み）をためておく。 */
class Romaji {
    private val kana = StringBuilder()
    private var pending = ""

    val isEmpty get() = kana.isEmpty() && pending.isEmpty()

    /** 画面に出す文字列。変換途中のローマ字もそのまま含む。 */
    val display get() = kana.toString() + pending

    /** 変換に使う読み。末尾に残った n は「ん」とみなす。 */
    val reading get() = kana.toString() + if (pending == "n") "ん" else pending

    fun clear() {
        kana.clear()
        pending = ""
    }

    fun input(c: Char) {
        pending += c
        while (pending.isNotEmpty()) {
            val exact = TABLE[pending]
            val canGrow = pending in PREFIXES
            when {
                exact != null && !canGrow -> {
                    kana.append(exact)
                    pending = ""
                }
                canGrow -> return
                pending[0] == 'n' -> {
                    kana.append('ん')
                    pending = pending.substring(1)
                }
                pending.length > 1 && pending[0] == pending[1] && pending[0] in 'a'..'z' -> {
                    kana.append('っ')
                    pending = pending.substring(1)
                }
                else -> {
                    kana.append(pending[0])
                    pending = pending.substring(1)
                }
            }
        }
    }

    fun backspace() {
        if (pending.isNotEmpty()) pending = pending.dropLast(1)
        else if (kana.isNotEmpty()) kana.setLength(kana.length - 1)
    }

    /** 先頭の [length] 文字を確定した後、残りの読みだけにする。 */
    fun consume(length: Int) {
        val rest = reading.drop(length)
        clear()
        kana.append(rest)
    }

    companion object {
        private val TABLE: Map<String, String> = buildMap {
            fun row(consonants: String, kana: String) {
                val cells = kana.split(" ")
                for (c in consonants.split(" ")) {
                    "aiueo".forEachIndexed { i, v -> if (cells[i] != "-") put(c + v, cells[i]) }
                }
            }
            "あいうえお".forEachIndexed { i, k -> put("aiueo"[i].toString(), k.toString()) }
            row("k", "か き く け こ")
            row("s", "さ し す せ そ")
            row("t", "た ち つ て と")
            row("n", "な に ぬ ね の")
            row("h", "は ひ ふ へ ほ")
            row("m", "ま み む め も")
            row("y", "や - ゆ いぇ よ")
            row("r", "ら り る れ ろ")
            row("w", "わ うぃ - うぇ を")
            row("g", "が ぎ ぐ げ ご")
            row("z", "ざ じ ず ぜ ぞ")
            row("d", "だ ぢ づ で ど")
            row("b", "ば び ぶ べ ぼ")
            row("p", "ぱ ぴ ぷ ぺ ぽ")
            row("v", "ゔぁ ゔぃ ゔ ゔぇ ゔぉ")
            row("f", "ふぁ ふぃ ふ ふぇ ふぉ")
            row("j", "じゃ じ じゅ じぇ じょ")
            row("q", "くぁ くぃ く くぇ くぉ")
            row("c", "か し く せ こ")
            row("ky", "きゃ きぃ きゅ きぇ きょ")
            row("gy", "ぎゃ ぎぃ ぎゅ ぎぇ ぎょ")
            row("sy", "しゃ しぃ しゅ しぇ しょ")
            row("sh", "しゃ し しゅ しぇ しょ")
            row("zy jy", "じゃ じぃ じゅ じぇ じょ")
            row("ty cy", "ちゃ ちぃ ちゅ ちぇ ちょ")
            row("ch", "ちゃ ち ちゅ ちぇ ちょ")
            row("dy", "ぢゃ ぢぃ ぢゅ ぢぇ ぢょ")
            row("ny", "にゃ にぃ にゅ にぇ にょ")
            row("hy", "ひゃ ひぃ ひゅ ひぇ ひょ")
            row("by", "びゃ びぃ びゅ びぇ びょ")
            row("py", "ぴゃ ぴぃ ぴゅ ぴぇ ぴょ")
            row("my", "みゃ みぃ みゅ みぇ みょ")
            row("ry", "りゃ りぃ りゅ りぇ りょ")
            row("fy", "ふゃ - ふゅ - ふょ")
            row("vy", "ゔゃ - ゔゅ - ゔょ")
            row("ts", "つぁ つぃ つ つぇ つぉ")
            row("th", "てゃ てぃ てゅ てぇ てょ")
            row("dh", "でゃ でぃ でゅ でぇ でょ")
            row("tw", "とぁ とぃ とぅ とぇ とぉ")
            row("dw", "どぁ どぃ どぅ どぇ どぉ")
            row("wh", "うぁ うぃ う うぇ うぉ")
            row("x l", "ぁ ぃ ぅ ぇ ぉ")
            row("xy ly", "ゃ ぃ ゅ ぇ ょ")
            for (x in listOf("x", "l")) {
                put(x + "tu", "っ")
                put(x + "tsu", "っ")
                put(x + "wa", "ゎ")
                put(x + "ka", "ゕ")
                put(x + "ke", "ゖ")
            }
            put("wu", "う")
            put("nn", "ん")
            put("xn", "ん")
            put("-", "ー")
        }

        private val PREFIXES: Set<String> =
            TABLE.keys.flatMap { k -> (1 until k.length).map { k.take(it) } }.toSet()
    }
}

/** ひらがなをカタカナにする。 */
fun toKatakana(s: String) = String(CharArray(s.length) { if (s[it] in 'ぁ'..'ゖ') s[it] + 0x60 else s[it] })
