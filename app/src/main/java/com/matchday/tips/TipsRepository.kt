package com.matchday.tips

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MatchTip(
    val id: String,
    val league: String,
    val date: String,
    val kickoff: String,
    val home: String,
    val away: String,
    val prediction: String,
    val hotTip: String,
    val otherTips: List<String>,
    val isToday: Boolean
)

object TipsRepository {
    private const val URL = "https://footballwhispers.com/blog/todays-betting-tips/"
    private val matchPattern = Regex("(?i)^(.+?)\\s+vs\\.?\\s+(.+)$")
    private val datePattern = Regex("\\b\\d{1,2}/\\d{1,2}/\\d{2,4}\\b")
    private val timePattern = Regex("\\b(?:[01]?\\d|2[0-3]):[0-5]\\d\\b")
    private val labels = listOf("Hot tip", "Correct score", "Anytime goalscorer", "Both Teams To Score", "Total cards", "Double chance", "Total Goals", "HT/FT", "To qualify", "First goalscorer", "First team to score")

    suspend fun fetch(): Result<List<MatchTip>> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = Jsoup.connect(URL)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .timeout(18_000)
                .followRedirects(true)
                .get()
            parse(doc)
        }
    }

    private fun parse(doc: org.jsoup.nodes.Document): List<MatchTip> {
        val candidates = doc.select("h1,h2,h3,h4,h5,div,span,p,a")
            .filter { element ->
                val text = element.ownText().trim().replace(Regex("\\s+"), " ")
                matchPattern.matches(text) && text.length < 120
            }
        val seen = linkedSetOf<String>()
        val results = mutableListOf<MatchTip>()

        for (node in candidates) {
            val matchText = node.ownText().trim().replace(Regex("\\s+"), " ")
            val parts = matchPattern.matchEntire(matchText) ?: continue
            val home = parts.groupValues[1].trim()
            val away = parts.groupValues[2].trim()
            val key = "$home|$away".lowercase(Locale.ROOT)
            if (!seen.add(key)) continue

            val card = generateSequence(node as Element?) { it.parent() }
                .take(8)
                .firstOrNull {
                    val text = it.text()
                    text.contains("Our prediction", ignoreCase = true) &&
                        text.length < 6500
                } ?: continue

            val full = card.wholeText().replace('\u00a0', ' ')
            val flat = card.text().replace(Regex("\\s+"), " ").trim()
            val prediction = extract(flat, "Our prediction", labels + listOf("Our prediction"))
            if (prediction.isBlank()) continue
            val hotTip = extract(flat, "Hot tip", labels)
            val other = labels.filter { it != "Hot tip" }.mapNotNull { label ->
                extract(flat, label, labels)?.takeIf { it.isNotBlank() }?.let { "$label: $it" }
            }.distinct()

            val date = datePattern.find(full)?.value ?: datePattern.find(flat)?.value.orEmpty()
            val kickoff = timePattern.find(full)?.value ?: timePattern.find(flat)?.value.orEmpty()
            val league = findLeague(node, card, doc)
            val dateObj = parseDate(date)
            val today = dateObj == LocalDate.now()
            val id = digest(key + date)
            results += MatchTip(id, league, date, kickoff, home, away, prediction, hotTip, other, today)
        }
        return results.distinctBy { it.id }
    }

    private fun extract(text: String, label: String, allLabels: List<String>): String {
        val start = Regex("(?i)\\b" + Regex.escape(label) + "\\b\\s*").find(text) ?: return ""
        val endCandidates = allLabels.mapNotNull { next ->
            if (next.equals(label, true)) null else Regex("(?i)\\b" + Regex.escape(next) + "\\b").find(text, start.range.last + 1)?.range?.first
        }
        val end = endCandidates.minOrNull() ?: text.length
        return text.substring(start.range.last + 1, end).trim().trim(':', '-', '•', '|')
            .take(180)
    }

    private fun findLeague(node: Element, card: Element, doc: org.jsoup.nodes.Document): String {
        val heading = card.parents().asSequence()
            .flatMap { parent -> parent.select("h2,h3,h4").asSequence() }
            .firstOrNull { it.text().length in 3..90 && !it.text().contains("prediction", true) }
        if (heading != null) return heading.text().trim()
        var previous = card.previousElementSibling()
        repeat(5) {
            if (previous != null) {
                val candidate = previous!!.text().trim()
                if (candidate.length in 3..80 && !candidate.contains("prediction", true)) return candidate
                previous = previous!!.previousElementSibling()
            }
        }
        return "Football"
    }

    private fun parseDate(value: String): LocalDate? {
        if (value.isBlank()) return null
        val patterns = listOf("d/M/yy", "dd/MM/yy", "d/M/yyyy", "dd/MM/yyyy")
        return patterns.firstNotNullOfOrNull { pattern ->
            runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern, Locale.UK)) }.getOrNull()
        }
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    fun encode(items: List<MatchTip>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("league", item.league); put("date", item.date)
                put("kickoff", item.kickoff); put("home", item.home); put("away", item.away)
                put("prediction", item.prediction); put("hotTip", item.hotTip)
                put("otherTips", JSONArray(item.otherTips)); put("isToday", item.isToday)
            })
        }
        return array.toString()
    }

    fun decode(raw: String): List<MatchTip> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            MatchTip(
                o.optString("id"), o.optString("league"), o.optString("date"),
                o.optString("kickoff"), o.optString("home"), o.optString("away"),
                o.optString("prediction"), o.optString("hotTip"),
                o.optJSONArray("otherTips")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                o.optBoolean("isToday")
            )
        }
    }.getOrDefault(emptyList())
}
