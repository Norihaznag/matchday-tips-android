package com.matchday.tips

import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AppBackground = Color(0xFF080812)
private val PrimaryText = Color(0xFFF7F5FC)
private val SecondaryText = Color(0xFFA5A0B8)
private val Purple = Color(0xFFB46BFF)
private val DividerColor = Color(0xFF292439)
private val AccentGradient = Brush.horizontalGradient(listOf(Color(0xFF742AE0), Color(0xFF9C45D9)))
private val PredictionGradient = Brush.horizontalGradient(listOf(Color(0xFF351A68), Color(0xFF51217C), Color(0xFF3E2B8D)))
private val Inter = FontFamily(
    Font(R.font.inter_variable, FontWeight.Normal),
    Font(R.font.inter_variable, FontWeight.Medium),
    Font(R.font.inter_variable, FontWeight.SemiBold),
    Font(R.font.inter_variable, FontWeight.Bold),
    Font(R.font.inter_variable, FontWeight.ExtraBold)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(8, 8, 18)
        window.navigationBarColor = AndroidColor.rgb(8, 8, 18)
        window.decorView.systemUiVisibility = 0
        val prefs = getSharedPreferences("matchday", MODE_PRIVATE)
        setContent {
            MatchdayApp(
                cachedJson = prefs.getString("cached_tips_v3", null),
                lastFetchMs = prefs.getLong("last_fetch_v3", 0L),
                onCache = { json, fetchedAt ->
                    prefs.edit()
                        .putString("cached_tips_v3", json)
                        .putLong("last_fetch_v3", fetchedAt)
                        .apply()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchdayApp(
    cachedJson: String?,
    lastFetchMs: Long,
    onCache: (String, Long) -> Unit
) {
    var matches by remember { mutableStateOf(TipsRepository.decode(cachedJson.orEmpty())) }
    var selectedLeague by remember { mutableStateOf("All") }
    var dayFilter by remember { mutableStateOf("Today") }
    var dayMenuOpen by remember { mutableStateOf(false) }
    var selectedMatch by remember { mutableStateOf<MatchTip?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastUpdated by remember { mutableLongStateOf(lastFetchMs) }
    var statusMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun refresh(force: Boolean = false) {
        if (isRefreshing) return
        val now = System.currentTimeMillis()
        if (!force && matches.isNotEmpty() && now - lastUpdated < 10 * 60 * 1000L) return
        scope.launch {
            isRefreshing = true
            val result = TipsRepository.fetch()
            if (result.isSuccess) {
                val fresh = result.getOrDefault(emptyList())
                if (fresh.isNotEmpty()) {
                    matches = fresh
                    lastUpdated = System.currentTimeMillis()
                    onCache(TipsRepository.encode(fresh), lastUpdated)
                    statusMessage = ""
                } else if (matches.isEmpty()) {
                    statusMessage = "No predictions are available right now."
                }
            } else if (matches.isEmpty()) {
                statusMessage = "Couldn't connect. Check your connection and try again."
            } else {
                statusMessage = "Offline · showing saved predictions"
            }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (matches.isEmpty() || System.currentTimeMillis() - lastUpdated >= 10 * 60 * 1000L) {
            refresh(force = matches.isEmpty())
        }
    }

    val leagues = remember(matches) {
        matches.asSequence()
            .filter { it.league.isNotBlank() && !it.league.equals("Other", true) && !it.league.equals("Football", true) }
            .distinctBy { it.league.trim().lowercase(Locale.ROOT) }
            .map { LeagueOption(it.league.trim(), it.leagueLogo) }
            .toList()
    }

    LaunchedEffect(leagues) {
        if (selectedLeague != "All" && leagues.none { it.name.equals(selectedLeague, true) }) {
            selectedLeague = "All"
        }
    }

    val visibleMatches = remember(matches, selectedLeague, dayFilter) {
        matches.asSequence()
            .filter { match ->
                val dayMatches = if (dayFilter == "Today") match.isToday else match.isUpcoming && !match.isToday
                val leagueMatches = selectedLeague == "All" || match.league.equals(selectedLeague, true)
                dayMatches && leagueMatches
            }
            .sortedWith(compareBy<MatchTip> { it.kickoff.ifBlank { "99:99" } }.thenBy { it.home })
            .toList()
    }

    val detail = selectedMatch
    if (detail != null) {
        MatchDetailScreen(detail) { selectedMatch = null }
        return
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            onPrimary = AppBackground,
            background = AppBackground,
            onBackground = PrimaryText,
            surface = AppBackground,
            onSurface = PrimaryText,
            secondary = SecondaryText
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
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "all") {
                        LeagueFilter("All", "", selectedLeague == "All") { selectedLeague = "All" }
                    }
                    items(leagues, key = { it.name }) { league ->
                        LeagueFilter(league.name, league.logoUrl, selectedLeague.equals(league.name, true)) {
                            selectedLeague = league.name
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 22.dp, end = 20.dp, top = 8.dp, bottom = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Today's predictions",
                            color = PrimaryText,
                            fontFamily = Inter,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.9).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            SimpleDateFormat("EEEE, d MMMM", Locale.UK).format(Date()),
                            color = SecondaryText,
                            fontFamily = Inter,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFF171326))
                                .clickable { dayMenuOpen = true }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(dayFilter, color = PrimaryText, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("⌄", color = SecondaryText, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                        }
                        DropdownMenu(
                            expanded = dayMenuOpen,
                            onDismissRequest = { dayMenuOpen = false },
                            containerColor = Color(0xFF171326)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Today", color = PrimaryText, fontFamily = Inter) },
                                onClick = { dayFilter = "Today"; dayMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Upcoming", color = PrimaryText, fontFamily = Inter) },
                                onClick = { dayFilter = "Upcoming"; dayMenuOpen = false }
                            )
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Box(
                        Modifier.size(38.dp).clip(CircleShape)
                            .clickable(enabled = !isRefreshing) { refresh(force = true) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Purple, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh predictions", tint = SecondaryText, modifier = Modifier.size(21.dp))
                        }
                    }
                }

                if (visibleMatches.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    matches.isEmpty() -> "Predictions unavailable"
                                    selectedLeague != "All" -> "No picks in this league"
                                    else -> "No matches for this day"
                                },
                                color = PrimaryText,
                                fontFamily = Inter,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            if (statusMessage.isNotBlank()) {
                                Text(statusMessage, color = SecondaryText, fontFamily = Inter, fontSize = 13.sp,
                                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                            }
                            if (matches.isEmpty()) TextButton(onClick = { refresh(force = true) }) {
                                Text("Try again", color = Purple, fontFamily = Inter)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 1.dp, bottom = 22.dp)
                    ) {
                        items(visibleMatches, key = { it.id }, contentType = { "match" }) { match ->
                            MatchEditorialRow(match) { selectedMatch = match }
                        }
                    }
                }
            }
        }
    }
}

private data class LeagueOption(val name: String, val logoUrl: String)

private fun leagueLogoFallback(name: String, sourceUrl: String): String {
    if (sourceUrl.isNotBlank()) return sourceUrl
    val value = name.lowercase(Locale.ROOT)
    return when {
        "champions league" in value -> "https://crests.football-data.org/CL.png"
        "europa league" in value -> "https://crests.football-data.org/EL.png"
        "conference league" in value -> "https://crests.football-data.org/UCL.png"
        "fa cup" in value -> "https://crests.football-data.org/FAC.png"
        "efl cup" in value || "league cup" in value -> "https://crests.football-data.org/FLC.png"
        "eredivisie" in value -> "https://crests.football-data.org/ED.png"
        "primeira liga" in value -> "https://crests.football-data.org/PPL.png"
        "championship" in value -> "https://crests.football-data.org/ELC.png"
        else -> ""
    }
}

@Composable
private fun LeagueFilter(name: String, logoUrl: String, selected: Boolean, onClick: () -> Unit) {
    val drawable = leagueDrawable(name)
    val resolvedLogoUrl = leagueLogoFallback(name, logoUrl)
    Column(
        Modifier.widthIn(min = 52.dp, max = 100.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) Color(0xFF24143D) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            name == "All" -> Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .then(if (selected) Modifier.background(AccentGradient) else Modifier.background(Color(0xFF191627))),
                contentAlignment = Alignment.Center
            ) {
                Text("All", color = Color.White, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            drawable != 0 -> Image(painterResource(drawable), name, Modifier.size(42.dp), contentScale = ContentScale.Fit)
            resolvedLogoUrl.isNotBlank() -> CachedNetworkLogo(resolvedLogoUrl, name, 42.dp)
            else -> Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) {
                Text(name.take(12), color = if (selected) Purple else SecondaryText, fontFamily = Inter,
                    fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(name, color = if (selected) PrimaryText else SecondaryText, fontFamily = Inter,
            fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Box(Modifier.width(if (selected) 22.dp else 0.dp).height(2.dp).clip(CircleShape).background(AccentGradient))
    }
}

private fun leagueDrawable(league: String): Int {
    val name = league.lowercase(Locale.ROOT)
    return when {
        "premier league" in name -> R.drawable.league_premier_league
        "la liga" in name || "laliga" in name -> R.drawable.league_la_liga
        "bundesliga" in name -> R.drawable.league_bundesliga
        "serie a" in name -> R.drawable.league_serie_a
        "ligue 1" in name -> R.drawable.league_ligue_1
        "major league soccer" in name || name == "mls" -> R.drawable.league_mls
        "liga mx" in name -> R.drawable.league_liga_mx
        "nwsl" in name -> R.drawable.league_nwsl
        else -> 0
    }
}

@Composable
private fun MatchEditorialRow(match: MatchTip, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 13.dp, bottom = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val leagueRes = leagueDrawable(match.league)
            val leagueUrl = leagueLogoFallback(match.league, match.leagueLogo)
            when {
                leagueRes != 0 -> Image(painterResource(leagueRes), match.league, Modifier.size(25.dp), contentScale = ContentScale.Fit)
                leagueUrl.isNotBlank() -> CachedNetworkLogo(leagueUrl, match.league, 25.dp)
            }
            if (match.league.isNotBlank() && !match.league.equals("Other", true) && !match.league.equals("Football", true)) {
                Text(match.league, color = SecondaryText, fontFamily = Inter, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 7.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Spacer(Modifier.weight(1f))
            }
            ClockGlyph()
            Spacer(Modifier.width(6.dp))
            Text(match.kickoff, color = SecondaryText, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }

        Row(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamColumn(match.home, match.homeLogo, Modifier.weight(1f))
            Text("VS", color = Color(0xFF87829F), fontFamily = Inter, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
            TeamColumn(match.away, match.awayLogo, Modifier.weight(1f))
        }

        PredictionPill(match.prediction)
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = DividerColor, thickness = 0.7.dp)
    }
}

@Composable
private fun TeamColumn(name: String, logoUrl: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (logoUrl.isNotBlank()) CachedNetworkLogo(logoUrl, "$name crest", 78.dp)
        Spacer(Modifier.height(5.dp))
        Text(name, color = PrimaryText, fontFamily = Inter, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PredictionPill(value: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(PredictionGradient)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TargetGlyph()
        Spacer(Modifier.width(11.dp))
        Text(cleanPrediction(value), color = Color.White, fontFamily = Inter, fontSize = 17.sp,
            fontWeight = FontWeight.Bold, lineHeight = 21.sp, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFE9D7FF), modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun ClockGlyph() {
    Canvas(Modifier.size(16.dp)) {
        val r = size.minDimension * 0.39f
        drawCircle(SecondaryText, r, style = Stroke(width = 1.35.dp.toPx()))
        drawLine(SecondaryText, androidx.compose.ui.geometry.Offset(center.x, center.y),
            androidx.compose.ui.geometry.Offset(center.x, center.y - r * 0.58f), strokeWidth = 1.35.dp.toPx())
        drawLine(SecondaryText, androidx.compose.ui.geometry.Offset(center.x, center.y),
            androidx.compose.ui.geometry.Offset(center.x + r * 0.52f, center.y + r * 0.22f), strokeWidth = 1.35.dp.toPx())
    }
}

@Composable
private fun TargetGlyph() {
    Canvas(Modifier.size(24.dp)) {
        val r = size.minDimension * 0.37f
        drawCircle(Color(0xFFD9B7FF), r, style = Stroke(width = 1.8.dp.toPx()))
        drawCircle(Color(0xFFD9B7FF), r * 0.48f, style = Stroke(width = 1.5.dp.toPx()))
        drawLine(Color(0xFFD9B7FF),
            androidx.compose.ui.geometry.Offset(center.x + r * 0.12f, center.y - r * 0.12f),
            androidx.compose.ui.geometry.Offset(size.width - 1.dp.toPx(), 1.dp.toPx()),
            strokeWidth = 1.7.dp.toPx())
    }
}

@Composable
private fun CachedNetworkLogo(url: String, description: String, size: Dp) {
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context).data(url)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    AsyncImage(model = request, contentDescription = description,
        modifier = Modifier.size(size), contentScale = ContentScale.Fit)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchDetailScreen(match: MatchTip, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Purple, background = AppBackground, surface = AppBackground,
        onBackground = PrimaryText, onSurface = PrimaryText, secondary = SecondaryText
    )) {
        Scaffold(containerColor = AppBackground, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = PrimaryText)
                    }
                    Text("Match details", color = PrimaryText, fontFamily = Inter, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 15.dp, bottom = 28.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val local = leagueDrawable(match.league)
                            if (local != 0) Image(painterResource(local), match.league, Modifier.size(25.dp))
                            else if (leagueLogoFallback(match.league, match.leagueLogo).isNotBlank()) CachedNetworkLogo(leagueLogoFallback(match.league, match.leagueLogo), match.league, 25.dp)
                            Text(match.league, color = SecondaryText, fontFamily = Inter, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
                            ClockGlyph()
                            Spacer(Modifier.width(6.dp))
                            Text(match.kickoff, color = SecondaryText, fontFamily = Inter, fontSize = 13.sp)
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            TeamColumn(match.home, match.homeLogo, Modifier.weight(1f))
                            Text("VS", color = SecondaryText, fontFamily = Inter, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 7.dp))
                            TeamColumn(match.away, match.awayLogo, Modifier.weight(1f))
                        }
                    }
                    item {
                        Text("PREDICTION", color = SecondaryText, fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                        Text(cleanPrediction(match.prediction), color = Purple, fontFamily = Inter, fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp, modifier = Modifier.padding(top = 8.dp, bottom = 25.dp))
                        HorizontalDivider(color = DividerColor)
                    }
                    if (match.hotTip.isNotBlank() && match.hotTip != match.prediction) {
                        item {
                            Text("HOT TIP", color = SecondaryText, fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp, modifier = Modifier.padding(top = 22.dp))
                            Text(match.hotTip, color = PrimaryText, fontFamily = Inter, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                                lineHeight = 24.sp, modifier = Modifier.padding(top = 7.dp, bottom = 19.dp))
                            HorizontalDivider(color = DividerColor)
                        }
                    }
                    if (match.otherTips.isNotEmpty()) {
                        item {
                            Text("OTHER MARKETS", color = SecondaryText, fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
                        }
                        items(match.otherTips) { market ->
                            Text(market, color = PrimaryText, fontFamily = Inter, fontSize = 15.sp, lineHeight = 21.sp,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                            HorizontalDivider(color = DividerColor)
                        }
                    }
                    item {
                        Text("Source: Football Whispers", color = SecondaryText, fontFamily = Inter, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 22.dp))
                    }
                }
            }
        }
    }
}

private fun cleanPrediction(value: String): String =
    value.replace("🔥", "").replace("✨", "").replace(Regex("\\s+"), " ").trim()
