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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GpsFixed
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

private val AppBackground = Color(0xFF070A09)
private val CardBackground = Color(0xFF101713)
private val CardBorder = Color(0xFF1E3027)
private val PrimaryText = Color(0xFFF4F7F4)
private val SecondaryText = Color(0xFF99A69E)
private val AccentGreen = Color(0xFF55D99A)
private val AccentMint = Color(0xFF9AF0C2)
private val PredictionStart = Color(0xFF0D6044)
private val PredictionEnd = Color(0xFF0D4938)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(7, 10, 9)
        window.navigationBarColor = AndroidColor.rgb(7, 10, 9)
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
private fun MatchdayApp(cachedJson: String?, onCache: (String) -> Unit) {
    var matches by remember { mutableStateOf(TipsRepository.decode(cachedJson.orEmpty())) }
    var selectedLeague by remember { mutableStateOf("All") }
    var dayFilter by remember { mutableStateOf("Today") }
    var dayMenuOpen by remember { mutableStateOf(false) }
    var moreLeaguesOpen by remember { mutableStateOf(false) }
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

    LaunchedEffect(Unit) { refresh() }

    val leagueOptions = remember(matches) {
        matches.asSequence()
            .filter { it.league.isNotBlank() && !it.league.equals("Other", true) && !it.league.equals("Football", true) }
            .groupBy { it.league.trim() }
            .map { (name, tips) -> LeagueOption(name, tips.firstOrNull { it.leagueLogo.isNotBlank() }?.leagueLogo.orEmpty()) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }
    LaunchedEffect(leagueOptions) {
        if (selectedLeague != "All" && leagueOptions.none { it.name == selectedLeague }) selectedLeague = "All"
    }

    val filtered = remember(matches, selectedLeague, dayFilter) {
        matches.asSequence()
            .filter { tip ->
                val dayMatch = if (dayFilter == "Today") tip.isToday else tip.isUpcoming && !tip.isToday
                val leagueMatch = selectedLeague == "All" || tip.league.equals(selectedLeague, true)
                dayMatch && leagueMatch
            }
            .sortedWith(compareBy<MatchTip> { it.kickoff.ifBlank { "99:99" } }.thenBy { it.home })
            .toList()
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = AccentGreen, onPrimary = AppBackground,
        background = AppBackground, onBackground = PrimaryText,
        surface = CardBackground, onSurface = PrimaryText,
        secondary = SecondaryText
    )) {
        Scaffold(
            containerColor = AppBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).statusBarsPadding().navigationBarsPadding()
            ) {
                // League strip: All + real competition marks, with overflow in the plus menu.
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 13.dp, bottom = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "all_leagues") {
                        AllLeaguePill(selected = selectedLeague == "All") { selectedLeague = "All" }
                    }
                    items(leagueOptions.take(5), key = { it.name }) { league ->
                        LeagueMark(
                            league = league,
                            selected = selectedLeague == league.name,
                            onClick = { selectedLeague = league.name }
                        )
                    }
                    if (leagueOptions.size > 5) {
                        item(key = "more_leagues") {
                            Box {
                                Box(
                                    Modifier.size(47.dp).clip(CircleShape)
                                        .background(Color(0xFF111A15))
                                        .border(1.dp, Color(0xFF26352D), CircleShape)
                                        .clickable { moreLeaguesOpen = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "More leagues", tint = PrimaryText, modifier = Modifier.size(22.dp))
                                }
                                DropdownMenu(
                                    expanded = moreLeaguesOpen,
                                    onDismissRequest = { moreLeaguesOpen = false },
                                    containerColor = CardBackground
                                ) {
                                    leagueOptions.drop(5).forEach { league ->
                                        DropdownMenuItem(
                                            text = { Text(league.name, color = PrimaryText) },
                                            onClick = { selectedLeague = league.name; moreLeaguesOpen = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact title and simple date selector, just like the approved visual.
                Row(
                    Modifier.fillMaxWidth().padding(start = 21.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Predictions",
                            color = PrimaryText,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.7).sp
                        )
                        Text(
                            SimpleDateFormat("EEE, d MMM", Locale.UK).format(Date()),
                            color = SecondaryText,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(30.dp))
                                .background(Color(0xFF111A15))
                                .clickable { dayMenuOpen = true }
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(AccentGreen))
                            Spacer(Modifier.width(8.dp))
                            Text(dayFilter, color = PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("⌄", color = SecondaryText, fontSize = 15.sp, modifier = Modifier.padding(start = 5.dp))
                        }
                        DropdownMenu(
                            expanded = dayMenuOpen,
                            onDismissRequest = { dayMenuOpen = false },
                            containerColor = CardBackground
                        ) {
                            DropdownMenuItem(
                                text = { Text("Today", color = PrimaryText) },
                                onClick = { dayFilter = "Today"; dayMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Upcoming", color = PrimaryText) },
                                onClick = { dayFilter = "Upcoming"; dayMenuOpen = false }
                            )
                        }
                    }
                }

                if (refreshing && matches.isEmpty()) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                        color = AccentGreen,
                        trackColor = CardBackground
                    )
                }

                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(26.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    matches.isEmpty() -> "No predictions available"
                                    selectedLeague != "All" -> "No picks in this league"
                                    else -> "No matches for this day"
                                },
                                color = PrimaryText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            if (statusMessage.isNotBlank()) {
                                Text(statusMessage, color = SecondaryText, fontSize = 13.sp,
                                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                            }
                            if (matches.isEmpty()) TextButton(onClick = { refresh() }) { Text("Try again", color = AccentGreen) }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 5.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }, contentType = { "match" }) { tip ->
                            MatchPrediction(tip)
                        }
                    }
                }
            }
        }
    }
}

