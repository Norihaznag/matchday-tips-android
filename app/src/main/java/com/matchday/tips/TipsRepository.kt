package com.matchday.tips

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Document
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MatchTip(
    val id: String,
    val league: String,
    val leagueLogo: String,
    val date: String,
    val kickoff: String,
    val home: String,
    val away: String,
    val homeLogo: String,
    val awayLogo: String,
    val prediction: String,
    val hotTip: String,
    val otherTips: List<String>,
    val isToday: Boolean,
    val isUpcoming: Boolean
)

object TipsRepository {
    private const val URL = "https://footballwhispers.com/blog/todays-betting-tips/"
    private val fixturePattern = Regex("(?i)^(.+?)\\s+vs\\.?\\s+(.+?)$")
    private val datePattern = Regex("\\b\\d{1,2}/\\d{1,2}/\\d{2,4}\\b")
    private val timePattern = Regex("\\b(?:[01]?\\d|2[0-3]):[0-5]\\d\\b")
    private val marketLabels = listOf(
        "Hot tip", "Correct score", "Anytime goalscorer", "Both Teams To Score",
        "Total cards", "Double chance", "Total Goals", "HT/FT", "To qualify",
        "First goalscorer", "First team to score"
    )

    suspend fun fetch(): Result<List<MatchTip>> = withContext(Dispatchers.IO) {
        runCatching {
            val document = Jsoup.connect(URL)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .timeout(7_000)
                .maxBodySize(1_500_000)
                .followRedirects(true)
                .get()
            parse(document)
        }
    }

    private fun parse(document: Document): List<MatchTip> {
        val links = document.select("a[href]")
        val results = mutableListOf<MatchTip>()
        val seen = mutableSetOf<String>()

        for (link in links) {
            val linkText = link.text().replace(Regex("\\s+"), " ").trim()
            if (!linkText.startsWith("Read full ", true) || !linkText.endsWith(" prediction", true)) continue
            val fixture = linkText.removePrefixIgnoreCase("Read full ").removeSuffixIgnoreCase(" prediction").trim()
            val parts = fixturePattern.matchEntire(fixture) ?: continue
            val home = parts.groupValues[1].trim()
            val away = parts.groupValues[2].trim()
            if (home.isBlank() || away.isBlank()) continue

            val card = findMatchCard(link) ?: continue
            val flat = card.text().replace(Regex("\\s+"), " ").trim()
            val prediction = extractValue(flat, "Our prediction", marketLabels + "Our prediction")
            if (prediction.isBlank()) continue

            val competition = findCompetition(link, card)
            val date = datePattern.find(flat)?.value.orEmpty()
            val kickoff = timePattern.find(flat)?.value.orEmpty()
            val dateValue = parseDate(date)
            val today = dateValue == LocalDate.now()
            val upcoming = dateValue == null || !dateValue.isBefore(LocalDate.now())
            val id = digest("$home|$away|$date")
            if (!seen.add(id)) continue

            results += MatchTip(
                id = id,
                league = competition.first,
                leagueLogo = competition.second,
                date = date,
                kickoff = kickoff,
                home = home,
                away = away,
                homeLogo = findTeamLogo(card, home),
                awayLogo = findTeamLogo(card, away),
                prediction = prediction,
                hotTip = extractValue(flat, "Hot tip", marketLabels),
                otherTips = marketLabels.filter { it != "Hot tip" }.mapNotNull { label ->
                    extractValue(flat, label, marketLabels).takeIf { it.isNotBlank() }?.let { "$label: $it" }
                }.distinct(),
                isToday = today,
                isUpcoming = upcoming
            )
        }
        return results
    }

    private fun findMatchCard(link: Element): Element? {
        var current: Element? = link
        repeat(10) {
            val node = current ?: return null
            val text = node.text()
            if (text.contains("Our prediction", true) && text.contains(" vs ", true) && text.length < 5000) return node
            current = node.parent()
        }
        return null
    }

    private fun findCompetition(link: Element, card: Element): Pair<String, String> {
        fun candidateFrom(element: Element): String? {
            val nodes = buildList {
                if (element.tagName().matches(Regex("h[1-6]|button"))) add(element)
                element.select("h1,h2,h3,h4,h5,h6,button").forEach { add(it) }
                add(element)
            }
            return nodes.asSequence().mapNotNull { cleanCompetition(it.text()) }.firstOrNull()
        }

        fun logoFrom(element: Element): String {
            val image = element.select("img").firstOrNull() ?: return ""
            return imageUrl(image)
        }

        var node: Element? = link
        repeat(12) {
            val current = node ?: return Pair("Other", "")
            var sibling = current.previousElementSibling()
            repeat(10) {
                val prior = sibling ?: return@repeat
                val name = candidateFrom(prior)
                if (name != null) {
                    val logo = logoFrom(prior).ifBlank { findLeagueIconNearby(prior) }
                    return Pair(name, logo)
                }
                sibling = prior.previousElementSibling()
            }
            node = current.parent()
        }

        // Some page templates put the competition button inside a shared wrapper.
        val wrapper = card.parent()
        if (wrapper != null) {
            wrapper.select("button").forEach { button ->
                val name = cleanCompetition(button.text())
                if (name != null) return Pair(name, logoFrom(button))
            }
        }
        return Pair("Other", "")
    }

