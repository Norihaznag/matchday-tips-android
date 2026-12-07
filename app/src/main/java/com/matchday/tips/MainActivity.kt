package com.matchday.tips

import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Background = Color(0xFF08090B)
private val SurfaceDark = Color(0xFF17191D)
private val Elevated = Color(0xFF24272D)
private val PrimaryText = Color(0xFFF5F6F8)
private val SecondaryText = Color(0xFF9298A2)
private val AccentMint = Color(0xFFA5E5C5)
private val Separator = Color(0xFF292D33)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(8, 9, 11)
        window.navigationBarColor = AndroidColor.rgb(8, 9, 11)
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
                } else if (matches.isEmpty()) {
                    message = "No predictions are available right now."
                }
            } else {
                message = if (matches.isEmpty()) "Couldn't connect. Try again."
                else "Offline · showing saved predictions"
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
            inTab && (query.isBlank() ||
                item.home.contains(query, true) || item.away.contains(query, true) ||
                item.league.contains(query, true) || item.prediction.contains(query, true))
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentMint, onPrimary = Background,
            background = Background, onBackground = PrimaryText,
            surface = SurfaceDark, onSurface = PrimaryText,
            secondary = SecondaryText
        )
    ) {
        Scaffold(containerColor = Background, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { scaffoldPadding ->
            Column(Modifier.fillMaxSize().padding(scaffoldPadding).statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 10.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("MATCHDAY", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp)
                        Text("Picks", color = PrimaryText, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.4).sp)
                        Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()), color = SecondaryText, fontSize = 13.sp)
                    }
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }, modifier = Modifier.size(43.dp)) {
                        Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search, "Search", tint = PrimaryText, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = { refresh() }, enabled = !refreshing, modifier = Modifier.size(43.dp)) {
                        if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), color = AccentMint, strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, "Refresh", tint = PrimaryText, modifier = Modifier.size(21.dp))
                    }
                }

                if (searchOpen) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(14.dp)).background(SurfaceDark)
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = query, onValueChange = { query = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            textStyle = TextStyle(color = PrimaryText, fontSize = 16.sp),
                            decorationBox = { inner ->
                                if (query.isEmpty()) Text("Search teams or predictions", color = SecondaryText, fontSize = 16.sp)
                                inner()
                            }
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(13.dp)).background(SurfaceDark).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf("Today", "Upcoming", "Saved").forEach { tab ->
                        val active = selectedTab == tab
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (active) Elevated else Color.Transparent)
                                .clickable { selectedTab = tab }.padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(tab, color = if (active) PrimaryText else SecondaryText, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (selectedTab) { "Upcoming" -> "COMING UP"; "Saved" -> "SAVED PREDICTIONS"; else -> "TODAY'S PREDICTIONS" },
                        color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp, modifier = Modifier.weight(1f)
                    )
                    Text("${visible.size}", color = AccentMint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (updated.isNotBlank()) Text("  ·  $updated", color = SecondaryText, fontSize = 10.sp)
                }

                if (visible.isEmpty() && !refreshing) {
                    Box(Modifier.fillMaxSize().padding(26.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    selectedTab == "Saved" -> "No saved picks"
                                    matches.isEmpty() -> "Predictions unavailable"
                                    else -> "No picks right now"
                                },
                                color = PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(7.dp))
                            Text(message.ifBlank { if (selectedTab == "Saved") "Bookmark a prediction to keep it here." else "Check again for the latest tips." }, color = SecondaryText, fontSize = 14.sp)
                            if (matches.isEmpty()) TextButton(onClick = { refresh() }) { Text("Try again", color = AccentMint) }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 26.dp)
                    ) {
                        items(visible, key = { it.id }, contentType = { "pick" }) { item ->
                            PredictionRow(
                                item = item,
                                saved = saved.contains(item.id),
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

        val detail = selectedMatch
        if (detail != null) {
            ModalBottomSheet(
                onDismissRequest = { selectedMatch = null },
                containerColor = SurfaceDark, contentColor = PrimaryText,
                scrimColor = Color.Black.copy(alpha = 0.68f),
                dragHandle = { BottomSheetDefaults.DragHandle(color = SecondaryText.copy(alpha = 0.45f)) }
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 25.dp).padding(bottom = 35.dp)) {
                    Text(detail.league.uppercase(), color = AccentMint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("${detail.home}  v  ${detail.away}", color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp)
                    Text(listOf(detail.date, detail.kickoff).filter { it.isNotBlank() }.joinToString("  ·  "), color = SecondaryText, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(28.dp))
                    Text("PREDICTION", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text(detail.prediction, color = AccentMint, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp, modifier = Modifier.padding(top = 8.dp))
                    if (detail.hotTip.isNotBlank() && detail.hotTip != detail.prediction) {
                        Spacer(Modifier.height(24.dp))
                        Text("HOT TIP", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text(detail.hotTip, color = PrimaryText, fontSize = 17.sp, modifier = Modifier.padding(top = 7.dp))
                    }
                    detail.otherTips.forEach { Text(it, color = PrimaryText, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp)) }
                    Spacer(Modifier.height(25.dp))
                    Text("Source: Football Whispers", color = SecondaryText, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun PredictionRow(item: MatchTip, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(top = 18.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.league.uppercase(), color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(item.date, item.kickoff).filter { it.isNotBlank() }.joinToString("  ·  "), color = SecondaryText, fontSize = 11.sp)
            IconButton(onClick = onSave, modifier = Modifier.size(34.dp)) {
                Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Save pick", tint = if (saved) AccentMint else SecondaryText, modifier = Modifier.size(18.dp))
            }
        }
        Text(item.prediction, color = AccentMint, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, bottom = 13.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crest(item.home, item.homeLogo, 30.dp)
            Text(item.home, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Text("vs", color = SecondaryText, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 9.dp))
            Text(item.away, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Crest(item.away, item.awayLogo, 30.dp, Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.height(17.dp))
        HorizontalDivider(color = Separator, thickness = 0.7.dp)
    }
}

@Composable
private fun Crest(name: String, url: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Elevated), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            Text(name.firstOrNull()?.uppercaseChar()?.toString() ?: "?", color = AccentMint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else {
            AsyncImage(model = url, contentDescription = "$name crest", modifier = Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit)
        }
    }
}
