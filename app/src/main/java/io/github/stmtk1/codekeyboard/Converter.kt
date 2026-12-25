package io.github.stmtk1.codekeyboard

import java.util.PriorityQueue

/** 変換候補。[length] は読みのうち何文字ぶんを確定するか。 */
data class Candidate(val text: String, val length: Int)

/** 読みから変換候補を作る。単語のつながりやすさの合計が最小になる並びを探す。 */
class Converter(private val dict: Dictionary) {

    private class Node(
        val start: Int, val end: Int, val entry: Int,
        val lid: Int, val rid: Int, val cost: Int,
    ) {
        /** 文頭からこの語までの最小コスト */
        var best = 0
    }

    /** 文末からさかのぼる途中の経路 */
    private class Path(val node: Node, val next: Path?, val suffix: Int, val estimate: Int)

    fun convert(reading: String, learned: List<String> = emptyList()): List<Candidate> {
        if (reading.isEmpty()) return emptyList()
        val n = reading.length
        val out = LinkedHashMap<String, Int>()
        fun add(text: String, length: Int = n) {
            if (text !in out) out[text] = length
        }

        learned.forEach { add(it) }

        val codes = Dictionary.encode(reading)
        val exact = exactEntries(codes, 0, n)
        val sentences = if (n <= MAX_SENTENCE) search(reading, codes) else emptyList()
        sentences.firstOrNull()?.let { add(text(it, reading)) }
        exact.filter { dict.isTerm(it) }.take(5).forEach { add(dict.surface(it, reading)) }
        sentences.drop(1).forEach { add(text(it, reading)) }
        predictions(codes).forEach { add(it) }

        // 先頭の文節だけを確定する候補
        sentences.firstOrNull()?.let { path ->
            val head = firstPhrase(path)
            val length = head.last().end
            if (length < n) add(head.joinToString("") { surface(it, reading) }, length)
        }

        exact.forEach { add(dict.surface(it, reading)) }
        add(reading)
        add(toKatakana(reading))
        for (length in n - 1 downTo 1) {
            if (out.size >= MAX_CANDIDATES) break
            exactEntries(codes, 0, length).take(8)
                .forEach { add(dict.surface(it, reading.substring(0, length)), length) }
        }
        return out.map { Candidate(it.key, it.value) }
    }

    /** 読みがちょうど一致する項目を、文節として使いやすい順に返す。 */
    private fun exactEntries(codes: ByteArray, start: Int, end: Int): List<Int> {
        val key = codes.copyOfRange(start, end)
        val range = dict.prefixRange(key)
        if (range.isEmpty() || dict.keyLength(range.first) != key.size) return emptyList()
        return dict.entries(range.first).sortedBy { dict.connect(0, dict.lid(it)) + dict.cost(it) }
    }

    /** 入力の続きを予測する。専門用語を優先する。 */
    private fun predictions(codes: ByteArray): List<String> {
        if (codes.size < 2) return emptyList()
        val range = dict.prefixRange(codes)
        val top = PriorityQueue<Pair<Int, Int>>(compareByDescending { it.second }) // 項目, スコア
        val entryKey = HashMap<Int, Int>()
        for (key in range.first..minOf(range.last, range.first + MAX_SCAN)) {
            val extra = dict.keyLength(key) - codes.size
            if (extra == 0) continue
            for (e in dict.entries(key)) {
                if (!dict.isPredictable(dict.lid(e))) continue
                val score = dict.cost(e) + extra * 300 - if (dict.isTerm(e)) 3000 else 0
                if (score > MAX_PREDICTION_SCORE) continue
                if (top.size == MAX_PREDICTIONS && score >= top.peek()!!.second) continue
                top.add(e to score)
                entryKey[e] = key
                if (top.size > MAX_PREDICTIONS) top.poll()
            }
        }
        return top.sortedBy { it.second }
            .map { (e, _) -> dict.surface(e, dict.reading(entryKey.getValue(e))) }
    }

    private fun surface(node: Node, reading: String): String {
        val part = reading.substring(node.start, node.end)
        return if (node.entry < 0) part else dict.surface(node.entry, part)
    }

    private fun text(path: List<Node>, reading: String) = path.joinToString("") { surface(it, reading) }

    private fun firstPhrase(path: List<Node>): List<Node> {
        val next = path.drop(1).indexOfFirst { !dict.isFunctional(it.lid) }
        return if (next < 0) path else path.take(next + 1)
    }

    /** 前向きに最小コストを求め、後ろからコストの小さい順に [SENTENCES] 通りの並びを取り出す。 */
    private fun search(reading: String, codes: ByteArray): List<List<Node>> {
        val n = reading.length
        val endingAt = Array(n + 1) { ArrayList<Node>() }
        val bos = Node(0, 0, -1, 0, 0, 0)
        endingAt[0].add(bos)

        for (start in 0 until n) {
            if (endingAt[start].isEmpty()) continue
            // 同じ品詞からの接続はまとめて、最小のものだけを見る
            val left = HashMap<Int, Int>()
            for (p in endingAt[start]) left[p.rid] = minOf(left[p.rid] ?: Int.MAX_VALUE, p.best)
            val leftRids = left.keys.toIntArray()
            val leftCosts = IntArray(leftRids.size) { left.getValue(leftRids[it]) }
            val byLid = HashMap<Int, Int>()

            fun add(node: Node) {
                node.best = node.cost + byLid.getOrPut(node.lid) {
                    var min = Int.MAX_VALUE
                    for (i in leftRids.indices) {
                        val c = leftCosts[i] + dict.connect(leftRids[i], node.lid)
                        if (c < min) min = c
                    }
                    min
                }
                endingAt[node.end].add(node)
            }

            val rest = codes.copyOfRange(start, n)
            for (length in 1..rest.size) {
                if (rest[length - 1].toInt() == 0) break
                val range = dict.prefixRange(rest, length)
                if (range.isEmpty()) break
                if (dict.keyLength(range.first) != length) continue
                for (e in dict.entries(range.first)) {
                    add(Node(start, start + length, e, dict.lid(e), dict.rid(e), dict.cost(e)))
                }
            }
            // 辞書にない文字はそのまま通す
            add(Node(start, start + 1, -1, UNKNOWN_POS, UNKNOWN_POS, UNKNOWN_COST))
        }

        val queue = PriorityQueue<Path>(compareBy { it.estimate })
        for (p in endingAt[n]) {
            val suffix = dict.connect(p.rid, 0)
            queue.add(Path(p, null, suffix, p.best + suffix))
        }
        val results = LinkedHashMap<String, List<Node>>()
        var steps = 0
        while (queue.isNotEmpty() && results.size < SENTENCES && steps++ < MAX_STEPS) {
            val path = queue.poll()!!
            if (path.node === bos) {
                val nodes = generateSequence(path.next) { it.next }.map { it.node }.toList()
                results.putIfAbsent(text(nodes, reading), nodes)
                continue
            }
            for (p in endingAt[path.node.start]) {
                val suffix = path.suffix + path.node.cost + dict.connect(p.rid, path.node.lid)
                queue.add(Path(p, path, suffix, p.best + suffix))
            }
        }
        return results.values.toList()
    }

    companion object {
        private const val MAX_SENTENCE = 60
        private const val SENTENCES = 5
        private const val MAX_STEPS = 400
        private const val MAX_CANDIDATES = 60
        private const val MAX_PREDICTIONS = 6
        private const val MAX_PREDICTION_SCORE = 7500
        private const val MAX_SCAN = 20000
        private const val UNKNOWN_POS = 1851 // 名詞,一般
        private const val UNKNOWN_COST = 15000
    }
}
