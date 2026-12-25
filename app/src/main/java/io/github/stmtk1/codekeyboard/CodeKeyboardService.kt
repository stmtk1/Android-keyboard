package io.github.stmtk1.codekeyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

class CodeKeyboardService : InputMethodService(), KeyboardView.Listener {
    private lateinit var settings: Settings
    private lateinit var history: History
    private var historyGeneration = 0
    private var converter: Converter? = null
    private var view: KeyboardView? = null

    private val romaji = Romaji()
    private var candidates = emptyList<Candidate>()
    private var selected = -1

    private var japanese = false
    private var shift = KeyboardView.Modifier.OFF
    private var shiftTime = 0L

    /** シフトを範囲選択に使った。次に文字を打つときは大文字にしない */
    private var shiftSelected = false
    private var ctrl = false

    /** ターミナルなど、変換途中の表示に対応しない入力先 */
    private var raw = false

    /** パスワードなど、覚えてはいけない入力先 */
    private var private = false

    private val composing get() = !romaji.isEmpty

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        history = History(Settings.historyFile(this))
        historyGeneration = settings.historyGeneration
        converter = runCatching { Converter(Dictionary(map("dict.bin"), map("conn.bin"))) }
            .onFailure { Log.e("CodeKeyboard", "辞書を読み込めません", it) }
            .getOrNull()
    }

    private fun map(name: String): ByteBuffer =
        assets.openFd(name).use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use {
                it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
            }
        }

    override fun onCreateInputView(): View = KeyboardView(this, this).also {
        view = it
        refresh()
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInput(info: EditorInfo, restarting: Boolean) {
        super.onStartInput(info, restarting)
        reset()
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        raw = type == InputType.TYPE_NULL
        val isText = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
        val password = isText && variation in PASSWORDS ||
            type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        private = password || info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        japanese = settings.japanese && isText && !password && variation !in ASCII_ONLY
        shift = KeyboardView.Modifier.OFF
        shiftSelected = false
        ctrl = false
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        view?.heightScale = settings.height / 100f
        view?.vibrate = settings.vibrate
        if (settings.historyGeneration != historyGeneration) {
            historyGeneration = settings.historyGeneration
            history.clear()
        }
        refresh()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        view?.cancelTouches()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        reset()
        super.onFinishInput()
    }

    override fun onUpdateSelection(
        oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int, composingStart: Int, composingEnd: Int,
    ) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, composingStart, composingEnd)
        // 変換途中に別の場所を触ったら、そこまでの入力をそのまま残して終える
        if (composing && !raw && composingEnd >= 0 && (newStart != composingEnd || newEnd != composingEnd)) {
            currentInputConnection?.finishComposingText()
            reset()
            refresh()
        }
    }

    // ---- キー操作 ----

    override fun onAction(action: Action) {
        when (action) {
            is Action.Letter -> letter(action.char)
            is Action.Text -> text(action.text)
            Action.LongVowel -> if (composing && selected < 0) {
                romaji.input('-')
                updateComposing()
            } else {
                text("ー")
            }
            is Action.Pair -> pair(action.open, action.close)
            is Action.Code -> code(action.keyCode)
            Action.Backspace -> backspace()
            Action.Enter -> if (composing) commitSelected() else if (ctrl) {
                sendKey(KeyEvent.KEYCODE_ENTER)
            } else {
                sendKeyChar('\n')
            }
            Action.Space -> when {
                composing -> select((selected + 1) % candidates.size)
                ctrl -> sendKey(KeyEvent.KEYCODE_SPACE)
                else -> commit(" ")
            }
            Action.Shift -> toggleShift()
            Action.Ctrl -> ctrl = !ctrl
            Action.Language -> {
                commitSelected()
                japanese = !japanese
                settings.japanese = japanese
            }
            Action.Globe -> {
                commitSelected()
                switchKeyboard()
            }
        }
        val keepsModifiers = action == Action.Shift || action == Action.Ctrl
        if (!keepsModifiers) {
            ctrl = false
            if (shift == KeyboardView.Modifier.ONCE && action !is Action.Code) shift = KeyboardView.Modifier.OFF
        }
        refresh()
    }

    override fun onCandidate(index: Int) {
        if (index !in candidates.indices) return
        selected = index
        commitSelected(partial = true)
        refresh()
    }

    override fun onCursorMove(steps: Int) {
        commitSelected()
        val key = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) { arrow(key) }
        refresh()
    }

    private fun letter(c: Char) {
        var char = c
        if (shiftSelected) {
            shiftSelected = false
            if (shift == KeyboardView.Modifier.ONCE) char = c.lowercaseChar()
        }
        when {
            ctrl -> sendCombination(char.lowercaseChar())
            japanese && char.isLowerCase() -> {
                if (selected >= 0) commitSelected()
                romaji.input(char)
                updateComposing()
            }
            else -> text(char.toString())
        }
    }

    private fun text(s: String) {
        if (ctrl && s.length == 1 && sendCombination(s[0])) return
        commitSelected()
        commit(s)
    }

    private fun commit(s: String) {
        currentInputConnection?.commitText(s, 1)
    }

    private fun pair(open: String, close: String) {
        commitSelected()
        val ic = currentInputConnection ?: return
        val inside = ic.getSelectedText(0)
        if (!inside.isNullOrEmpty()) {
            ic.commitText(open + inside + close, 1)
        } else {
            ic.commitText(open + close, 1)
            sendKey(KeyEvent.KEYCODE_DPAD_LEFT, 0)
        }
    }

    private fun backspace() {
        when {
            composing && selected >= 0 -> select(-1)
            composing -> {
                romaji.backspace()
                updateComposing()
            }
            else -> sendKey(KeyEvent.KEYCODE_DEL)
        }
    }

    private fun code(keyCode: Int) {
        commitSelected()
        if (keyCode in ARROWS) arrow(keyCode) else sendKey(keyCode)
        if (shift != KeyboardView.Modifier.OFF) shiftSelected = true
    }

    /** 端まで来たら止める。そのまま送ると、入力欄の外のボタンなどに移ってしまう。 */
    private fun arrow(keyCode: Int) {
        val ic = currentInputConnection ?: return
        if (!raw) {
            val back = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_UP
            val next = if (back) ic.getTextBeforeCursor(1, 0) else ic.getTextAfterCursor(1, 0)
            if (next != null && next.isEmpty() && ic.getSelectedText(0).isNullOrEmpty()) return
        }
        sendKey(keyCode)
    }

    private fun toggleShift() {
        val now = SystemClock.uptimeMillis()
        shift = when {
            shift == KeyboardView.Modifier.OFF -> KeyboardView.Modifier.ONCE
            shift == KeyboardView.Modifier.ONCE && now - shiftTime < DOUBLE_TAP -> KeyboardView.Modifier.LOCKED
            else -> KeyboardView.Modifier.OFF
        }
        shiftTime = now
        shiftSelected = false
    }

    private fun switchKeyboard() {
        if (switchToPreviousInputMethod() || switchToNextInputMethod(false)) return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    /** Ctrl と文字の同時押しを送る。キーボードにない文字なら何もしない。 */
    private fun sendCombination(c: Char): Boolean {
        val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(charArrayOf(c)) ?: return false
        val key = events.firstOrNull { !KeyEvent.isModifierKey(it.keyCode) } ?: return false
        commitSelected()
        sendKey(key.keyCode, modifiers() or key.metaState)
        return true
    }

    private fun modifiers(): Int {
        var meta = 0
        if (ctrl) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (shift != KeyboardView.Modifier.OFF) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        return meta
    }

    private fun sendKey(keyCode: Int, meta: Int = modifiers()) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            ic.sendKeyEvent(
                KeyEvent(
                    now, now, action, keyCode, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE,
                ),
            )
        }
    }

    // ---- 変換 ----

    private fun updateComposing() {
        selected = -1
        candidates = if (!composing) emptyList() else {
            val reading = romaji.reading
            val learned = if (private) emptyList() else history.find(reading)
            converter?.convert(reading, learned)
                ?: listOf(Candidate(reading, reading.length), Candidate(toKatakana(reading), reading.length))
        }
        showComposing()
    }

    private fun select(index: Int) {
        selected = index
        showComposing()
    }

    private fun showComposing() {
        if (raw) return
        val c = candidates.getOrNull(selected)
        val text = if (c == null) romaji.display else c.text + romaji.reading.drop(c.length)
        currentInputConnection?.setComposingText(text, 1)
    }

    /**
     * 選んでいる候補（なければ読みのまま）を確定する。
     * 候補が読みの先頭だけのとき、[partial] なら残りの変換を続け、そうでなければ残りも確定する。
     */
    private fun commitSelected(partial: Boolean = false) {
        if (!composing) return
        val reading = romaji.reading
        val c = candidates.getOrNull(selected)
        if (c != null && !private) history.learn(reading.take(c.length), c.text)
        if (c != null && partial && c.length < reading.length) {
            commit(c.text)
            romaji.consume(c.length)
            updateComposing()
            return
        }
        commit(if (c == null) reading else c.text + reading.drop(c.length))
        reset()
    }

    private fun reset() {
        romaji.clear()
        candidates = emptyList()
        selected = -1
    }

    private fun refresh() {
        val v = view ?: return
        v.setModes(japanese, shift, ctrl)
        v.setCandidates(candidates.map { it.text }, selected)
    }

    private companion object {
        const val DOUBLE_TAP = 350L
        val ARROWS = setOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        )
        val PASSWORDS = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        )
        val ASCII_ONLY = setOf(
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        )
    }
}
