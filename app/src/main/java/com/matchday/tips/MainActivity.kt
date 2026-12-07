package com.matchday.tips

import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AppBackground = Color(0xFF070B0A)
private val MatchSurface = Color(0xFF101916)
private val MatchBorder = Color(0xFF1D3028)
private val TextPrimary = Color(0xFFF3F7F4)
private val TextSecondary = Color(0xFF94A39A)
private val Green = Color(0xFF55D99A)
private val GreenLight = Color(0xFF8BE8BA)
private val GreenDeep = Color(0xFF0C4935)
private val GreenDark = Color(0xFF103B2E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(7, 11, 10)
        window.navigationBarColor = AndroidColor.rgb(7, 11, 10)
        window.decorView.systemUiVisibility = 0
        val prefs = getSharedPreferences("matchday", MODE_PRIVATE)
        setContent {
            MatchdayApp(
                cachedJson = prefs.getString("cached_tips_v2", null),
                onCache = { prefs.edit().putString("cached_tips_v2", it).apply() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchdayApp(
    cachedJson: String?,
    onCache: (String) -> Unit
) {
    var matches by remember { mutableStateOf(TipsRepository.decode(cachedJson.orEmpty())) }
    var selectedLeague by remember { mutableStateOf("All") }
    var dayFilter by remember { mutableStateOf("Today") }
    var dayMenuOpen by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            val result = TipsRepository.fetch()
            if (result.isSuccess) {
                val latest = result.getOrDefault(emptyList())
                if (latest.isNotEmpty()) {
                    matches = latest
                    onCache(TipsRepository.encode(latest))
                    if (dayFilter == "Today" && latest.none { it.isToday } && latest.any { it.isUpcoming }) {
                        dayFilter = "Upcoming"
                    }
                    statusMessage = ""
                } else if (matches.isEmpty()) {
                    statusMessage = "No predictions available."
                }
            } else if (matches.isEmpty()) {
                statusMessage = "Couldn't load predictions. Check your connection."
            } else {
                statusMessage = "Offline · showing saved predictions"
            }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (matches.isNotEmpty() && matches.none { it.isToday } && matches.any { it.isUpcoming }) {
            dayFilter = "Upcoming"
        }
        refresh()
    }

    val leagues = remember(matches) {
        listOf("All") + matches.map { it.league.trim() }
            .filter { it.isNotBlank() && !it.equals("Football", true) }
            .distinct()
    }

    LaunchedEffect(leagues) {
        if (selectedLeague !in leagues) selectedLeague = "All"
    }

    val visibleMatches = remember(matches, selectedLeague, dayFilter) {
        matches.asSequence()
            .filter { item ->
                val inDay = if (dayFilter == "Today") item.isToday else item.isUpcoming && !item.isToday
                val inLeague = selectedLeague == "All" || item.league.equals(selectedLeague, true)
                inDay && inLeague
            }
            .sortedWith(compareBy<MatchTip> { it.kickoff.ifBlank { "99:99" } }.thenBy { it.home })
            .toList()
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Green,
            onPrimary = AppBackground,
            background = AppBackground,
            onBackground = TextPrimary,
            surface = MatchSurface,
            onSurface = TextPrimary,
            secondary = TextSecondary
        )
    ) {
        Scaffold(
            containerColor = AppBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            Column(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(start = 19.dp, end = 19.dp, top = 15.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    items(leagues, key = { it }) { league ->
                        LeagueFilter(
                            league = league,
                            selected = selectedLeague == league,
                            onClick = { selectedLeague = league }
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 22.dp, end = 20.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Predictions",
                            color = TextPrimary,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.6).sp
                        )
                        Text(
                            SimpleDateFormat("EEE, d MMM", Locale.UK).format(Date()),
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }

                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(30.dp))
                                .background(Color(0xFF111A16))
                                .clickable { dayMenuOpen = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Green))
                            Spacer(Modifier.width(8.dp))
                            Text(dayFilter, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("⌄", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 5.dp))
                        }
                        DropdownMenu(
                            expanded = dayMenuOpen,
                            onDismissRequest = { dayMenuOpen = false },
                            containerColor = MatchSurface
                        ) {
                            DropdownMenuItem(
                                text = { Text("Today", color = TextPrimary) },
                                onClick = { dayFilter = "Today"; dayMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Upcoming", color = TextPrimary) },
                                onClick = { dayFilter = "Upcoming"; dayMenuOpen = false }
                            )
                        }
                    }
                }

                if (refreshing && matches.isEmpty()) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                        color = Green,
                        trackColor = MatchSurface
                    )
                }

                if (visibleMatches.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    matches.isEmpty() -> "No predictions available"
                                    selectedLeague != "All" -> "No picks in this league"
                                    else -> "No matches for this day"
                                },
                                color = TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            if (statusMessage.isNotBlank()) {
                                Text(
                                    statusMessage,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            if (matches.isEmpty()) {
                                TextButton(onClick = { refresh() }) {
                                    Text("Try again", color = Green)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 5.dp, bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(visibleMatches, key = { it.id }, contentType = { "match" }) { item ->
                            MatchPrediction(
                                item = item,
                                onRefresh = { refresh() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeagueFilter(
    league: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val mark = leagueMark(league)
    Column(
        Modifier.widthIn(min = 54.dp).clickable(onClick = onClick).padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(48.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFF103C2C) else Color(0xFF101718))
                .border(
                    width = if (selected) 1.4.dp else 1.dp,
                    color = if (selected) Green else Color(0xFF1B2925),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                mark,
                color = if (selected) GreenLight else Color(0xFFB8C5BD),
                fontSize = if (mark.length > 2) 11.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            league,
            color = if (selected) TextPrimary else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.width(if (selected) 24.dp else 0.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(Green)
        )
    }
}

private fun leagueMark(league: String): String {
    val value = league.lowercase(Locale.ROOT)
    return when {
        value == "all" -> "ALL"
        "premier" in value -> "PL"
        "serie a" in value -> "SA"
        "la liga" in value || "primera" in value -> "LL"
        "bundesliga" in value -> "BL"
        "ligue 1" in value -> "L1"
        "champions" in value -> "UCL"
        "europa" in value -> "UEL"
        "conference" in value -> "UECL"
        "fa cup" in value -> "FAC"
        "efl" in value || "league cup" in value -> "EFL"
        "national league" in value -> "NL"
        else -> league.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase()
            .ifBlank { "•" }
    }
}

@Composable
private fun MatchPrediction(item: MatchTip, onRefresh: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF111D18), Color(0xFF0D1512), Color(0xFF101817))
                )
            )
            .border(1.dp, MatchBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.league.takeUnless { it.isBlank() || it.equals("Football", true) } ?: "Other",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                item.kickoff,
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamDisplay(
                name = item.home,
                logo = item.homeLogo,
                modifier = Modifier.weight(1f)
            )
            Text(
                "vs",
                color = Color(0xFF829188),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            TeamDisplay(
                name = item.away,
                logo = item.awayLogo,
                modifier = Modifier.weight(1f)
            )
        }

        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(GreenDeep, Color(0xFF105441), GreenDark)
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                cleanPrediction(item.prediction),
                color = Color(0xFFF4FFF8),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TeamDisplay(
    name: String,
    logo: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TeamCrest(name, logo, 76.dp)
        Spacer(Modifier.height(7.dp))
        Text(
            name,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TeamCrest(name: String, url: String, size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            Text(
                name.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase(),
                color = GreenLight,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = "$name crest",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

private fun cleanPrediction(value: String): String =
    value.replace("🔥", "").replace("✨", "").replace(Regex("\\s+"), " ").trim()
