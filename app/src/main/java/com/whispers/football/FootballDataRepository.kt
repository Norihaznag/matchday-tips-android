package com.whispers.football

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Competition(
    val id: Int,
    val code: String,
    val name: String,
    val area: String,
    val type: String
)

data class Fixture(
    val id: Int,
    val competitionCode: String,
    val competitionName: String,
    val utcDate: String,
    val status: String,
    val matchday: Int?,
    val stage: String,
    val venue: String?,
    val homeTeamId: Int,
    val homeTeam: String,
    val awayTeamId: Int,
    val awayTeam: String,
    val homeScore: Int?,
    val awayScore: Int?
) {
    fun statusLabel(): String = when (status) {
        "FINISHED" -> "Full time"
        "IN_PLAY" -> "Live"
        "PAUSED" -> "Half time"
        "EXTRA_TIME" -> "Extra time"
        "PENALTY_SHOOTOUT" -> "Penalties"
        "POSTPONED" -> "Postponed"
        "CANCELLED" -> "Cancelled"
        "SCHEDULED", "TIMED" -> "Scheduled"
        else -> status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    }

    fun kickoffLabel(): String = runCatching {
        DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.getDefault())
            .withZone(ZoneId.systemDefault()).format(Instant.parse(utcDate))
    }.getOrDefault(utcDate)

    fun shortDate(): String = runCatching {
        DateTimeFormatter.ofPattern("d MMM yy", Locale.getDefault())
            .withZone(ZoneId.systemDefault()).format(Instant.parse(utcDate))
    }.getOrDefault("")

    fun scoreText(): String =
        if (homeScore != null && awayScore != null) "$homeScore–$awayScore" else "–"
}

data class StandingRow(
    val position: Int,
    val teamId: Int,
    val teamName: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int
)

data class FormResult(
    val result: String,
    val opponent: String,
    val score: String,
    val utcDate: String
)

data class PreviousMeeting(
    val id: Int,
    val utcDate: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int?,
    val awayScore: Int?
) {
    fun shortDate(): String = runCatching {
        DateTimeFormatter.ofPattern("d MMM yy", Locale.getDefault())
            .withZone(ZoneId.systemDefault()).format(Instant.parse(utcDate))
    }.getOrDefault("")

    fun scoreText(): String =
        if (homeScore != null && awayScore != null) "$homeScore–$awayScore" else "–"
}

data class MatchAnalysis(
    val homeForm: List<FormResult>,
    val awayForm: List<FormResult>,
    val headToHead: List<PreviousMeeting>
)

object FootballDataRepository {
    private val client = OkHttpClient.Builder()
        .callTimeout(Duration.ofSeconds(12))
        .connectTimeout(Duration.ofSeconds(6))
        .readTimeout(Duration.ofSeconds(10))
        .build()

    suspend fun getCompetitions(): Result<List<Competition>> = runCatching {
        val json = get("/api/competitions")
        val items = json.optJSONArray("competitions") ?: JSONArray()
        (0 until items.length()).mapNotNull { index ->
            val o = items.optJSONObject(index) ?: return@mapNotNull null
            val code = o.optString("code")
            if (code.isBlank()) return@mapNotNull null
            Competition(
                id = o.optInt("id"),
                code = code,
                name = o.optString("name", code),
                area = o.optJSONObject("area")?.optString("name").orEmpty(),
                type = o.optString("type", "LEAGUE")
            )
        }.sortedBy { it.name }
    }

    suspend fun getMatches(code: String, from: String, to: String): Result<List<Fixture>> = runCatching {
        val json = get(
            "/api/competitions/" + path(code) + "/matches",
            mapOf("dateFrom" to from, "dateTo" to to)
        )
        parseFixtures(json.optJSONArray("matches"))
    }

