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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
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

private val Background = Color(0xFF070A10)
private val SurfaceDark = Color(0xFF101820)
private val DrawerSurface = Color(0xFF101820)
private val CardTop = Color(0xFF192630)
private val CardBottom = Color(0xFF10171F)
private val PrimaryText = Color(0xFFF7FAFC)
private val SecondaryText = Color(0xFFA2ADB7)
private val AccentGreen = Color(0xFF63E9A9)
private val AccentCyan = Color(0xFF35C9D8)
private val Separator = Color(0xFF2B3942)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(7, 11, 16)
        window.navigationBarColor = AndroidColor.rgb(7, 11, 16)
        window.decorView.systemUiVisibility = 0
        val prefs = getSharedPreferences("matchday", MODE_PRIVATE)
        setContent {
            MatchdayApp(
                cachedJson = prefs.getString("cached_tips_v2", null),
                onCache = { prefs.edit().putString("cached_tips_v2", it).apply() },
                initialSaved = prefs.getStringSet("saved_ids", emptySet()) ?: emptySet(),
                onSavedChange = { prefs.edit().putStringSet("saved_ids", it).apply() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchdayApp(
    cachedJson: String?,
    onCache: (String) -> Unit,
    initialSaved: Set<String>,
    onSavedChange: (Set<String>) -> Unit
) {
    var matches by remember { mutableStateOf(TipsRepository.decode(cachedJson.orEmpty())) }
    var saved by remember { mutableStateOf(initialSaved) }
    var selectedTab by remember { mutableStateOf("Today") }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedMatch by remember { mutableStateOf<MatchTip?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var updated by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            val result = TipsRepository.fetch()
            if (result.isSuccess) {
                val fresh = result.getOrDefault(emptyList())
                if (fresh.isNotEmpty()) {
                    matches = fresh
                    onCache(TipsRepository.encode(fresh))
                    updated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                    if (selectedTab == "Today" && fresh.none { it.isToday }) selectedTab = "Upcoming"
                    message = ""
                } else if (matches.isEmpty()) message = "No predictions are available right now."
            } else {
                message = if (matches.isEmpty()) "Couldn't connect. Try again." else "Offline · showing saved predictions"
            }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (matches.isNotEmpty()) {
            updated = "Saved"
            if (matches.none { it.isToday }) selectedTab = "Upcoming"
        }
        refresh()
    }

    val visible = remember(matches, saved, selectedTab, query) {
        matches.filter { item ->
            val inTab = when (selectedTab) {
                "Saved" -> saved.contains(item.id)
                "Upcoming" -> item.isUpcoming && !item.isToday
                else -> item.isToday
            }
            inTab && (query.isBlank() || item.home.contains(query, true) ||
                item.away.contains(query, true) || item.league.contains(query, true) ||
                item.prediction.contains(query, true))
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = AccentGreen, onPrimary = Background, background = Background,
        onBackground = PrimaryText, surface = SurfaceDark, onSurface = PrimaryText,
        secondary = SecondaryText
    )) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = Color.Black.copy(alpha = 0.72f),
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = Color(0xFF101820),
                    drawerContentColor = PrimaryText,
                    drawerShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)
                ) {
                    Column(Modifier.fillMaxHeight().padding(horizontal = 24.dp, vertical = 30.dp)) {
                        Text("MATCHDAY", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.8.sp)
                        Text("Football, made simple.", color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp, bottom = 34.dp))
                        listOf("Today", "Upcoming", "Saved").forEach { tab ->
                            val active = selectedTab == tab
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                                    .background(if (active) Color(0xFF1C2B31) else Color.Transparent)
                                    .clickable {
                                        selectedTab = tab
                                        scope.launch { drawerState.close() }
                                    }.padding(horizontal = 14.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tab, color = if (active) AccentGreen else PrimaryText, fontSize = 17.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        HorizontalDivider(color = Separator)
                        Text("Predictions sourced from Football Whispers", color = SecondaryText,
                            fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
                    }
                }
            }
        ) {
            Scaffold(containerColor = Background, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { scaffoldPadding ->
                Column(Modifier.fillMaxSize().padding(scaffoldPadding).statusBarsPadding().navigationBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoundAction(Icons.Default.Menu, "Open menu") { scope.launch { drawerState.open() } }
                        Spacer(Modifier.weight(1f))
                        RoundAction(if (searchOpen) Icons.Default.Close else Icons.Default.Search, "Search") {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        }
                        Spacer(Modifier.width(10.dp))
                        RoundAction(Icons.Default.BookmarkBorder, "Saved picks") { selectedTab = "Saved" }
                        Spacer(Modifier.width(10.dp))
                        RoundAction(Icons.Default.Refresh, "Refresh", enabled = !refreshing, loading = refreshing) { refresh() }
                    }

                    Column(Modifier.padding(start = 23.dp, end = 23.dp, top = 10.dp, bottom = 17.dp)) {
                        Text("Today's", color = PrimaryText, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.7).sp, lineHeight = 43.sp)
                        Text("Predictions", style = TextStyle(
                            brush = Brush.horizontalGradient(listOf(AccentGreen, AccentCyan)),
                            fontSize = 43.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1.7).sp, lineHeight = 46.sp
                        ))
                        Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()),
                            color = SecondaryText, fontSize = 14.sp, modifier = Modifier.padding(top = 7.dp))
                    }

                    if (searchOpen) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(14.dp)).background(SurfaceDark)
                                .padding(horizontal = 15.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = query, onValueChange = { query = it },
                                modifier = Modifier.weight(1f), singleLine = true,
                                textStyle = TextStyle(color = PrimaryText, fontSize = 16.sp),
                                decorationBox = { inner ->
                                    if (query.isEmpty()) Text("Find a team or prediction", color = SecondaryText, fontSize = 15.sp)
                                    inner()
                                }
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(28.dp)).background(Color(0xFF171B21)).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Today", "Upcoming", "Saved").forEach { tab ->
                            val active = selectedTab == tab
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                                    .then(if (active) Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF087A4C), Color(0xFF10A889)))) else Modifier)
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(tab, color = if (active) Color.White else SecondaryText,
                                    fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(horizontal = 23.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(when (selectedTab) {
                            "Upcoming" -> "UPCOMING MATCHES"
                            "Saved" -> "SAVED PICKS"
                            else -> "TODAY'S PICKS"
                        }, color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp, modifier = Modifier.weight(1f))
                        Text(visible.size.toString() + " picks", color = AccentGreen,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (visible.isEmpty() && !refreshing) {
                        Box(Modifier.fillMaxSize().padding(26.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(when {
                                    selectedTab == "Saved" -> "No saved picks"
                                    matches.isEmpty() -> "Predictions unavailable"
                                    else -> "No picks right now"
                                }, color = PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(7.dp))
                                Text(message.ifBlank {
                                    if (selectedTab == "Saved") "Save a prediction to find it here." else "Check again for the latest tips."
                                }, color = SecondaryText, fontSize = 14.sp, textAlign = TextAlign.Center)
                                if (matches.isEmpty()) TextButton(onClick = { refresh() }) { Text("Try again", color = AccentGreen) }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 5.dp, bottom = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(13.dp)
                        ) {
                            items(visible, key = { it.id }, contentType = { "pick" }) { item ->
                                PredictionCard(
                                    item = item, saved = saved.contains(item.id),
                                    onOpen = { selectedMatch = item },
                                    onSave = {
                                        saved = if (saved.contains(item.id)) saved - item.id else saved + item.id
                                        onSavedChange(saved)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val detail = selectedMatch
        if (detail != null) {
            ModalBottomSheet(
                onDismissRequest = { selectedMatch = null },
                containerColor = SurfaceDark, contentColor = PrimaryText,
                scrimColor = Color.Black.copy(alpha = 0.68f),
                dragHandle = { BottomSheetDefaults.DragHandle(color = SecondaryText.copy(alpha = 0.45f)) }
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 25.dp).padding(bottom = 35.dp)) {
                    if (detail.league.isNotBlank() && detail.league != "Football")
                        Text(detail.league.uppercase(), color = AccentGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(detail.home + "  vs  " + detail.away, color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp)
                    Text(listOf(detail.date, detail.kickoff).filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(25.dp))
                    Text("PREDICTION", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text(detail.prediction, color = AccentGreen, fontSize = 27.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 33.sp, modifier = Modifier.padding(top = 8.dp))
                    if (detail.hotTip.isNotBlank() && detail.hotTip != detail.prediction) {
                        Spacer(Modifier.height(22.dp))
                        Text("HOT TIP", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text(detail.hotTip, color = PrimaryText, fontSize = 17.sp, modifier = Modifier.padding(top = 7.dp))
                    }
                    detail.otherTips.forEach { Text(it, color = PrimaryText, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp)) }
                    Spacer(Modifier.height(22.dp))
                    Text("Source: Football Whispers", color = SecondaryText, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun cleanPrediction(value: String): String =
    value.replace("🔥", "").replace("  ", " ").trim()

@Composable
private fun RoundAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF171D25))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(19.dp), color = AccentGreen, strokeWidth = 2.dp)
        else Icon(icon, contentDescription = description, tint = PrimaryText, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PredictionCard(item: MatchTip, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(CardTop, CardBottom, Color(0xFF171623))))
            .border(1.dp, Color(0xFF2A3943), RoundedCornerShape(24.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (item.league.isNotBlank() && item.league != "Football") item.league else "FOOTBALL",
                color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(item.kickoff.ifBlank { item.date }, color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSave), contentAlignment = Alignment.Center) {
                Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Save pick",
                    tint = if (saved) AccentGreen else SecondaryText, modifier = Modifier.size(19.dp))
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamColumn(item.home, item.homeLogo, Modifier.weight(1f))
            Text("VS", color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp))
            TeamColumn(item.away, item.awayLogo, Modifier.weight(1f))
        }

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF0D543B), Color(0xFF087A68))))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("PREDICTION", color = Color(0xFFB4F5D6), fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(
                    cleanPrediction(item.prediction),
                    color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold,
                    lineHeight = 28.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun TeamColumn(name: String, url: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Crest(name, url, 82.dp)
        Spacer(Modifier.height(7.dp))
        Text(name, color = PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
    }
}

@Composable
private fun Crest(name: String, url: String, size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            Box(Modifier.size(62.dp).clip(CircleShape).background(Color(0xFF202B35))
                .border(1.dp, Color(0xFF34434D), CircleShape), contentAlignment = Alignment.Center) {
                Text(name.firstOrNull()?.uppercaseChar()?.toString() ?: "?", color = AccentGreen,
                    fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            AsyncImage(model = url, contentDescription = name + " crest",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
