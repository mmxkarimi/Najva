package ir.mmxkarimi.najva.asr

import org.json.JSONArray
import org.json.JSONObject

data class TinyAsrWord(
    val text: String,
    val start: Float,
    val end: Float,
    val join: Boolean,
)

sealed interface TinyAsrEvent {
    data class Commit(val words: List<TinyAsrWord>) : TinyAsrEvent
    data class Replace(val words: List<TinyAsrWord>) : TinyAsrEvent
    data class Partial(val open: List<TinyAsrWord>, val tail: List<TinyAsrWord>) : TinyAsrEvent
    data class Eou(val at: Float, val probability: Float) : TinyAsrEvent
}

object TinyAsrEventParser {

    fun parse(json: String): List<TinyAsrEvent> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    when (obj.optString("type")) {
                        "commit" -> add(TinyAsrEvent.Commit(parseWords(obj.optJSONArray("words"))))
                        "replace" -> add(TinyAsrEvent.Replace(parseWords(obj.optJSONArray("words"))))
                        "partial" -> add(
                            TinyAsrEvent.Partial(
                                open = parseWords(obj.optJSONArray("open")),
                                tail = parseWords(obj.optJSONArray("tail")),
                            )
                        )
                        "eou" -> add(
                            TinyAsrEvent.Eou(
                                at = obj.optDouble("at", 0.0).toFloat(),
                                probability = obj.optDouble("p", 0.0).toFloat(),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun formatWords(words: List<TinyAsrWord>): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder()
        words.forEachIndexed { index, word ->
            if (index > 0 && !word.join && sb.isNotEmpty() && !sb.last().isWhitespace()) {
                sb.append(' ')
            }
            sb.append(word.text)
        }
        return sb.toString()
    }

    private fun parseWords(array: JSONArray?): List<TinyAsrWord> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj: JSONObject = array.optJSONObject(i) ?: continue
                add(
                    TinyAsrWord(
                        text = obj.optString("text"),
                        start = obj.optDouble("start", 0.0).toFloat(),
                        end = obj.optDouble("end", 0.0).toFloat(),
                        join = obj.optBoolean("join", false),
                    )
                )
            }
        }
    }
}
