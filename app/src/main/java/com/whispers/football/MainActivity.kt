package com.whispers.football

import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private val Paper = Color(0xFFF5F4F0)
private val Ink = Color(0xFF17202C)
private val Muted = Color(0xFF78818D)
private val Line = Color(0xFFE2E2DD)
private val Blue = Color(0xFF315AE8)
private val BluePale = Color(0xFFE7EDFF)
private val Green = Color(0xFF248568)
private val Red = Color(0xFFBE5656)
private val Inter = FontFamily(
    Font(R.font.inter_variable, FontWeight.Normal),
    Font(R.font.inter_variable, FontWeight.Medium),
    Font(R.font.inter_variable, FontWeight.SemiBold),
    Font(R.font.inter_variable, FontWeight.Bold),
    Font(R.font.inter_variable, FontWeight.ExtraBold)
)

class MainActivity : ComponentActivity() {
    private val adsReady = mutableStateOf(false)
    private var adsStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(245, 244, 240)
        window.navigationBarColor = AndroidColor.rgb(245, 244, 240)
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val prefs = getSharedPreferences("whispers", MODE_PRIVATE)
        setContent {
            WhispersApp(
                cached = prefs.getString("football_cache", null),
                onCache = { prefs.edit().putString("football_cache", it).apply() },
                adsReady = adsReady.value,
                onPrivacyOptions = { showPrivacyOptions() }
            )
        }
        requestConsent()
    }

    private fun requestConsent() {
        val info = com.google.android.ump.UserMessagingPlatform.getConsentInformation(this)
        val parameters = com.google.android.ump.ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(
            this,
            parameters,
            {
                com.google.android.ump.UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    if (info.canRequestAds()) initializeAdsOnce()
                }
            },
            {
                if (info.canRequestAds()) initializeAdsOnce()
            }
        )
    }

    private fun initializeAdsOnce() {
        if (adsStarted) return
        adsStarted = true
        com.google.android.gms.ads.MobileAds.initialize(this) {
            runOnUiThread { adsReady.value = true }
        }
    }

    private fun showPrivacyOptions() {
        com.google.android.ump.UserMessagingPlatform.showPrivacyOptionsForm(this) { }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhispersApp(
    cached: String?,
    onCache: (String) -> Unit,
    adsReady: Boolean,
    onPrivacyOptions: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var competitions by remember { mutableStateOf(FootballDataRepository.decodeCompetitions(cached.orEmpty())) }
    var selectedCode by remember { mutableStateOf(competitions.firstOrNull()?.code.orEmpty()) }
    var matches by remember { mutableStateOf(FootballDataRepository.decodeMatches(cached.orEmpty())) }
    var standings by remember { mutableStateOf(emptyList<StandingRow>()) }
    var activeTab by remember { mutableStateOf("Matches") }
    var selectedMatch by remember { mutableStateOf<Fixture?>(null) }
    var analysis by remember { mutableStateOf<MatchAnalysis?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var settingsOpen by remember { mutableStateOf(false) }
    var lastUpdated by remember { mutableStateOf("") }

    fun loadMatches(code: String) {
        if (loading || code.isBlank()) return
        scope.launch {
            loading = true
            error = ""
            val from = LocalDate.now().minusDays(10).toString()
            val to = LocalDate.now().plusDays(14).toString()
            FootballDataRepository.getMatches(code, from, to)
                .onSuccess {
                    matches = it
                    lastUpdated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                    onCache(FootballDataRepository.encode(competitions, it))
                }
                .onFailure {
                    error = if (matches.isEmpty()) it.message ?: "Could not load matches."
                    else "Offline · showing saved football data"
                }
            loading = false
        }
    }

    fun loadStandings(code: String) {
        if (loading || code.isBlank()) return
        scope.launch {
            loading = true
            error = ""
            FootballDataRepository.getStandings(code)
                .onSuccess { standings = it }
                .onFailure { error = it.message ?: "No table available for this competition." }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        var codeToLoad = selectedCode
        if (competitions.isEmpty()) {
            loading = true
            FootballDataRepository.getCompetitions().onSuccess {
                competitions = it
                val preferred = it.firstOrNull { c -> c.code == "PL" } ?: it.firstOrNull()
                codeToLoad = preferred?.code.orEmpty()
                selectedCode = codeToLoad
            }.onFailure {
                error = it.message ?: "Football data connection is not configured."
            }
            loading = false
        }
        if (codeToLoad.isNotBlank()) loadMatches(codeToLoad)
    }

    LaunchedEffect(activeTab, selectedCode) {
        if (activeTab == "Tables" && selectedCode.isNotBlank()) loadStandings(selectedCode)
    }

    LaunchedEffect(selectedMatch?.id) {
        val match = selectedMatch ?: return@LaunchedEffect
        analysis = null
        loading = true
        FootballDataRepository.getMatchAnalysis(match).onSuccess {
            analysis = it
        }.onFailure {
            error = it.message ?: "Match analysis unavailable."
        }
        loading = false
    }

    BackHandler(enabled = selectedMatch != null) {
        selectedMatch = null
        analysis = null
    }

    val currentCompetition = competitions.firstOrNull { it.code == selectedCode }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue, onPrimary = Color.White,
            background = Paper, onBackground = Ink,
            surface = Paper, onSurface = Ink, secondary = Muted
        ),
        typography = Typography(
            bodyLarge = androidx.compose.ui.text.TextStyle(fontFamily = Inter),
            bodyMedium = androidx.compose.ui.text.TextStyle(fontFamily = Inter),
            titleLarge = androidx.compose.ui.text.TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold)
        )
    ) {
        if (selectedMatch != null) {
            MatchDetailScreen(
                match = selectedMatch!!,
                analysis = analysis,
                loading = loading,
                onBack = { selectedMatch = null; analysis = null }
            )
        } else {
            Scaffold(
                containerColor = Paper,
                bottomBar = { if (adsReady) WhispersBannerAd() },
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).statusBarsPadding().navigationBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 10.dp, bottom = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Whispers", color = Ink, fontFamily = Inter, fontSize = 27.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                            Text("FOOTBALL, IN CONTEXT", color = Muted, fontFamily = Inter, fontSize = 9.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                        }
                        IconButton(onClick = { settingsOpen = true }) {
                            Icon(Icons.Default.Settings, "Privacy and settings", tint = Muted)
                        }
                        IconButton(onClick = {
                            if (selectedCode.isNotBlank()) {
                                if (activeTab == "Matches") loadMatches(selectedCode) else loadStandings(selectedCode)
                            }
                        }, enabled = !loading) {
                            if (loading) CircularProgressIndicator(Modifier.size(19.dp), color = Blue, strokeWidth = 2.dp)
                            else Icon(Icons.Default.Refresh, "Refresh", tint = Ink)
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            if (activeTab == "Matches") "Matches" else "Standings",
                            color = Ink, fontFamily = Inter, fontSize = 29.sp,
                            fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(SimpleDateFormat("EEE, d MMM", Locale.UK).format(Date()),
                            color = Muted, fontFamily = Inter, fontSize = 12.sp, modifier = Modifier.padding(bottom = 5.dp))
                    }

                    LazyRow(
                        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 13.dp, bottom = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(15.dp)
                    ) {
                        items(competitions, key = { it.code }) { competition ->
                            CompetitionChip(
                                competition = competition,
                                selected = competition.code == selectedCode,
                                onClick = {
                                    if (selectedCode != competition.code) {
                                        selectedCode = competition.code
                                        if (activeTab == "Matches") loadMatches(competition.code)
                                        else loadStandings(competition.code)
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("Matches", "Tables").forEach { tab ->
                            Column(
                                Modifier.clickable { activeTab = tab }.padding(bottom = 5.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(tab, color = if (activeTab == tab) Ink else Muted,
                                    fontFamily = Inter, fontSize = 14.sp,
                                    fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium)
                                Spacer(Modifier.height(7.dp))
                                Box(Modifier.width(if (activeTab == tab) 23.dp else 0.dp)
                                    .height(2.dp).background(Blue, CircleShape))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (lastUpdated.isNotBlank()) {
                            Text("Updated $lastUpdated", color = Muted, fontFamily = Inter, fontSize = 10.sp)
                        }
                    }

                    if (error.isNotBlank()) {
                        Text(error, color = Muted, fontFamily = Inter, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 7.dp))
                    }

                    when (activeTab) {
                        "Tables" -> {
                            if (standings.isEmpty()) {
                                EmptyState(
                                    "Standings unavailable",
                                    if (currentCompetition?.type == "CUP") "This cup competition does not publish a league table."
                                    else "Choose a competition with an available table."
                                )
                            } else StandingsList(standings)
                        }
                        else -> {
                            if (matches.isEmpty()) {
                                EmptyState(
                                    "No matches to show",
                                    if (competitions.isEmpty()) "Configure the football data connection to begin."
                                    else "There are no matches in this date range."
                                )
                            } else MatchList(matches.sortedBy { it.utcDate }) { selectedMatch = it }
                        }
                    }
                }
            }
        }

        if (settingsOpen) {
            ModalBottomSheet(
                onDismissRequest = { settingsOpen = false },
                containerColor = Paper,
                contentColor = Ink
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
                    Text("Whispers", color = Ink, fontFamily = Inter, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Football data provided by the Football-Data.org API.", color = Muted,
                        fontFamily = Inter, fontSize = 12.sp, modifier = Modifier.padding(top = 9.dp, bottom = 13.dp))
                    TextButton(onClick = { settingsOpen = false; onPrivacyOptions() }) {
                        Text("Privacy & advertising choices", color = Blue, fontFamily = Inter, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Whispers is an independent football information app. It is not affiliated with any club or competition.",
                        color = Muted, fontFamily = Inter, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CompetitionChip(competition: Competition, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.widthIn(max = 118.dp).clickable(onClick = onClick).padding(vertical = 5.dp)) {
        Text(competition.name, color = if (selected) Blue else Muted, fontFamily = Inter, fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Blue else Color.Transparent, CircleShape))
    }
}

@Composable
private fun MatchList(matches: List<Fixture>, onClick: (Fixture) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 4.dp, bottom = 20.dp)) {
        items(matches, key = { it.id }, contentType = { "fixture" }) { match ->
            FixtureRow(match) { onClick(match) }
            HorizontalDivider(color = Line, thickness = 0.8.dp)
        }
    }
}

@Composable
private fun FixtureRow(match: Fixture, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(match.kickoffLabel(), color = Muted, fontFamily = Inter, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(match.statusLabel(), color = when (match.status) {
                "FINISHED" -> Green
                "IN_PLAY", "PAUSED", "EXTRA_TIME", "PENALTY_SHOOTOUT" -> Blue
                else -> Muted
            }, fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        TeamScoreRow(match.homeTeam, match.homeScore, match.status)
        Spacer(Modifier.height(7.dp))
        TeamScoreRow(match.awayTeam, match.awayScore, match.status)
        if (!match.venue.isNullOrBlank()) {
            Text(match.venue, color = Muted, fontFamily = Inter, fontSize = 10.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TeamScoreRow(name: String, score: Int?, status: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamMonogram(name)
        Text(name, color = Ink, fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (score != null && status != "SCHEDULED" && status != "TIMED") {
            Text(score.toString(), color = Ink, fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TeamMonogram(name: String) {
    val initials = name.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase()
    Box(Modifier.size(27.dp).clip(CircleShape).background(BluePale), contentAlignment = Alignment.Center) {
        Text(initials, color = Blue, fontFamily = Inter, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun StandingsList(rows: List<StandingRow>) {
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 5.dp, bottom = 20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("CLUB", color = Muted, fontFamily = Inter, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f), letterSpacing = 1.2.sp)
                listOf("P", "W", "D", "L", "PTS").forEach { label ->
                    Text(label, color = Muted, fontFamily = Inter, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End, modifier = Modifier.width(if (label == "PTS") 35.dp else 24.dp))
                }
            }
            HorizontalDivider(color = Line)
        }
        items(rows, key = { it.teamId }) { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row.position.toString(), color = Muted, fontFamily = Inter, fontSize = 11.sp, modifier = Modifier.width(24.dp))
                TeamMonogram(row.teamName)
                Text(row.teamName, color = Ink, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
                listOf(row.played, row.won, row.drawn, row.lost).forEach { value ->
                    Text(value.toString(), color = Muted, fontFamily = Inter, fontSize = 11.sp,
                        textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
                }
                Text(row.points.toString(), color = Ink, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End, modifier = Modifier.width(35.dp))
            }
            HorizontalDivider(color = Line, thickness = 0.7.dp)
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Ink, fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontFamily = Inter, fontSize = 13.sp, textAlign = TextAlign.Center,
                lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
private fun MatchDetailScreen(match: Fixture, analysis: MatchAnalysis?, loading: Boolean, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = Ink) }
            Text("Match", color = Ink, fontFamily = Inter, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        LazyColumn(Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 23.dp, end = 23.dp, top = 12.dp, bottom = 24.dp)) {
            item {
                Text(match.competitionName.uppercase(), color = Blue, fontFamily = Inter, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(match.kickoffLabel(), color = Muted, fontFamily = Inter, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 5.dp))
                Row(Modifier.fillMaxWidth().padding(top = 27.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    DetailTeam(match.homeTeam, Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (match.homeScore != null && match.awayScore != null && match.status != "SCHEDULED" && match.status != "TIMED") {
                            Text(match.homeScore.toString() + " – " + match.awayScore.toString(), color = Ink,
                                fontFamily = Inter, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        } else Text("VS", color = Muted, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(match.statusLabel(), color = Muted, fontFamily = Inter, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    DetailTeam(match.awayTeam, Modifier.weight(1f))
                }
                if (!match.venue.isNullOrBlank()) {
                    Text("VENUE", color = Muted, fontFamily = Inter, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(match.venue, color = Ink, fontFamily = Inter, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 22.dp))
                }
                HorizontalDivider(color = Line)
            }
            item {
                Text("Recent form", color = Ink, fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 22.dp, bottom = 13.dp))
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Blue, trackColor = Line)
                else if (analysis != null) {
                    FormLine(match.homeTeam, analysis.homeForm)
                    FormLine(match.awayTeam, analysis.awayForm)
                } else Text("Form data is not available for this fixture.", color = Muted, fontFamily = Inter, fontSize = 12.sp)
                HorizontalDivider(color = Line, modifier = Modifier.padding(top = 18.dp))
            }
            item {
                Text("Previous meetings", color = Ink, fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
            }
            if (analysis?.headToHead?.isNotEmpty() == true) {
                items(analysis.headToHead, key = { "meeting-" + it.id }) { previous ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(previous.shortDate(), color = Muted, fontFamily = Inter, fontSize = 10.sp, modifier = Modifier.width(67.dp))
                        Text(previous.homeTeam, color = Ink, fontFamily = Inter, fontSize = 11.sp, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(previous.scoreText(), color = Ink, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(previous.awayTeam, color = Ink, fontFamily = Inter, fontSize = 11.sp, textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(color = Line, thickness = 0.7.dp)
                }
            } else {
                item {
                    Text(if (loading) "Loading previous meetings…" else "No previous meetings are available.",
                        color = Muted, fontFamily = Inter, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
                }
            }
            item {
                Text("Data provided by Football-Data.org", color = Muted, fontFamily = Inter, fontSize = 10.sp,
                    modifier = Modifier.padding(top = 22.dp))
            }
        }
    }
}

@Composable
private fun DetailTeam(name: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val initials = name.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase()
        Box(Modifier.size(58.dp).clip(CircleShape).background(BluePale), contentAlignment = Alignment.Center) {
            Text(initials, color = Blue, fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(name, color = Ink, fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun FormLine(teamName: String, form: List<FormResult>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(teamName, color = Ink, fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (form.isEmpty()) {
            Text("No recent form", color = Muted, fontFamily = Inter, fontSize = 10.sp)
        } else {
            form.take(5).forEach { result ->
                val color = when (result.result) { "W" -> Green; "L" -> Red; else -> Muted }
                Box(Modifier.padding(start = 4.dp).size(22.dp).clip(CircleShape).background(color.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center) {
                    Text(result.result, color = color, fontFamily = Inter, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WhispersBannerAd() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val widthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val adView = remember {
        AdView(context).apply {
            adUnitId = BuildConfig.ADMOB_BANNER_ID
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
            loadAd(AdRequest.Builder().build())
        }
    }
    DisposableEffect(adView) { onDispose { adView.destroy() } }
    Column(Modifier.fillMaxWidth().background(Paper), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = Line, thickness = 0.7.dp)
        AndroidView(factory = { adView }, modifier = Modifier.fillMaxWidth().wrapContentHeight())
    }
}
