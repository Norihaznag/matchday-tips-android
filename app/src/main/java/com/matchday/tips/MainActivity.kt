package com.matchday.tips

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.browser.customtabs.CustomTabsIntent
import android.net.Uri

private val Ink = Color(0xFF173B32)
private val Paper = Color(0xFFF7F3E8)
private val Green = Color(0xFF47745B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MatchdayApp(onOpen = { CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse("https://footballwhispers.com/blog/todays-betting-tips/")) }) }
    }
}

@Composable
fun MatchdayApp(onOpen: () -> Unit) {
    var dark by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(0) }
    val bg = if (dark) Color(0xFF17231F) else Paper
    val fg = if (dark) Color(0xFFF4F0E5) else Ink
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF9BC6A4), background = bg, surface = Color(0xFF22332C)) else lightColorScheme(primary = Ink, background = bg, surface = Color(0xFFFFFCF4))) {
        Scaffold(containerColor = bg, bottomBar = {
            NavigationBar(containerColor = if (dark) Color(0xFF22332C) else Color(0xFFECE6D8)) {
                NavigationBarItem(selected = page == 0, onClick = { page = 0 }, icon = { Icon(Icons.Default.Today, null) }, label = { Text("Today") })
                NavigationBarItem(selected = page == 1, onClick = { page = 1 }, icon = { Icon(Icons.Default.MenuBook, null) }, label = { Text("Source") })
                NavigationBarItem(selected = page == 2, onClick = { page = 2 }, icon = { Icon(Icons.Default.Info, null) }, label = { Text("About") })
            }
        }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("MATCHDAY", color = fg.copy(alpha = .65f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("Your football notebook", color = fg, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    IconButton(onClick = { dark = !dark }) { Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle theme", tint = fg) }
                }
                Spacer(Modifier.height(22.dp))
                when (page) {
                    0 -> {
                        Card(colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF294338) else Color(0xFFE4EBDD)), shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.padding(22.dp)) {
                                Text("DAILY FOOTBALL NOTES", color = Green, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
                                Spacer(Modifier.height(10.dp))
                                Text("A fresh matchday.\nA clearer perspective.", color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                                Spacer(Modifier.height(12.dp))
                                Text("Explore today's football previews and betting tips from our selected source.", color = fg.copy(alpha = .8f), fontSize = 15.sp, lineHeight = 22.sp)
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = onOpen, colors = ButtonDefaults.buttonColors(containerColor = Ink), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("Open today's tips", modifier = Modifier.padding(vertical = 5.dp)); Spacer(Modifier.width(8.dp)); Icon(Icons.Default.ArrowOutward, null)
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("A NOTE BEFORE YOU PLAY", color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(8.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF22332C) else Color(0xFFFFFCF4)), shape = RoundedCornerShape(18.dp)) {
                            Row(Modifier.padding(17.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Default.Spa, null, tint = Green)
                                Spacer(Modifier.width(12.dp))
                                Text("Tips are opinions, not guarantees. Betting involves risk. Only adults should engage where it is legal, and never stake money you cannot afford to lose.", color = fg, fontSize = 14.sp, lineHeight = 21.sp)
                            }
                        }
                    }
                    1 -> {
                        Text("THE SOURCE", color = Green, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Football Whispers", color = fg, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Text("Today's betting tips", color = fg.copy(alpha = .7f), fontSize = 16.sp)
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text("Visit the live tips page") }
                        Text("Matchday Tips opens the publisher's live page. Articles and predictions remain the property of their publisher; this app does not copy or guarantee them.", color = fg.copy(alpha = .75f), modifier = Modifier.padding(top = 14.dp), lineHeight = 22.sp)
                    }
                    else -> {
                        Text("ABOUT MATCHDAY", color = Green, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Simple by design.", color = fg, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("A lightweight football reading companion with a paper-inspired look. It links to the original source instead of republishing its content.", color = fg.copy(alpha = .8f), lineHeight = 23.sp)
                        Spacer(Modifier.height(20.dp))
                        Text("Version 1.0 · Matchday Tips", color = fg.copy(alpha = .6f), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text("READ SMART. STAY RESPONSIBLE.", color = fg.copy(alpha = .45f), fontSize = 10.sp, letterSpacing = 1.8.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}
