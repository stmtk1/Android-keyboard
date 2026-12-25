package io.github.stmtk1.codekeyboard

import java.io.File

/** 選んだ変換を端末の中だけに覚え、次から先頭に出す。 */
class History(private val file: File) {
    // 読み -> 新しい順の表記。古い読みから忘れる。
    private val words = object : LinkedHashMap<String, List<String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<String>>) = size > MAX_READINGS
    }

    init {
        runCatching {
            if (file.exists()) {
                file.forEachLine { line ->
                    val cells = line.split("\t")
                    if (cells.size > 1) words[cells[0]] = cells.drop(1)
                }
            }
        }
    }

    fun find(reading: String): List<String> = words[reading].orEmpty()

    fun learn(reading: String, text: String) {
        if (reading.isEmpty() || '\t' in text || '\n' in text) return
        if (find(reading).firstOrNull() == text) return
        words[reading] = (listOf(text) + find(reading).filter { it != text }).take(3)
        save()
    }

    fun clear() {
        words.clear()
        file.delete()
    }

    private fun save() {
        runCatching {
            val temp = File(file.path + ".tmp")
            temp.writeText(words.entries.joinToString("") { (k, v) -> "$k\t${v.joinToString("\t")}\n" })
            temp.renameTo(file)
        }
    }

    private companion object {
        const val MAX_READINGS = 3000
    }
}
