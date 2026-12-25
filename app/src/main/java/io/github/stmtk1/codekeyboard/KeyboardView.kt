package io.github.stmtk1.codekeyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** キーと変換候補を描き、指の動きをキー操作に変える。入力の中身は知らない。 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class KeyboardView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        fun onAction(action: Action)
        fun onCandidate(index: Int)

        /** スペースキーを横になぞった。[steps] は右が正 */
        fun onCursorMove(steps: Int)
    }

    enum class Modifier { OFF, ONCE, LOCKED }

    private class Placed(val key: Key, val rect: RectF)

    private class Touch(val placed: Placed, val x: Float, val y: Float) {
        var alt = false
        var consumed = false
        var cursorSteps = 0
        var timer: Runnable? = null
    }

    private val density = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        // 端末の言語によっては、「空」などの漢字が中国語の字形になるため
        textLocale = Locale.JAPAN
    }
    private var placed = emptyList<Placed>()
    private val touches = LinkedHashMap<Int, Touch>()
    private var bottomInset = 0

    private var japanese = false
    private var shift = Modifier.OFF
    private var ctrl = false

    private var candidates = emptyList<String>()
    private var candidateRects = emptyList<RectF>()
    private var selected = -1
    private var scroll = 0f
    private var stripPointer = -1
    private var stripDownX = 0f
    private var stripLastX = 0f
    private var stripDragged = false

    /** 1.0 を標準とするキーの高さの倍率 */
    var heightScale = 1f
        set(value) {
            field = value
            requestLayout()
        }
    var vibrate = true

    private val night get() =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val landscape get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val hasStrip get() = candidates.isNotEmpty()

    init {
        setBackgroundColor(if (night) 0xFF14181D.toInt() else 0xFFD9DEE4.toInt())
        setOnApplyWindowInsetsListener { _, insets ->
            @Suppress("DEPRECATION")
            val bottom = if (android.os.Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.systemBars()).bottom
            } else {
                insets.systemWindowInsetBottom
            }
            if (bottom != bottomInset) {
                bottomInset = bottom
                requestLayout()
            }
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
    }

    fun setModes(japanese: Boolean, shift: Modifier, ctrl: Boolean) {
        if (japanese == this.japanese && shift == this.shift && ctrl == this.ctrl) return
        this.japanese = japanese
        this.shift = shift
        this.ctrl = ctrl
        place()
        invalidate()
    }

    /** 空にすると、候補の代わりに Esc や矢印の行を出す。 */
    fun setCandidates(texts: List<String>, selected: Int) {
        if (texts != candidates) {
            candidates = texts
            scroll = 0f
            layoutCandidates()
        }
        this.selected = selected
        candidateRects.getOrNull(selected)?.let {
            if (it.left < scroll) scroll = it.left
            if (it.right > scroll + width) scroll = it.right - width
        }
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val rows = if (landscape) 7 else 8
        val limit = resources.displayMetrics.heightPixels * if (landscape) 0.62f else 0.55f
        val row = min((if (landscape) 32 else 43) * density * heightScale, limit / rows)
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), (row * rows).toInt() + bottomInset)
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        place()
        layoutCandidates()
    }

    private fun place() {
        if (width == 0) return
        val rows = Layout.rows(japanese, shift != Modifier.OFF, landscape)
        val rowHeight = (height - bottomInset).toFloat() / rows.size
        placed = rows.flatMapIndexed { y, row ->
            val unit = width / row.sumOf { it.width.toDouble() }.toFloat()
            var x = 0f
            row.map { key ->
                val left = x
                x += key.width * unit
                Placed(key, RectF(left, y * rowHeight, x, (y + 1) * rowHeight))
            }
        }
    }

    private val stripHeight get() = placed.firstOrNull()?.rect?.bottom ?: 0f

    private fun layoutCandidates() {
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 19 * density
        var x = 0f
        candidateRects = candidates.map {
            val w = max(paint.measureText(it) + 26 * density, 48 * density)
            RectF(x, 0f, x + w, 0f).also { x += w }
        }
    }

    // ---- 描画 ----

    override fun onDraw(canvas: Canvas) {
        for (p in placed) {
            if (hasStrip && p.rect.top == 0f) continue
            drawKey(canvas, p)
        }
        if (hasStrip) drawStrip(canvas)
        for (t in touches.values) drawBubble(canvas, t)
    }

    private fun drawKey(canvas: Canvas, p: Placed) {
        val key = p.key
        val pressed = touches.values.any { it.placed.key == key }
        val on = (key.action == Action.Shift && shift != Modifier.OFF) || (key.action == Action.Ctrl && ctrl)
        val gapX = 2f * density
        val gapY = 2.5f * density
        val r = RectF(p.rect.left + gapX, p.rect.top + gapY, p.rect.right - gapX, p.rect.bottom - gapY)

        paint.color = when {
            pressed || on -> 0xFF2F9C8F.toInt()
            night -> when (key.style) {
                Style.LETTER -> 0xFF343C46
                Style.SYMBOL -> 0xFF2A3A4D
                Style.BRACKET -> 0xFF1F4A4A
                Style.CONTROL -> 0xFF22282F
                Style.ACCENT -> 0xFF5A4326
            }.toInt()
            else -> when (key.style) {
                Style.LETTER -> 0xFFFFFFFF
                Style.SYMBOL -> 0xFFE6EEFA
                Style.BRACKET -> 0xFFD3F0EA
                Style.CONTROL -> 0xFFC2C9D2
                Style.ACCENT -> 0xFFF6DDB6
            }.toInt()
        }
        canvas.drawRoundRect(r, 6 * density, 6 * density, paint)

        paint.isFakeBoldText = key.style == Style.CONTROL || key.style == Style.ACCENT
        val label = if (key.action == Action.Shift && shift == Modifier.LOCKED) "⇪" else key.label
        val code = key.style == Style.SYMBOL || key.style == Style.BRACKET
        paint.typeface = if (code) Typeface.MONOSPACE else Typeface.DEFAULT
        paint.color = when {
            pressed || on -> 0xFFFFFFFF.toInt()
            night -> 0xFFEAEFF4.toInt()
            else -> 0xFF1B232C.toInt()
        }
        paint.textSize = min(r.height() * 0.52f, 21 * density)
        val fit = (r.width() - 6 * density) / paint.measureText(label)
        if (fit < 1) paint.textSize *= fit
        val hint = key.altLabel
        // 右上の小さい文字と重ならないよう、少し下げる
        val shiftDown = if (hint != null) r.height() * 0.09f else 0f
        drawCentered(canvas, label, r.centerX(), r.centerY() + shiftDown)
        paint.isFakeBoldText = false

        if (hint != null) {
            paint.color = if (night) 0xFFA9BBC9.toInt() else 0xFF55636F.toInt()
            paint.textSize = min(r.height() * 0.27f, 11 * density)
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(hint, r.right - 3 * density, r.top + paint.textSize, paint)
            paint.textAlign = Paint.Align.CENTER
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, x: Float, y: Float) {
        canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun drawStrip(canvas: Canvas) {
        paint.typeface = Typeface.DEFAULT
        val h = stripHeight
        candidates.forEachIndexed { i, text ->
            val box = candidateRects[i]
            val left = box.left - scroll
            val right = box.right - scroll
            if (right < 0 || left > width) return@forEachIndexed
            if (i == selected) {
                paint.color = 0xFF2F9C8F.toInt()
                canvas.drawRoundRect(
                    left + 2 * density, 3 * density, right - 2 * density, h - 3 * density,
                    6 * density, 6 * density, paint,
                )
            }
            paint.color = if (night || i == selected) 0xFFFFFFFF.toInt() else 0xFF1B232C.toInt()
            paint.textSize = 19 * density
            drawCentered(canvas, text, (left + right) / 2, h / 2)
            paint.color = 0x55808A94
            canvas.drawRect(right - density / 2, h * 0.25f, right + density / 2, h * 0.75f, paint)
        }
    }

    /** 指で隠れるので、押している文字をキーの上に大きく出す。 */
    private fun drawBubble(canvas: Canvas, t: Touch) {
        val key = t.placed.key
        val label = if (t.alt) key.altLabel ?: (key.alt as? Action.Letter)?.char?.toString() ?: return else key.label
        if (!t.alt && (key.style == Style.CONTROL || key.style == Style.ACCENT || key.action == Action.Space)) return
        val r = t.placed.rect
        if (r.top <= 0f) return
        val h = 50 * density
        val w = max(r.width() * 1.3f, 48 * density)
        val cx = r.centerX().coerceIn(w / 2, width - w / 2)
        val top = max(0f, r.top - h)
        paint.color = if (t.alt) 0xFFB5651D.toInt() else 0xFF2F9C8F.toInt()
        canvas.drawRoundRect(cx - w / 2, top, cx + w / 2, top + h, 8 * density, 8 * density, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 27 * density
        drawCentered(canvas, label, cx, top + h / 2)
    }

    // ---- 指の動き ----

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val index = e.actionIndex
        val id = e.getPointerId(index)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(id, e.getX(index), e.getY(index))
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                // 素早くはじくと MOVE が来ないまま離れることがある
                move(id, e.getX(index), e.getY(index))
                up(id)
            }
            MotionEvent.ACTION_CANCEL -> cancelTouches()
        }
        invalidate()
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        // 早打ちで指が重なったときは、先に押したキーを先に確定する
        for (other in touches.keys.toList()) up(other)

        if (hasStrip && y < stripHeight) {
            stripPointer = id
            stripDownX = x
            stripLastX = x
            stripDragged = false
            return
        }
        val p = placed.firstOrNull { it.rect.contains(x, y) } ?: return
        if (vibrate) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val touch = Touch(p, x, y)
        touches[id] = touch
        if (p.key.repeat) {
            touch.consumed = true
            listener.onAction(p.key.action)
            schedule(touch, REPEAT_DELAY) { repeat(touch) }
        } else if (p.key.alt != null) {
            schedule(touch, LONG_PRESS) {
                touch.alt = true
                if (vibrate) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                invalidate()
            }
        }
    }

    private fun repeat(touch: Touch) {
        listener.onAction(touch.placed.key.action)
        schedule(touch, REPEAT_INTERVAL) { repeat(touch) }
    }

    private fun schedule(touch: Touch, delay: Long, block: () -> Unit) {
        touch.timer = Runnable(block).also { handler.postDelayed(it, delay) }
    }

    private fun move(id: Int, x: Float, y: Float) {
        if (id == stripPointer) {
            if (abs(x - stripDownX) > 8 * density) stripDragged = true
            if (stripDragged) {
                val end = max(0f, (candidateRects.lastOrNull()?.right ?: 0f) - width)
                scroll = (scroll + stripLastX - x).coerceIn(0f, end)
            }
            stripLastX = x
            return
        }
        val t = touches[id] ?: return
        val key = t.placed.key
        if (key.alt != null && t.y - y > FLICK * density) t.alt = true
        if (key.action == Action.Space) {
            val steps = ((x - t.x) / (CURSOR_STEP * density)).toInt()
            if (steps != t.cursorSteps) {
                t.consumed = true
                listener.onCursorMove(steps - t.cursorSteps)
                t.cursorSteps = steps
            }
        }
    }

    private fun up(id: Int) {
        if (id == stripPointer) {
            stripPointer = -1
            if (!stripDragged) {
                val i = candidateRects.indexOfFirst { stripDownX + scroll in it.left..it.right }
                if (i >= 0) listener.onCandidate(i)
            }
            return
        }
        val t = touches.remove(id) ?: return
        t.timer?.let(handler::removeCallbacks)
        if (t.consumed) return
        listener.onAction(if (t.alt) t.placed.key.alt!! else t.placed.key.action)
    }

    fun cancelTouches() {
        touches.values.forEach { it.timer?.let(handler::removeCallbacks) }
        touches.clear()
        stripPointer = -1
    }

    override fun onDetachedFromWindow() {
        cancelTouches()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val LONG_PRESS = 350L
        const val REPEAT_DELAY = 380L
        const val REPEAT_INTERVAL = 45L
        const val FLICK = 22
        const val CURSOR_STEP = 14
    }
}
