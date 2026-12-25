package io.github.stmtk1.codekeyboard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * tools/build_dict.py が作った辞書（dict.bin と conn.bin）を読む。
 * ファイルの形式は build_dict.py の説明を参照。
 */
class Dictionary(dict: ByteBuffer, conn: ByteBuffer) {
    private val keyOffsets: java.nio.IntBuffer
    private val entryStarts: java.nio.IntBuffer
    private val surfaces: java.nio.IntBuffer
    private val lids: java.nio.CharBuffer
    private val rids: java.nio.CharBuffer
    private val costs: java.nio.CharBuffer
    private val keys: ByteBuffer
    private val pool: ByteBuffer
    private val connection: java.nio.ShortBuffer
    private val flags: ByteBuffer
    private val posCount: Int

    /** 登録されている読みの数 */
    val keyCount: Int

    init {
        dict.order(ByteOrder.LITTLE_ENDIAN)
        conn.order(ByteOrder.LITTLE_ENDIAN)
        require(magic(dict) == "CKD1" && magic(conn) == "CKC1") { "辞書の形式が違います" }
        keyCount = dict.getInt(4)
        val entries = dict.getInt(8)
        val keyBytes = dict.getInt(12)
        val poolBytes = dict.getInt(16)
        var at = 20
        fun slice(length: Int): ByteBuffer {
            val d = dict.duplicate()
            d.position(at)
            d.limit(at + length)
            at += length
            return d.slice().order(ByteOrder.LITTLE_ENDIAN)
        }
        keyOffsets = slice((keyCount + 1) * 4).asIntBuffer()
        entryStarts = slice((keyCount + 1) * 4).asIntBuffer()
        surfaces = slice(entries * 4).asIntBuffer()
        lids = slice(entries * 2).asCharBuffer()
        rids = slice(entries * 2).asCharBuffer()
        costs = slice(entries * 2).asCharBuffer()
        keys = slice(keyBytes)
        pool = slice(poolBytes)

        posCount = conn.getInt(4)
        val c = conn.duplicate()
        c.position(8)
        connection = c.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        c.position(8 + posCount * posCount * 2)
        flags = c.slice()
    }

    private fun magic(b: ByteBuffer) = String(CharArray(4) { b.get(it).toInt().toChar() })

    fun entries(key: Int) = entryStarts[key] until entryStarts[key + 1]
    fun lid(entry: Int) = lids[entry].code
    fun rid(entry: Int) = rids[entry].code
    fun cost(entry: Int) = costs[entry].code and 0x7FFF
    fun isTerm(entry: Int) = costs[entry].code and 0x8000 != 0
    fun connect(rid: Int, lid: Int) = connection[rid * posCount + lid].toInt()

    /** 助詞・助動詞・接尾語など、前の語にくっつく品詞か */
    fun isFunctional(lid: Int) = flags[lid].toInt() and 1 != 0

    /** 予測に出してよい品詞か（活用の途中の形などは出さない） */
    fun isPredictable(lid: Int) = flags[lid].toInt() and 2 != 0

    fun surface(entry: Int, reading: String): String {
        val ref = surfaces[entry]
        if (ref == -1) return reading
        if (ref == -2) return toKatakana(reading)
        val bytes = ByteArray(pool[ref].toInt() and 0xFF) { pool[ref + 1 + it] }
        return String(bytes, Charsets.UTF_8)
    }

    fun reading(key: Int): String {
        val start = keyOffsets[key]
        return String(CharArray(keyOffsets[key + 1] - start) { decode(keys[start + it].toInt()) })
    }

    fun keyLength(key: Int) = keyOffsets[key + 1] - keyOffsets[key]

    /** 読みが [prefix] で始まるキーの範囲。なければ空。 */
    fun prefixRange(prefix: ByteArray, length: Int = prefix.size): IntRange {
        val lo = lowerBound(prefix, length, false)
        return lo until lowerBound(prefix, length, true)
    }

    /** [key] 以上（after のときは、key で始まるものより後）の最初の位置 */
    private fun lowerBound(key: ByteArray, length: Int, after: Boolean): Int {
        var lo = 0
        var hi = keyCount
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val c = compare(mid, key, length)
            if (c < 0 || (after && c == 0)) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** 先頭 [length] 文字だけを比べる。キーの方が短ければ負。 */
    private fun compare(index: Int, key: ByteArray, length: Int): Int {
        val start = keyOffsets[index]
        val size = keyOffsets[index + 1] - start
        for (i in 0 until length) {
            if (i >= size) return -1
            val d = keys[start + i] - key[i]
            if (d != 0) return d
        }
        return 0
    }

    companion object {
        /** かな1文字を1バイトにする。辞書に出てこない文字は 0。 */
        fun encode(reading: String) = ByteArray(reading.length) {
            when (val c = reading[it]) {
                in 'ぁ'..'ゖ' -> (c.code - 0x3040).toByte()
                'ー' -> 0x57
                else -> 0
            }
        }

        private fun decode(b: Int) = if (b == 0x57) 'ー' else (b + 0x3040).toChar()
    }
}