private data class LeagueOption(val name: String, val logo: String)

@Composable
private fun AllLeaguePill(selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(72.dp).height(47.dp).clip(RoundedCornerShape(24.dp))
            .background(if (selected) Brush.horizontalGradient(listOf(Color(0xFF087A4C), Color(0xFF11A77C))) else Brush.horizontalGradient(listOf(Color(0xFF111A15), Color(0xFF111A15))))
            .border(1.dp, if (selected) AccentGreen else Color(0xFF26352D), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text("All", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LeagueMark(league: LeagueOption, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(47.dp).clip(CircleShape)
            .background(if (selected) Color(0xFF123C2C) else Color(0xFF111A15))
            .border(1.dp, if (selected) AccentGreen else Color(0xFF26352D), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (league.logo.isNotBlank()) {
            AsyncImage(
                model = league.logo,
                contentDescription = league.name,
                modifier = Modifier.fillMaxSize().padding(7.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(
                leagueAbbreviation(league.name),
                color = if (selected) AccentMint else Color(0xFFBBC7BF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun leagueAbbreviation(value: String): String = when {
    value.contains("Premier", true) -> "PL"
    value.contains("Serie A", true) -> "SA"
    value.contains("La Liga", true) -> "LL"
    value.contains("Bundesliga", true) -> "BL"
    value.contains("Ligue 1", true) -> "L1"
    value.contains("Champions", true) -> "UCL"
    value.contains("Europa", true) -> "UEL"
    value.contains("Conference", true) -> "UECL"
    value.contains("FA Cup", true) -> "FAC"
    else -> value.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase()
}

@Composable
private fun MatchPrediction(item: MatchTip) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(21.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF111C16), Color(0xFF0D1411), Color(0xFF101713))))
            .border(1.dp, CardBorder, RoundedCornerShape(21.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.leagueLogo.isNotBlank()) {
                AsyncImage(
                    model = item.leagueLogo,
                    contentDescription = item.league,
                    modifier = Modifier.size(22.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                item.league.takeUnless { it.isBlank() || it.equals("Other", true) || it.equals("Football", true) }.orEmpty(),
                color = SecondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Default.AccessTime, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(item.kickoff, color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamDisplay(item.home, item.homeLogo, Modifier.weight(1f))
            Text("VS", color = Color(0xFF87958C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 7.dp))
            TeamDisplay(item.away, item.awayLogo, Modifier.weight(1f))
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 51.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.horizontalGradient(listOf(PredictionStart, PredictionEnd)))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.GpsFixed, contentDescription = null, tint = AccentMint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                cleanPrediction(item.prediction),
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFB6D9C7), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TeamDisplay(name: String, logo: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamCrest(name, logo, 78.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = PrimaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 17.sp,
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
                color = AccentMint, fontSize = 19.sp, fontWeight = FontWeight.Bold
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