    suspend fun getStandings(code: String): Result<List<StandingRow>> = runCatching {
        val json = get("/api/competitions/" + path(code) + "/standings")
        val groups = json.optJSONArray("standings") ?: JSONArray()
        val total = (0 until groups.length())
            .mapNotNull { groups.optJSONObject(it) }
            .firstOrNull { it.optString("type") == "TOTAL" }
            ?: groups.optJSONObject(0)
        val table = total?.optJSONArray("table") ?: JSONArray()
        (0 until table.length()).mapNotNull { index ->
            val o = table.optJSONObject(index) ?: return@mapNotNull null
            val team = o.optJSONObject("team") ?: JSONObject()
            StandingRow(
                position = o.optInt("position"),
                teamId = team.optInt("id"),
                teamName = team.optString("name", "Unknown"),
                played = o.optInt("playedGames"),
                won = o.optInt("won"),
                drawn = o.optInt("draw"),
                lost = o.optInt("lost"),
                goalsFor = o.optInt("goalsFor"),
                goalsAgainst = o.optInt("goalsAgainst"),
                points = o.optInt("points")
            )
        }
    }

    suspend fun getMatchAnalysis(fixture: Fixture): Result<MatchAnalysis> = runCatching {
        val start = runCatching {
            Instant.parse(fixture.utcDate).atZone(ZoneId.of("UTC")).toLocalDate().minusMonths(3).toString()
        }.getOrDefault(java.time.LocalDate.now().minusMonths(3).toString())
        val end = java.time.LocalDate.now().plusDays(1).toString()

        val homeMatches = runCatching {
            get(
                "/api/teams/" + fixture.homeTeamId + "/matches",
                mapOf("status" to "FINISHED", "dateFrom" to start, "dateTo" to end, "limit" to "5")
            )
        }.getOrNull()

        val awayMatches = runCatching {
            get(
                "/api/teams/" + fixture.awayTeamId + "/matches",
                mapOf("status" to "FINISHED", "dateFrom" to start, "dateTo" to end, "limit" to "5")
            )
        }.getOrNull()

        val h2h = runCatching {
            get("/api/matches/" + fixture.id + "/head2head", mapOf("limit" to "10"))
        }.getOrNull()

        MatchAnalysis(
            homeForm = parseForm(homeMatches?.optJSONArray("matches"), fixture.homeTeamId),
            awayForm = parseForm(awayMatches?.optJSONArray("matches"), fixture.awayTeamId),
            headToHead = parseH2h(h2h?.optJSONArray("matches"))
        )
    }

