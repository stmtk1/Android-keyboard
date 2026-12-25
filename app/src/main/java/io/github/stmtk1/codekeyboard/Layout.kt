package io.github.stmtk1.codekeyboard

import android.view.KeyEvent

/** キーを押したときの動作 */
sealed interface Action {
    /** 文字をそのまま入力する */
    data class Text(val text: String) : Action

    /** 英字。日本語モードではローマ字になる */
    data class Letter(val char: Char) : Action

    /** 日本語モードの長音「ー」。変換途中なら読みに加える */
    data object LongVowel : Action

    /** 開きと閉じを入力してカーソルを間に置く。選択中なら囲む */
    data class Pair(val open: String, val close: String) : Action

    /** 矢印や Tab などのキー */
    data class Code(val keyCode: Int) : Action

    data object Shift : Action
    data object Ctrl : Action
    data object Backspace : Action
    data object Enter : Action
    data object Space : Action
    data object Language : Action
    data object Globe : Action
}

enum class Style { LETTER, SYMBOL, BRACKET, CONTROL, ACCENT }

/** [alt] は、上にはじくか長押ししたときの動作 */
data class Key(
    val label: String,
    val action: Action,
    val style: Style = Style.LETTER,
    val width: Float = 1f,
    val altLabel: String? = null,
    val alt: Action? = null,
    val repeat: Boolean = false,
)

object Layout {
    private fun text(s: String, style: Style = Style.SYMBOL, alt: String? = null) =
        Key(s, Action.Text(s), style, altLabel = alt, alt = alt?.let { Action.Text(it) })

    private fun pair(s: String, open: String, close: String) =
        Key(s, Action.Text(s), Style.BRACKET, altLabel = open + close, alt = Action.Pair(open, close))

    private fun code(label: String, keyCode: Int, repeat: Boolean = false) =
        Key(label, Action.Code(keyCode), Style.CONTROL, repeat = repeat)

    private val control = listOf(
        code("Esc", KeyEvent.KEYCODE_ESCAPE),
        code("Tab", KeyEvent.KEYCODE_TAB),
        Key("Ctrl", Action.Ctrl, Style.CONTROL),
        code("Home", KeyEvent.KEYCODE_MOVE_HOME),
        code("End", KeyEvent.KEYCODE_MOVE_END),
        code("←", KeyEvent.KEYCODE_DPAD_LEFT, true),
        code("↓", KeyEvent.KEYCODE_DPAD_DOWN, true),
        code("↑", KeyEvent.KEYCODE_DPAD_UP, true),
        code("→", KeyEvent.KEYCODE_DPAD_RIGHT, true),
    )

    private fun brackets(japanese: Boolean) = listOf(
        pair("(", "(", ")"),
        text(")", Style.BRACKET),
        pair("{", "{", "}"),
        text("}", Style.BRACKET),
        if (japanese) Key("[", Action.Text("["), Style.BRACKET, altLabel = "「", alt = Action.Text("「"))
        else pair("[", "[", "]"),
        text("]", Style.BRACKET, if (japanese) "」" else null),
        pair("<", "<", ">"),
        text(">", Style.BRACKET),
        text("\\", Style.BRACKET),
        text("|", Style.BRACKET),
    )

    private val operators = listOf(
        text("="), text("+"), text("-"), text("*"), text("/"), text("&"), text("!"),
        Key("\"", Action.Text("\""), Style.SYMBOL, altLabel = "\"\"", alt = Action.Pair("\"", "\"")),
        Key("'", Action.Text("'"), Style.SYMBOL, altLabel = "''", alt = Action.Pair("'", "'")),
        text(":"),
    )

    private val digits = "1234567890".zip("`@#\$%^&*?~").map { (d, s) -> text(d.toString(), Style.LETTER, s.toString()) }

    private fun letters(s: String, upper: Boolean) = s.map {
        val c = if (upper) it.uppercaseChar() else it
        Key(c.toString(), Action.Letter(c), alt = Action.Letter(it.uppercaseChar()))
    }

    /** 上から順のキーの行。横向きでは記号の行を横に並べて高さを抑える。 */
    fun rows(japanese: Boolean, upper: Boolean, landscape: Boolean): List<List<Key>> {
        val top = listOf(control, brackets(japanese), operators, digits)
        val letterRows = listOf(
            letters("qwertyuiop", upper),
            letters("asdfghjkl", upper) +
                if (japanese) Key("ー", Action.LongVowel, altLabel = ";", alt = Action.Text(";")) else text(";"),
            listOf(Key("⇧", Action.Shift, Style.CONTROL, 1.4f)) + letters("zxcvbnm", upper) +
                Key("⌫", Action.Backspace, Style.ACCENT, 1.6f, repeat = true),
            listOf(
                Key("🌐", Action.Globe, Style.CONTROL, 1.1f),
                Key(if (japanese) "あ" else "A", Action.Language, Style.CONTROL, 1.3f),
                text("_"),
                if (japanese) text("、", alt = ",") else text(",", alt = "?"),
                Key(if (japanese) "空白・変換" else "space", Action.Space, width = 2.8f),
                if (japanese) text("。", alt = ".") else text(".", alt = "?"),
                Key("⏎", Action.Enter, Style.ACCENT, 1.8f),
            ),
        )
        // 横向きでも先頭の行は、変換候補を出すために1行のまま残す
        val head = if (landscape) listOf(control, top[1] + top[2], digits) else top
        return head + letterRows
    }
}
