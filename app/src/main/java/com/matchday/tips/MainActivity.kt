package com.matchday.tips

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Forest = Color(0xFF145A43)
private val Mint = Color(0xFFE6F3EC)
private val Canvas = Color(0xFFF7F8F6)
private val Muted = Color(0xFF69756F)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("matchday", MODE_PRIVATE)
        setContent {
            MatchdayApp(
                cachedJson = prefs.getString("cached_tips", null),
                onCache = { prefs.edit().putString("cached_tips", it).apply() },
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
    var selected by remember { mutableStateOf<MatchTip?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var updatedAt by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val bg = if (dark) Color(0xFF101A16) else Canvas
    val surface = if (dark) Color(0xFF1B2922) else Color.White
    val fg = if (dark) Color(0xFFF0F5F1) else Color(0xFF17231D)
    val accent = if (dark) Color(0xFF8FD2AC) else Forest

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val result = TipsRepository.fetch()
            if (result.isSuccess) {
                matches = result.getOrDefault(emptyList())
                onCache(TipsRepository.encode(matches))
                updatedAt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                if (matches.isEmpty()) error = "No match tips were found on the source page."
            } else if (matches.isEmpty()) {
                error = result.exceptionOrNull()?.localizedMessage ?: "Couldn't load tips. Check your connection."
            } else {
                error = "Couldn't refresh. Showing your last saved tips."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (matches.isEmpty()) refresh()
    }

    val visible = matches.filter { tip ->
        val matchesFilter = when (filter) {
            "Saved" -> saved.contains(tip.id)
            "Upcoming" -> !tip.isToday
            else -> tip.isToday
        }
        matchesFilter && (query.isBlank() || tip.home.contains(query, true) || tip.away.contains(query, true) || tip.league.contains(query, true) || tip.prediction.contains(query, true))
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent, background = bg, surface = surface) else lightColorScheme(primary = accent, background = bg, surface = surface)) {
        Scaffold(
            containerColor = bg,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("matchday", fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, letterSpacing = (-0.7).sp)
                            Text("FOOTBALL, MADE SIMPLE", fontSize = 9.sp, letterSpacing = 1.8.sp, color = Muted, fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        IconButton(onClick = { dark = !dark }) {
                            Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = "Change theme")
                        }
                        IconButton(onClick = { refresh() }, enabled = !loading) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh tips")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bg, titleContentColor = fg)
                )
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Today's picks", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
                        Surface(color = Mint, shape = RoundedCornerShape(50)) {
                            Text(if (loading) "UPDATING" else "${visible.size} MATCHES", color = Forest, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text("A clear view of the matches that matter.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(15.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Search teams or leagues", fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                        trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear search") } }) else null,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = if (dark) Color(0xFF35463C) else Color(0xFFE5EAE6),
                            focusedContainerColor = surface,
                            unfocusedContainerColor = surface
                        )
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Today", "Upcoming", "Saved").forEach { label ->
                            FilterChip(
                                selected = filter == label,
                                onClick = { filter = label },
                                label = { Text(label, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = if (filter == label) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    if (updatedAt.isNotBlank()) {
                        Text("Updated at $updatedAt · Source: Football Whispers", fontSize = 10.sp, color = Muted, modifier = Modifier.padding(top = 7.dp, bottom = 4.dp))
                    }
                }

                AnimatedVisibility(visible = loading, enter = fadeIn(), exit = fadeOut()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = accent)
                }
                if (error != null) {
                    Surface(color = if (dark) Color(0xFF392B20) else Color(0xFFFFF3E5), modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, tint = Color(0xFFB46A20))
                            Spacer(Modifier.width(8.dp))
                            Text(error.orEmpty(), color = fg, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { refresh() }) { Text("Retry") }
                        }
                    }
                }

                if (visible.isEmpty() && !loading) {
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(if (filter == "Saved") Icons.Default.BookmarkBorder else Icons.Default.SportsSoccer, null, tint = Muted, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(if (filter == "Saved") "No saved matches yet" else "No matches to show", color = fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(if (filter == "Saved") "Tap the bookmark on any match to keep it here." else "Pull in the latest tips or try another search.", color = Muted, fontSize = 13.sp)
                            if (matches.isEmpty()) TextButton(onClick = { refresh() }) { Text("Refresh") }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        items(visible, key = { it.id }) { tip ->
                            MatchCard(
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

        if (selected != null) {
            val tip = selected!!
            ModalBottomSheet(onDismissRequest = { selected = null }, containerColor = surface, contentColor = fg) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
                    Text(tip.league.uppercase(), color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("${tip.home}  vs  ${tip.away}", fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
                    Text(listOf(tip.date, tip.kickoff).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                    Spacer(Modifier.height(22.dp))
                    Text("MAIN PREDICTION", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Surface(color = Mint, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
                        Text(tip.prediction.ifBlank { "Prediction not listed" }, color = Forest, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
                    }
                    if (tip.hotTip.isNotBlank() && tip.hotTip != tip.prediction) {
                        Spacer(Modifier.height(17.dp))
                        Text("HOT TIP", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Text(tip.hotTip, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (tip.otherTips.isNotEmpty()) {
                        Spacer(Modifier.height(17.dp))
                        Text("MORE MARKETS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        tip.otherTips.forEach { item ->
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = accent, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(9.dp))
                                Text(item, color = fg, fontSize = 14.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Source: Football Whispers · Predictions are not guarantees. Please gamble responsibly.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun MatchCard(tip: MatchTip, saved: Boolean, dark: Boolean, onClick: () -> Unit, onSave: () -> Unit) {
    val fg = if (dark) Color(0xFFF0F5F1) else Color(0xFF17231D)
    val muted = if (dark) Color(0xFF9EADA4) else Muted
    val border = if (dark) Color(0xFF2C3C33) else Color(0xFFE8EDE9)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF1B2922) else Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, border)
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tip.league.ifBlank { "FOOTBALL" }.uppercase(), color = Forest, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tip.date.isNotBlank() || tip.kickoff.isNotBlank()) {
                    Icon(Icons.Default.Schedule, null, tint = muted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(listOf(tip.date, tip.kickoff).filter { it.isNotBlank() }.joinToString(" · "), color = muted, fontSize = 10.sp)
                }
                IconButton(onClick = onSave, modifier = Modifier.size(30.dp)) {
                    Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, contentDescription = "Save match", tint = if (saved) Forest else muted, modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamName(tip.home, fg, Modifier.weight(1f))
                Surface(color = if (dark) Color(0xFF2B3A31) else Color(0xFFF0F3F0), shape = CircleShape) {
                    Text("VS", color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
                TeamName(tip.away, fg, Modifier.weight(1f), end = true)
            }
            Spacer(Modifier.height(13.dp))
            Surface(color = if (dark) Color(0xFF244334) else Mint, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.TipsAndUpdates, null, tint = Forest, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PREDICTION", color = if (dark) Color(0xFF9EC9AD) else Forest, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(tip.prediction.ifBlank { "Tap for match details" }, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = muted)
                }
            }
        }
    }
}

@Composable
private fun TeamName(name: String, color: Color, modifier: Modifier, end: Boolean = false) {
    Text(name, modifier = modifier.padding(horizontal = 8.dp), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (end) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start)
}
