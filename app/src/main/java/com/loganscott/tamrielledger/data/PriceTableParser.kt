package com.loganscott.tamrielledger.data

/**
 * Reads prices out of Tamriel Trade Centre's PriceTable*.lua file.
 *
 * The file is one big Lua table:
 *   self.PriceTable={["Data"]={[1321]={[0]={[1]={[-1]={["A"]=18.77,["SA"]=12.62,...},},},},[...]...}}
 * keyed by TTC item id. Rather than parse ~5 MB into objects, we walk the top level of
 * ["Data"], skip every entry by brace counting, and only look inside the ids we want.
 *
 * Price preference: SA (average sale price) → S (TTC suggested) → A (average listing).
 */
object PriceTableParser {
    private const val DATA_KEY = "[\"Data\"]={"
    private val PRICE_KEYS = listOf("SA", "S", "A")

    fun parse(text: String, wanted: Set<Int>): Map<Int, Double> {
        val out = HashMap<Int, Double>()
        var i = text.indexOf(DATA_KEY)
        require(i >= 0) { "Not a TTC price table" }
        i += DATA_KEY.length

        while (i < text.length) {
            when (text[i]) {
                '}' -> break
                ',', ' ', '\n', '\r', '\t' -> { i++; continue }
            }
            // Expect [<int>]={
            require(text[i] == '[') { "Unexpected character at $i" }
            var j = i + 1
            if (text[j] == '-') j++
            while (text[j].isDigit()) j++
            val id = text.substring(i + 1, j).toInt()
            require(text.startsWith("]={", j)) { "Unexpected entry at $i" }
            val start = j + 2
            val end = matchingBrace(text, start)
            if (id in wanted) pickPrice(text, start, end)?.let { out[id] = it }
            i = end + 1
        }
        return out
    }

    private fun matchingBrace(text: String, open: Int): Int {
        var depth = 0
        for (k in open until text.length) {
            when (text[k]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return k
            }
        }
        throw IllegalArgumentException("Unbalanced braces in price table")
    }

    private fun pickPrice(text: String, start: Int, end: Int): Double? {
        for (key in PRICE_KEYS) {
            val marker = "[\"$key\"]="
            val at = text.indexOf(marker, start)
            if (at < 0 || at > end) continue
            var k = at + marker.length
            val numStart = k
            while (k < end && (text[k].isDigit() || text[k] == '.')) k++
            text.substring(numStart, k).toDoubleOrNull()?.let { return it }
        }
        return null
    }
}