    private fun findLeagueIconNearby(element: Element): String {
        val parent = element.parent() ?: return ""
        val imgs = parent.select("img")
        return imgs.firstOrNull()?.let { imageUrl(it) }.orEmpty()
    }

    private fun cleanCompetition(raw: String): String? {
        var value = raw.replace(Regex("\\s+"), " ").trim()
        if (value.isBlank()) return null
        value = value
            .replace(Regex("(?i)^today'?s\\s+"), "")
            .replace(Regex("(?i)^all\\s+"), "")
            .replace(Regex("(?i)^our\\s+top\\s+predictions?\\s+for\\s+today.*$"), "")
            .replace(Regex("(?i)\\s*predictions?\\s*(?:&\\s*betting\\s*tips?)?.*$"), "")
            .replace(Regex("(?i)\\s*betting\\s*tips?.*$"), "")
            .trim(' ', '-', '–', '|', ':', '&')
        val lower = value.lowercase(Locale.ROOT)
        if (value.length !in 3..55) return null
        if (lower in listOf("upcoming events", "our top", "top", "football", "today", "tomorrow", "other")) return null
        if ("upcoming" in lower || "all results" in lower || "results" in lower) return null
        return value
    }

    private fun findTeamLogo(card: Element, team: String): String {
        val normalized = normalize(team)
        val image = card.select("img").firstOrNull { img ->
            val label = normalize(img.attr("alt").ifBlank { img.attr("title") })
            label == normalized || (label.isNotBlank() && (label.contains(normalized) || normalized.contains(label)))
        } ?: return ""
        return imageUrl(image)
    }

    private fun imageUrl(image: Element): String {
        val key = listOf("data-src", "data-lazy-src", "data-original", "src").firstOrNull {
            image.attr(it).isNotBlank() && !image.attr(it).startsWith("data:image")
        } ?: return ""
        val raw = image.attr(key)
        return image.absUrl(key).ifBlank { raw }
    }

    private fun extractValue(text: String, label: String, labels: List<String>): String {
        val start = Regex("(?i)\\b" + Regex.escape(label) + "\\b\\s*").find(text) ?: return ""
        val end = labels.asSequence()
            .filterNot { it.equals(label, true) }
            .mapNotNull { Regex("(?i)\\b" + Regex.escape(it) + "\\b").find(text, start.range.last + 1)?.range?.first }
            .minOrNull() ?: text.length
        return text.substring(start.range.last + 1, end).trim().trim(':', '-', '•', '|').take(180)
    }

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun parseDate(value: String): LocalDate? {
        if (value.isBlank()) return null
        return listOf("d/M/yy", "dd/MM/yy", "d/M/yyyy", "dd/MM/yyyy").firstNotNullOfOrNull { pattern ->
            runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern, Locale.UK)) }.getOrNull()
        }
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    private fun String.removePrefixIgnoreCase(prefix: String): String = if (startsWith(prefix, true)) substring(prefix.length) else this
    private fun String.removeSuffixIgnoreCase(suffix: String): String = if (endsWith(suffix, true)) dropLast(suffix.length) else this

    fun encode(items: List<MatchTip>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("league", item.league); put("leagueLogo", item.leagueLogo)
                put("date", item.date); put("kickoff", item.kickoff)
                put("home", item.home); put("away", item.away)
                put("homeLogo", item.homeLogo); put("awayLogo", item.awayLogo)
                put("prediction", item.prediction); put("hotTip", item.hotTip)
                put("otherTips", JSONArray(item.otherTips)); put("isToday", item.isToday)
                put("isUpcoming", item.isUpcoming)
            })
        }
        return array.toString()
    }

    fun decode(raw: String): List<MatchTip> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            MatchTip(
                id = o.optString("id"),
                league = o.optString("league", "Other"),
                leagueLogo = o.optString("leagueLogo", ""),
                date = o.optString("date"),
                kickoff = o.optString("kickoff"),
                home = o.optString("home"),
                away = o.optString("away"),
                homeLogo = o.optString("homeLogo"),
                awayLogo = o.optString("awayLogo"),
                prediction = o.optString("prediction"),
                hotTip = o.optString("hotTip"),
                otherTips = o.optJSONArray("otherTips")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                isToday = o.optBoolean("isToday"),
                isUpcoming = o.optBoolean("isUpcoming", true)
            )
        }
    }.getOrDefault(emptyList())
}
