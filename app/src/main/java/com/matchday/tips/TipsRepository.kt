package com.matchday.tips

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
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
    private val fixturePattern = Regex("(?i)^(.+?)\\\\s+vs\\\\.?\\\\s+(.+?)$")
    private val datePattern = Regex("\\\\b\\\\d{1,2}/\\\\d{1,2}/\\\\d{2,4}\\\\b")
    private val timePattern = Regex("\\\\b(?:[01]?\\\\d|2[0-3]):[0-5]\\\\d\\\\b")
    private val marketLabels = listOf(
        "Hot tip", "Correct score", "Anytime goalscorer", "Both Teams To Score",
        "Total cards", "Double chance", "Total Goals", "HT/FT", "To qualify",
        "First goalscorer", "First team to score", "Match result", "Half-time result"
    )

    suspend fun fetch(): Result<List<MatchTip>> = withContext(Dispatchers.IO) {
        runCatching {
            val document = Jsoup.connect(URL)
                .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .timeout(8_000)
                .maxBodySize(2_000_000)
                .followRedirects(true)
                .get()
            parse(document)
        }
    }

    private fun parse(document: Document): List<MatchTip> {
        val results = mutableListOf<MatchTip>()
        val seen = mutableSetOf<String>()
        var activeCompetition = "Other" to ""
        var activeGroupStart = 0

        // Competition headings can precede fixtures; "All [competition]..." links can follow them.
        for (element in document.getAllElements()) {
            if (element.tagName().equals("button", ignoreCase = true)) {
                val name = cleanCompetition(element.text())
                if (name != null) {
                    activeCompetition = name to imageUrl(element.selectFirst("img"))
                    activeGroupStart = results.size
                }
                continue
            }

            if (!element.tagName().equals("a", ignoreCase = true)) continue
            val text = element.text().replace(Regex("\\\\s+"), " ").trim()

            if (text.startsWith("All ", ignoreCase = true) &&
                text.contains("predictions", true) && text.contains("betting tips", true)
            ) {
                val name = cleanCompetition(text)
                if (name != null) {
                    val logo = imageUrl(element.selectFirst("img")).ifBlank { activeCompetition.second }
                    for (index in activeGroupStart until results.size) {
                        if (results[index].league.equals("Other", true) || results[index].league.equals("Football", true)) {
                            results[index] = results[index].copy(league = name, leagueLogo = logo)
                        }
                    }
                    activeCompetition = name to logo
                    activeGroupStart = results.size
                }
                continue
            }

            if (!text.startsWith("Read full ", true) || !text.endsWith(" prediction", true)) continue

            val fixture = text.removePrefixIgnoreCase("Read full ").removeSuffixIgnoreCase(" prediction").trim()
            val teams = fixturePattern.matchEntire(fixture) ?: continue
            val home = teams.groupValues[1].trim()
            val away = teams.groupValues[2].trim()
            if (home.isBlank() || away.isBlank()) continue

            val card = findMatchCard(element) ?: continue
            val plain = card.text().replace(Regex("\\\\s+"), " ").trim()
            val prediction = extractValue(plain, "Our prediction", marketLabels + "Our prediction")
            if (prediction.isBlank()) continue

            val date = datePattern.find(plain)?.value.orEmpty()
            val kickoff = timePattern.find(plain)?.value.orEmpty()
            val matchDate = parseDate(date)
            val id = digest("$home|$away|$date")
            if (!seen.add(id)) continue

            results += MatchTip(
                id = id,
                league = activeCompetition.first,
                leagueLogo = activeCompetition.second,
                date = date,
                kickoff = kickoff,
                home = home,
                away = away,
                homeLogo = findTeamLogo(card, home),
                awayLogo = findTeamLogo(card, away),
                prediction = prediction,
                hotTip = extractValue(plain, "Hot tip", marketLabels),
                otherTips = marketLabels.filter { it != "Hot tip" }.mapNotNull { label ->
                    extractValue(plain, label, marketLabels).takeIf { it.isNotBlank() }?.let { "$label: $it" }
                }.distinct(),
                isToday = matchDate == LocalDate.now(),
                isUpcoming = matchDate == null || !matchDate.isBefore(LocalDate.now())
            )
        }

        return results.distinctBy { it.id }
    }

    private fun cleanCompetition(raw: String): String? {
        val value = raw.replace(Regex("\\\\s+"), " ")
            .replace(Regex("(?i)^today'?s\\\\s+"), "")
            .replace(Regex("(?i)^all\\\\s+"), "")
            .trim()

        val match = Regex("(?i)^(.+?)\\\\s+predictions?\\\\s*&\\\\s*betting\\\\s*tips?$")
            .matchEntire(value) ?: return null
        val name = match.groupValues[1].trim().trim('-', '–', '|', ':', '&')
        if (name.length !in 3..60) return null
        if (name.contains("upcoming", true) || name.contains("our top", true) ||
            name.equals("all results", true) || name.equals("football", true)
        ) return null
        return name
    }

    private fun findMatchCard(link: Element): Element? {
        var current: Element? = link
        repeat(10) {
            val node = current ?: return null
            val text = node.text()
            if (text.contains("Our prediction", true) && fixturePattern.containsMatchIn(text) && text.length < 5_000) {
                return node
            }
            current = node.parent()
        }
        return null
    }

    private fun findTeamLogo(card: Element, team: String): String {
        val normalized = normalize(team)
        val image = card.select("img").firstOrNull { img ->
            val label = normalize(img.attr("alt").ifBlank { img.attr("title") })
            label == normalized || (label.isNotBlank() && (label.contains(normalized) || normalized.contains(label)))
        }
        return imageUrl(image)
    }

    private fun imageUrl(image: Element?): String {
        if (image == null) return ""
        val key = listOf("data-src", "data-lazy-src", "data-original", "src").firstOrNull {
            image.attr(it).isNotBlank() && !image.attr(it).startsWith("data:image")
        }
        if (key != null) return image.absUrl(key).ifBlank { image.attr(key) }
        val srcset = image.attr("srcset").substringBefore(",").trim()
        return srcset.substringBefore(" ").takeIf { it.startsWith("http") }.orEmpty()
    }

    private fun extractValue(text: String, label: String, labels: List<String>): String {
        val start = Regex("(?i)\\\\b" + Regex.escape(label) + "\\\\b\\\\s*").find(text) ?: return ""
        val end = labels.asSequence()
            .filterNot { it.equals(label, true) }
            .mapNotNull { Regex("(?i)\\\\b" + Regex.escape(it) + "\\\\b").find(text, start.range.last + 1)?.range?.first }
            .minOrNull() ?: text.length
        return text.substring(start.range.last + 1, end).trim().trim(':', '-', '•', '|').take(180)
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun parseDate(value: String): LocalDate? {
        if (value.isBlank()) return null
        return listOf("d/M/yy", "dd/MM/yy", "d/M/yyyy", "dd/MM/yyyy").firstNotNullOfOrNull { pattern ->
            runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern, Locale.UK)) }.getOrNull()
        }
    }

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    private fun String.removePrefixIgnoreCase(prefix: String): String =
        if (startsWith(prefix, true)) substring(prefix.length) else this

    private fun String.removeSuffixIgnoreCase(suffix: String): String =
        if (endsWith(suffix, true)) dropLast(suffix.length) else this

    fun encode(items: List<MatchTip>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("league", item.league)
                put("leagueLogo", item.leagueLogo)
                put("date", item.date)
                put("kickoff", item.kickoff)
                put("home", item.home)
                put("away", item.away)
                put("homeLogo", item.homeLogo)
                put("awayLogo", item.awayLogo)
                put("prediction", item.prediction)
                put("hotTip", item.hotTip)
                put("otherTips", JSONArray(item.otherTips))
                put("isToday", item.isToday)
                put("isUpcoming", item.isUpcoming)
            })
        }
        return array.toString()
    }

    fun decode(raw: String): List<MatchTip> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            MatchTip(
                id = obj.optString("id"),
                league = obj.optString("league", "Other"),
                leagueLogo = obj.optString("leagueLogo"),
                date = obj.optString("date"),
                kickoff = obj.optString("kickoff"),
                home = obj.optString("home"),
                away = obj.optString("away"),
                homeLogo = obj.optString("homeLogo"),
                awayLogo = obj.optString("awayLogo"),
                prediction = obj.optString("prediction"),
                hotTip = obj.optString("hotTip"),
                otherTips = obj.optJSONArray("otherTips")?.let { values ->
                    (0 until values.length()).map { values.optString(it) }
                } ?: emptyList(),
                isToday = obj.optBoolean("isToday"),
                isUpcoming = obj.optBoolean("isUpcoming", true)
            )
        }
    }.getOrDefault(emptyList())
}