    private suspend fun get(path: String, query: Map<String, String> = emptyMap()): JSONObject =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.DATA_API_BASE_URL.trimEnd('/')
            require(base.startsWith("https://") && !base.contains("YOUR_WORKER")) {
                "The Whispers football data connection is not configured yet."
            }
            val url = buildString {
                append(base)
                append(path)
                if (query.isNotEmpty()) {
                    append("?")
                    append(query.entries.joinToString("&") {
                        URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
                    })
                }
            }
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    throw IllegalStateException(
                        when (response.code) {
                            401, 403 -> "The football data service is not authorized. Check its API token."
                            429 -> "The football data request limit has been reached. Try again shortly."
                            404 -> "This information is not available for the selected competition."
                            else -> "Football data service returned " + response.code + ". " + body.take(100)
                        }
                    )
                }
                JSONObject(response.body?.string().orEmpty())
            }
        }

    private fun parseFixtures(array: JSONArray?): List<Fixture> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            val competition = o.optJSONObject("competition") ?: JSONObject()
            val home = o.optJSONObject("homeTeam") ?: JSONObject()
            val away = o.optJSONObject("awayTeam") ?: JSONObject()
            val score = o.optJSONObject("score")?.optJSONObject("fullTime") ?: JSONObject()
            Fixture(
                id = o.optInt("id"),
                competitionCode = competition.optString("code"),
                competitionName = competition.optString("name", "Football"),
                utcDate = o.optString("utcDate"),
                status = o.optString("status", "SCHEDULED"),
                matchday = o.optIntOrNull("matchday"),
                stage = o.optString("stage"),
                venue = o.optString("venue").takeIf { it.isNotBlank() && it != "null" },
                homeTeamId = home.optInt("id"),
                homeTeam = home.optString("name", "Home"),
                awayTeamId = away.optInt("id"),
                awayTeam = away.optString("name", "Away"),
                homeScore = score.optIntOrNull("home"),
                awayScore = score.optIntOrNull("away")
            )
        }.sortedBy { it.utcDate }
    }

    private fun parseForm(array: JSONArray?, teamId: Int): List<FormResult> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            val home = o.optJSONObject("homeTeam") ?: JSONObject()
            val away = o.optJSONObject("awayTeam") ?: JSONObject()
            val score = o.optJSONObject("score")?.optJSONObject("fullTime") ?: JSONObject()
            val homeScore = score.optIntOrNull("home") ?: return@mapNotNull null
            val awayScore = score.optIntOrNull("away") ?: return@mapNotNull null
            val isHome = home.optInt("id") == teamId
            val own = if (isHome) homeScore else awayScore
            val opponent = if (isHome) awayScore else homeScore
            val result = when {
                own > opponent -> "W"
                own < opponent -> "L"
                else -> "D"
            }
            FormResult(
                result = result,
                opponent = if (isHome) away.optString("name") else home.optString("name"),
                score = if (isHome) "$own-$opponent" else "$opponent-$own",
                utcDate = o.optString("utcDate")
            )
        }.sortedByDescending { it.utcDate }.take(5).reversed()
    }

    private fun parseH2h(array: JSONArray?): List<PreviousMeeting> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            val home = o.optJSONObject("homeTeam") ?: JSONObject()
            val away = o.optJSONObject("awayTeam") ?: JSONObject()
            val score = o.optJSONObject("score")?.optJSONObject("fullTime") ?: JSONObject()
            PreviousMeeting(
                id = o.optInt("id"),
                utcDate = o.optString("utcDate"),
                homeTeam = home.optString("shortName", home.optString("name")),
                awayTeam = away.optString("shortName", away.optString("name")),
                homeScore = score.optIntOrNull("home"),
                awayScore = score.optIntOrNull("away")
            )
        }.sortedByDescending { it.utcDate }
    }

    fun encode(competitions: List<Competition>, matches: List<Fixture>): String =
        JSONObject().apply {
            put("competitions", JSONArray().apply {
                competitions.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("code", c.code); put("name", c.name)
                        put("area", c.area); put("type", c.type)
                    })
                }
            })
            put("matches", JSONArray().apply {
                matches.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id); put("competitionCode", m.competitionCode)
                        put("competitionName", m.competitionName); put("utcDate", m.utcDate)
                        put("status", m.status); put("matchday", m.matchday ?: JSONObject.NULL)
                        put("stage", m.stage); put("venue", m.venue ?: JSONObject.NULL)
                        put("homeTeamId", m.homeTeamId); put("homeTeam", m.homeTeam)
                        put("awayTeamId", m.awayTeamId); put("awayTeam", m.awayTeam)
                        put("homeScore", m.homeScore ?: JSONObject.NULL); put("awayScore", m.awayScore ?: JSONObject.NULL)
                    })
                }
            })
        }.toString()

    fun decodeCompetitions(raw: String): List<Competition> = runCatching {
        val array = JSONObject(raw).optJSONArray("competitions") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            Competition(o.optInt("id"), o.optString("code"), o.optString("name"), o.optString("area"), o.optString("type"))
        }
    }.getOrDefault(emptyList())

    fun decodeMatches(raw: String): List<Fixture> = runCatching {
        val array = JSONObject(raw).optJSONArray("matches") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            Fixture(
                id = o.optInt("id"), competitionCode = o.optString("competitionCode"),
                competitionName = o.optString("competitionName"), utcDate = o.optString("utcDate"),
                status = o.optString("status"), matchday = o.optIntOrNull("matchday"),
                stage = o.optString("stage"), venue = o.optString("venue").takeIf { it.isNotBlank() && it != "null" },
                homeTeamId = o.optInt("homeTeamId"), homeTeam = o.optString("homeTeam"),
                awayTeamId = o.optInt("awayTeamId"), awayTeam = o.optString("awayTeam"),
                homeScore = o.optIntOrNull("homeScore"), awayScore = o.optIntOrNull("awayScore")
            )
        }
    }.getOrDefault(emptyList())

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null

    private fun path(value: String): String = URLEncoder.encode(value, "UTF-8")
}
