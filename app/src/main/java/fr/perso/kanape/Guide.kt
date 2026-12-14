package fr.perso.kanape

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private const val HALF_HOUR = 30 * 60_000L
private const val HOUR = 60 * 60_000L

/**
 * Programme TV façon grille : chaînes à gauche, émissions sur une frise horaire.
 * Télécommande : ▲▼ chaînes, ◀▶ émissions, OK = regarder (si en cours), ⏪ ⏩ = une heure plus tôt / plus tard.
 */
@Composable
fun GuideScreen(vm: AppViewModel, lib: Library) {
    val tv = LocalIsTv.current
    val ctx = LocalContext.current
    if (!Epg.available) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "Le programme TV n'est disponible qu'avec un compte Xtream Codes.\nLes playlists M3U n'en fournissent pas à Kanapé.",
                color = Muted,
            )
        }
        return
    }

    val favs = vm.favorites
    var cat by rememberSaveable { mutableStateOf("__all") }
    val cats = remember(lib) {
        val used = lib.live.mapTo(HashSet()) { it.categoryId }
        listOf(Category("__fav", "★ Favoris"), Category("__all", "Toutes")) + lib.liveCats.filter { it.id in used }
    }
    val channels = remember(lib, cat, favs) {
        when (cat) {
            "__fav" -> lib.live.filter { it.key in favs }
            "__all" -> lib.live
            else -> lib.live.filter { it.categoryId == cat }
        }
    }

    val now = rememberNow()
    var offsetHours by rememberSaveable { mutableIntStateOf(0) }
    val windowMinutes = if (tv) 180 else 120
    val windowStart = (now / HALF_HOUR) * HALF_HOUR + offsetHours * HOUR
    val windowEnd = windowStart + windowMinutes * 60_000L
    var selected by remember { mutableStateOf<Pair<Entry, Program?>?>(null) }

    // On peut remonter dans le temps jusqu'à la durée de replay la plus longue (7 jours max)
    val maxBackHours = (channels.maxOfOrNull { it.archiveDays } ?: 0).coerceIn(0, 7) * 24
    fun shift(h: Int) { offsetHours = (offsetHours + h).coerceIn(-maxOf(2, maxBackHours), 24) }

    Column(
        Modifier.fillMaxSize()
            .then(if (tv) Modifier.padding(top = 24.dp) else Modifier.statusBarsPadding().padding(top = 48.dp))
            .onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (it.key) {
                    Key.MediaFastForward -> { shift(1); true }
                    Key.MediaRewind -> { shift(-1); true }
                    else -> false
                }
            },
    ) {
        // Encadré de l'émission sélectionnée
        GuideInfo(selected, now, tv)

        // Catégories + navigation dans le temps
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = if (tv) 20.dp else 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cats, key = { it.id }) { c ->
                    FilterChip(
                        selected = c.id == cat, onClick = { cat = c.id },
                        label = { Text(c.name, maxLines = 1) },
                        modifier = Modifier.focusGlow(RoundedCornerShape(8.dp), 1.05f),
                    )
                }
            }
            TimeButton("◀ Plus tôt") { shift(-1) }
            if (offsetHours != 0) TimeButton("Maintenant") { offsetHours = 0 }
            TimeButton("Plus tard ▶") { shift(1) }
            Spacer(Modifier.width(if (tv) 24.dp else 8.dp))
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(top = 6.dp)) {
            val channelW = if (tv) 230.dp else 110.dp
            val gridW = maxWidth - channelW - (if (tv) 24.dp else 8.dp)
            val perMin = gridW / windowMinutes

            Column {
                // Frise horaire
                Row(Modifier.fillMaxWidth().height(26.dp)) {
                    Box(Modifier.width(channelW), contentAlignment = Alignment.CenterStart) {
                        Text(dayLabel(windowStart, now), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp))
                    }
                    Box(Modifier.width(gridW).fillMaxHeight()) {
                        var t = windowStart
                        while (t < windowEnd) {
                            Text(hhmm(t), color = Color(0xFFB3B3B3), fontSize = 13.sp,
                                modifier = Modifier.offset(x = perMin * ((t - windowStart) / 60_000f)).padding(start = 4.dp))
                            t += HALF_HOUR
                        }
                    }
                }
                if (channels.isEmpty()) {
                    Text("Aucune chaîne dans cette catégorie.", color = Muted, modifier = Modifier.padding(24.dp))
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(channels, key = { it.key }) { c ->
                        GuideRow(
                            c, channelW, gridW, perMin, windowStart, windowEnd, now, tv,
                            onSelect = { p -> selected = c to p },
                            onPlay = { ctx.playLive(lib, c, channels) },
                            onFuture = { p -> Toast.makeText(ctx, "« ${p.title} » commence à ${hhmm(p.start)}.", Toast.LENGTH_SHORT).show() },
                            onPast = { p ->
                                val url = if (c.canReplay(p, now)) vm.replayUrl(c, p) else null
                                if (url != null) ctx.play(listOf(Playable("${c.title} · ${p.title}", url, false, null, c.logo)), 0)
                                else Toast.makeText(ctx, "Cette émission est terminée et cette chaîne n'a pas de replay.", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun dayLabel(t: Long, now: Long): String {
    val day = java.text.SimpleDateFormat("EEEE d MMM", java.util.Locale.FRENCH).format(java.util.Date(t))
    val sameDay = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).let { it.format(java.util.Date(t)) == it.format(java.util.Date(now)) }
    return if (sameDay) "Aujourd'hui" else day.replaceFirstChar { it.uppercase() }
}

@Composable
private fun TimeButton(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 4.dp)
            .focusGlow(RoundedCornerShape(50), 1.06f)
            .clip(RoundedCornerShape(50)).background(Color(0xB36D6D6E))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun GuideInfo(sel: Pair<Entry, Program?>?, now: Long, tv: Boolean) {
    val (ch, p) = sel ?: (null to null)
    Column(
        Modifier.fillMaxWidth().height(if (tv) 118.dp else 96.dp)
            .padding(horizontal = if (tv) 24.dp else 12.dp),
    ) {
        if (ch == null) {
            Text("Programme TV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (tv) 30.sp else 22.sp)
            Text(
                if (tv) "▲▼ chaînes  ·  ◀▶ émissions  ·  OK pour regarder  ·  ⏪ ⏩ une heure plus tôt / plus tard  ·  ↺ = replay"
                else "Touche une émission en cours pour la regarder.",
                color = Muted, fontSize = 14.sp,
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ch.title, color = Color(0xFFB3B3B3), fontSize = 14.sp, maxLines = 1)
            if (p != null) {
                Spacer(Modifier.width(10.dp))
                Text("${hhmm(p.start)} – ${hhmm(p.end)}", color = Color(0xFFB3B3B3), fontSize = 14.sp)
                if (p.isNow(now)) {
                    Spacer(Modifier.width(8.dp))
                    Text("EN DIRECT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Accent).padding(horizontal = 5.dp, vertical = 1.dp))
                } else if (ch.canReplay(p, now)) {
                    Spacer(Modifier.width(8.dp))
                    Text("↺ REPLAY · OK pour regarder", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Color.White).padding(horizontal = 5.dp, vertical = 1.dp))
                }
            }
        }
        Text(p?.title ?: "Pas de programme", color = Color.White, fontWeight = FontWeight.Bold,
            fontSize = if (tv) 24.sp else 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!p?.desc.isNullOrBlank()) {
            Text(p!!.desc, color = Color(0xFFD0D0D0), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GuideRow(
    c: Entry,
    channelW: Dp,
    gridW: Dp,
    perMin: Dp,
    windowStart: Long,
    windowEnd: Long,
    now: Long,
    tv: Boolean,
    onSelect: (Program?) -> Unit,
    onPlay: () -> Unit,
    onFuture: (Program) -> Unit,
    onPast: (Program) -> Unit,
) {
    val epg = rememberEpg(c.id, full = c.archiveDays > 0)
    val rowH = if (tv) 62.dp else 54.dp
    Row(Modifier.fillMaxWidth().height(rowH).padding(vertical = 2.dp)) {
        // Chaîne
        Row(
            Modifier.width(channelW).fillMaxHeight().padding(start = if (tv) 12.dp else 4.dp, end = 4.dp)
                .onFocusChanged { if (it.isFocused) onSelect(epg.nowAndNext(now).first) }
                .focusGlow(RoundedCornerShape(6.dp), 1.03f)
                .clip(RoundedCornerShape(6.dp)).background(Color(0xFF1C1C1C))
                .clickable(onClick = onPlay)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(c.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.size(width = 46.dp, height = 30.dp))
            if (tv) {
                Spacer(Modifier.width(10.dp))
                Column {
                    Text((if (c.num > 0) "${c.num}  " else "") + c.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (c.archiveDays > 0) Text("↺ Replay ${c.archiveDays} j", color = Color(0xFFB3B3B3), fontSize = 11.sp)
                }
            }
        }
        // Émissions
        Box(Modifier.width(gridW).fillMaxHeight()) {
            val shown = epg.filter { it.end > windowStart && it.start < windowEnd }
            if (shown.isEmpty()) {
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 2.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF181818)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(if (epg.isEmpty()) "Pas de programme" else "—", color = Color(0xFF5A5A5A), fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                }
            }
            shown.forEach { p ->
                val s = maxOf(p.start, windowStart)
                val e = minOf(p.end, windowEnd)
                val x = perMin * ((s - windowStart) / 60_000f)
                val w = perMin * ((e - s) / 60_000f)
                if (w >= 6.dp) {
                    val live = p.isNow(now)
                    Column(
                        Modifier.offset(x = x).width(w).fillMaxHeight().padding(horizontal = 1.5.dp)
                            .onFocusChanged { if (it.isFocused) onSelect(p) }
                            .focusGlow(RoundedCornerShape(6.dp), 1.02f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (live) Color(0xFF3A1215) else Color(0xFF232323))
                            .clickable { onSelect(p); if (live) onPlay() else if (p.start > now) onFuture(p) else onPast(p) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(p.title, color = Color.White, fontSize = 14.sp, fontWeight = if (live) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (c.canReplay(p, now)) "↺ " else "") + "${hhmm(p.start)} – ${hhmm(p.end)}",
                            color = if (c.canReplay(p, now)) Color(0xFFE6E6E6) else Color(0xFF9A9A9A), fontSize = 12.sp, maxLines = 1,
                        )
                        if (live) EpgBar(p.progress(now), Modifier.fillMaxWidth().padding(top = 3.dp))
                    }
                }
            }
            // Repère « maintenant »
            if (now in windowStart until windowEnd) {
                Box(
                    Modifier.offset(x = perMin * ((now - windowStart) / 60_000f)).width(2.dp).fillMaxHeight().background(Accent),
                )
            }
        }
    }
}
