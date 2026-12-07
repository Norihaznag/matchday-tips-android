package com.matchday.tips

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Accent = Color(0xFF146B4D)
private val Paper = Color(0xFFFAFAF8)
private val Quiet = Color(0xFF777D79)
private val Hairline = Color(0xFFE8EAE6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("matchday", MODE_PRIVATE)
        setContent {
            MatchdayApp(
                cachedJson = prefs.getString("cached_tips_v2", null),
                onCache = { prefs.edit().putString("cached_tips_v2", it).apply() },
                savedIds = prefs.getStringSet("saved_ids", emptySet()) ?: emptySet(),
                onSaveIds = { prefs.edit().putStringSet("saved_ids", it).apply() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchdayApp(
    cachedJson: String?,
    onCache: (String) -> Unit,
    savedIds: Set<String>,
    onSaveIds: (Set<String>) -> Unit
) {
    var dark by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf(TipsRepository.decode(cachedJson.orEmpty())) }
    var saved by remember { mutableStateOf(savedIds) }
    var filter by remember { mutableStateOf("Today") }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<MatchTip?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var updatedAt by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val bg = if (dark) Color(0xFF101512) else Paper
    val surface = if (dark) Color(0xFF191F1B) else Color.White
    val ink = if (dark) Color(0xFFF1F4F0) else Color(0xFF161C18)
    val muted = if (dark) Color(0xFFA3ACA6) else Quiet
    val line = if (dark) Color(0xFF303832) else Hairline
    val green = if (dark) Color(0xFF8DC9A7) else Accent

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = TipsRepository.fetch()
            if (result.isSuccess) {
                matches = result.getOrDefault(emptyList())
                onCache(TipsRepository.encode(matches))
                updatedAt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                if (matches.isEmpty()) error = "No predictions were found on the source page."
            } else {
                error = if (matches.isEmpty()) "Couldn't load predictions. Check your connection."
                    else "Refresh failed. Showing the last saved predictions."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (matches.isEmpty()) refresh()
        else updatedAt = "Saved"
    }
    LaunchedEffect(matches) {
        if (matches.isNotEmpty() && filter == "Today" && matches.none { it.isToday }) filter = "Upcoming"
    }

    val visible = matches.filter { tip ->
        val inFilter = when (filter) {
            "Saved" -> saved.contains(tip.id)
            "Upcoming" -> tip.isUpcoming && !tip.isToday
            else -> tip.isToday
        }
        inFilter && (query.isBlank() ||
            tip.home.contains(query, true) || tip.away.contains(query, true) ||
            tip.league.contains(query, true) || tip.prediction.contains(query, true))
    }

    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(primary = green, background = bg, surface = surface)
        else lightColorScheme(primary = green, background = bg, surface = surface)
    ) {
        Scaffold(containerColor = bg) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 9.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("matchday", color = ink, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.1).sp)
                        Text(
                            SimpleDateFormat("EEEE  ·  d MMMM", Locale.getDefault()).format(Date()).uppercase(),
                            color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
                        )
                    }
                    if (loading) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = green)
                    else IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, "Refresh predictions", tint = muted) }
                    IconButton(onClick = { dark = !dark }) {
                        Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Change appearance", tint = muted)
                    }
                }

                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.Bottom) {
                    Text("Predictions", color = ink, fontSize = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp, modifier = Modifier.weight(1f))
                    Text("${visible.size}", color = green, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
                }

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Today", "Upcoming", "Saved").forEach { tab ->
                        val active = filter == tab
                        Column(Modifier.clickable { filter = tab }.padding(end = 23.dp, top = 4.dp)) {
                            Text(tab, color = if (active) ink else muted, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            Spacer(Modifier.height(7.dp))
                            Box(Modifier.width(22.dp).height(2.dp).clip(CircleShape).background(if (active) green else Color.Transparent))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }, modifier = Modifier.size(34.dp)) {
                        Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search, "Search", tint = muted)
                    }
                }

                AnimatedVisibility(visible = searchOpen) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp)).background(surface).padding(horizontal = 13.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = 15.sp),
                            decorationBox = { inner ->
                                if (query.isEmpty()) Text("Find a team or prediction", color = muted, fontSize = 15.sp)
                                inner()
                            }
                        )
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, "Clear", tint = muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (updatedAt.isNotBlank()) {
                    Text(
                        if (updatedAt == "Saved") "Showing saved results" else "UPDATED $updatedAt",
                        color = muted, fontSize = 9.sp, letterSpacing = 1.3.sp,
                        modifier = Modifier.padding(start = 22.dp, bottom = 8.dp)
                    )
                }

                if (error != null) {
                    TextButton(onClick = { refresh() }, modifier = Modifier.align(Alignment.Start).padding(start = 14.dp)) {
                        Text(error.orEmpty(), color = muted, fontSize = 12.sp)
                        Text("  Retry", color = green, fontWeight = FontWeight.Bold)
                    }
                }

                if (visible.isEmpty() && !loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    matches.isEmpty() -> "No predictions available"
                                    filter == "Saved" -> "Nothing saved yet"
                                    else -> "No matches here"
                                },
                                color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                when {
                                    matches.isEmpty() -> "Pull to refresh or try again."
                                    filter == "Saved" -> "Bookmark a prediction to keep it close."
                                    else -> "Try another day or clear your search."
                                },
                                color = muted, fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 2.dp, bottom = 28.dp)
                    ) {
                        items(visible, key = { it.id }) { tip ->
                            PredictionRow(
                                tip = tip,
                                saved = saved.contains(tip.id),
                                dark = dark,
                                onClick = { selected = tip },
                                onSave = {
                                    saved = if (saved.contains(tip.id)) saved - tip.id else saved + tip.id
                                    onSaveIds(saved)
                                }
                            )
                        }
                    }
                }
            }
        }

        val selectedTip = selected
        if (selectedTip != null) {
            val tip = selectedTip
            ModalBottomSheet(
                onDismissRequest = { selected = null },
                containerColor = surface,
                contentColor = ink,
                dragHandle = { BottomSheetDefaults.DragHandle(color = muted.copy(alpha = .45f)) }
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
                    Text(tip.league.uppercase(), color = green, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(12.dp))
                    TeamPair(tip, ink, dark, large = true)
                    Spacer(Modifier.height(23.dp))
                    Text("PREDICTION", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(tip.prediction, color = ink, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
                    if (tip.hotTip.isNotBlank() && tip.hotTip != tip.prediction) {
                        Spacer(Modifier.height(20.dp))
                        Text("ALSO WORTH A LOOK", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text(tip.hotTip, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 5.dp))
                    }
                    tip.otherTips.forEach { market ->
                        Text(market, color = ink, fontSize = 14.sp, modifier = Modifier.padding(top = 11.dp))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Source: Football Whispers", color = muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun PredictionRow(tip: MatchTip, saved: Boolean, dark: Boolean, onClick: () -> Unit, onSave: () -> Unit) {
    val ink = if (dark) Color(0xFFF1F4F0) else Color(0xFF161C18)
    val muted = if (dark) Color(0xFFA3ACA6) else Quiet
    val green = if (dark) Color(0xFF8DC9A7) else Accent
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize().padding(top = 15.dp, bottom = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tip.league.uppercase(), color = green, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.25.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(tip.date, tip.kickoff).filter { it.isNotBlank() }.joinToString("  ·  "), color = muted, fontSize = 10.sp)
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onSave, modifier = Modifier.size(30.dp)) {
                Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Save prediction", tint = if (saved) green else muted, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        TeamPair(tip, ink, dark)
        Spacer(Modifier.height(15.dp))
        Text("PREDICTION", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(3.dp))
        Text(tip.prediction, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(15.dp))
        HorizontalDivider(color = if (dark) Color(0xFF303832) else Hairline, thickness = 1.dp)
    }
}

@Composable
private fun TeamPair(tip: MatchTip, ink: Color, dark: Boolean, large: Boolean = false) {
    val size = if (large) 54.dp else 42.dp
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TeamBlock(tip.home, tip.homeLogo, ink, size, Modifier.weight(1f), TextAlign.Start)
        Text("vs", color = if (dark) Color(0xFF828D85) else Color(0xFF9AA19B), fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp))
        TeamBlock(tip.away, tip.awayLogo, ink, size, Modifier.weight(1f), TextAlign.End)
    }
}

@Composable
private fun TeamBlock(name: String, logo: String, ink: Color, size: Dp, modifier: Modifier, align: TextAlign) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (align == TextAlign.End) Arrangement.End else Arrangement.Start) {
        if (align == TextAlign.Start) {
            TeamBadge(name, logo, size)
            Spacer(Modifier.width(9.dp))
        }
        Text(name, color = ink, fontSize = if (size > 45.dp) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (align == TextAlign.End) {
            Spacer(Modifier.width(9.dp))
            TeamBadge(name, logo, size)
        }
    }
}

@Composable
private fun TeamBadge(name: String, logo: String, size: Dp) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(Modifier.size(size).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
        if (logo.isBlank()) {
            Text(initial, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        } else {
            SubcomposeAsyncImage(
                model = logo,
                contentDescription = "$name crest",
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentScale = ContentScale.Fit
            ) {
                if (painter.state is coil.compose.AsyncImagePainter.State.Success) SubcomposeAsyncImageContent()
                else Text(initial, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
