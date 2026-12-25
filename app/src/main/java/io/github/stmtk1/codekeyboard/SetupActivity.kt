package io.github.stmtk1.codekeyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale

/** キーボードを有効にする手順、試し打ち、設定の画面 */
class SetupActivity : Activity() {
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(this)
        val pad = (16 * resources.displayMetrics.density).toInt()
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        heading("使い始める")
        button("1. コードキーボードを有効にする") {
            startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
        }
        button("2. コードキーボードに切り替える") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        add(
            EditText(this).apply {
                id = android.R.id.edit // 画面を回転しても入力を残す
                hint = "3. ここで試し打ち"
                minLines = 3
                gravity = android.view.Gravity.TOP
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            },
        )

        heading("使い方")
        body(
            """
            ・キーの右上の小さい文字は、上にはじくか長押しで入力します。
            ・( { [ < " ' を上にはじくと、閉じる側も入力してカーソルを間に置きます。
            ・英字を上にはじくと大文字になります。⇧ を2回押すと大文字に固定します。
            ・「A / あ」で英語と日本語（ローマ字入力）を切り替えます。
            ・日本語は、候補を押すか、空白キーで選んで ⏎ で確定します。
            ・空白キーを左右になぞるとカーソルが動きます。⇧ を押してから矢印を押すと範囲を選びます。
            ・Ctrl を押してから c / v / x / z / a を押すと、コピーや貼り付けなどができます。
            ・🌐 で前に使っていたキーボードに戻ります。
            """.trimIndent(),
        )

        heading("設定")
        val label = body("")
        fun showHeight() {
            label.text = "キーの高さ: ${settings.height}%"
        }
        showHeight()
        add(
            SeekBar(this).apply {
                max = 8
                progress = (settings.height - 80) / 5
                contentDescription = "キーの高さ"
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        if (fromUser) settings.height = 80 + value * 5
                        showHeight()
                    }

                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            },
        )
        add(
            CheckBox(this).apply {
                text = "キーを押したときに振動する"
                isChecked = settings.vibrate
                setOnCheckedChangeListener { _, on -> settings.vibrate = on }
            },
        )
        button("覚えた変換を消す") {
            AlertDialog.Builder(this)
                .setMessage("これまでに選んだ変換の記録を消しますか？")
                .setPositiveButton("消す") { _, _ -> settings.historyGeneration++ }
                .setNegativeButton("やめる", null)
                .show()
        }
        body("このアプリは通信の権限を持たず、入力した内容を端末の外に送りません。")
        button("辞書のライセンス") {
            val text = assets.open("NOTICE.txt").bufferedReader().use { it.readText() }
            AlertDialog.Builder(this).setMessage(text).setPositiveButton("閉じる", null).show()
        }

        val scroll = ScrollView(this).apply { addView(column) }
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            // Android 15 以降は画面の端まで描くので、バーとキーボードのぶんを空ける
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout(),
                )
                v.setPadding(i.left, i.top, i.right, i.bottom)
                WindowInsets.CONSUMED
            }
        }
        setContentView(scroll)
    }

    private fun <T : View> add(v: T): T {
        if (v is TextView) v.textLocale = Locale.JAPAN // 漢字を日本語の字形で出す
        column.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return v
    }

    private fun heading(s: String) = add(
        TextView(this).apply {
            text = s
            textSize = 20f
            setPadding(0, (20 * resources.displayMetrics.density).toInt(), 0, 8)
            isAccessibilityHeading = true
        },
    )

    private fun body(s: String) = add(
        TextView(this).apply {
            text = s
            textSize = 15f
            setLineSpacing(0f, 1.3f)
        },
    )

    private fun button(s: String, onClick: () -> Unit) = add(
        Button(this).apply {
            text = s
            isAllCaps = false
            setOnClickListener { onClick() }
        },
    )
}
