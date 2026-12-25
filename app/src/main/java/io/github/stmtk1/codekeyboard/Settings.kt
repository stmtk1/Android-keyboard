package io.github.stmtk1.codekeyboard

import android.content.Context
import java.io.File

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** キーの高さ（%） */
    var height: Int
        get() = prefs.getInt("height", 100)
        set(value) = prefs.edit().putInt("height", value).apply()

    var vibrate: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(value) = prefs.edit().putBoolean("vibrate", value).apply()

    var japanese: Boolean
        get() = prefs.getBoolean("japanese", false)
        set(value) = prefs.edit().putBoolean("japanese", value).apply()

    /** 変わるたびに、キーボードが覚えている変換を消す */
    var historyGeneration: Int
        get() = prefs.getInt("history_generation", 0)
        set(value) = prefs.edit().putInt("history_generation", value).apply()

    companion object {
        fun historyFile(context: Context) = File(context.filesDir, "history.tsv")
    }
}
