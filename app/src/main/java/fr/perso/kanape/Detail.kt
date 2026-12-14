package fr.perso.kanape

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@Composable
fun DetailScreen(vm: AppViewModel, e: Entry, onBack: () -> Unit, onOpen: (Entry) -> Unit) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val isSeries = e.kind == Kind.SERIES && e.url == null

    var details by remember(e.key) { mutableStateOf<Details?>(null) }
    var episodes by remember(e.key) { mutableStateOf<List<Episode>?>(null) }
    var error by remember(e.key) { mutableStateOf<String?>(null) }
    var season by remember(e.key) { mutableStateOf<Int?>(null) }
    var seasonInfos by remember(e.key) { mutableStateOf<List<SeasonInfo>>(emptyList()) }

    LaunchedEffect(e.key) {
        try {
            if (isSeries) {
                val info = vm.seriesInfo(e)
                val eps = info?.episodes.orEmpty()
                details = info?.details
                seasonInfos = info?.seasons.orEmpty()
                episodes = eps
                season = eps.minOfOrNull { it.season }
            } else {
                details = vm.details(e)
            }
        } catch (ex: Exception) {
            error = ex.message ?: "Erreur de chargement"
        }
    }

    val eps = episodes
    // Prochain épisode à regarder : le premier commencé, sinon le premier.
    val nextEp = remember(eps, vm.tick) {
        eps?.firstOrNull { vm.progress(it.url) != null } ?: eps?.firstOrNull()
    }
    val playFocus = remember { FocusRequester() }
    if (tv) LaunchedEffect(e.key) { delay(200); runCatching { playFocus.requestFocus() } }

    fun playEpisodes(list: List<Episode>, index: Int) {
        ctx.play(list.map { Playable("${e.name} · ${it.title}", it.url, false, e.key, e.logo) }, index)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(if (tv) 380.dp else 300.dp)) {
                AsyncImage(
                    model = details?.backdrop ?: e.logo, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x55000000), 1f to Night)))
                if (tv) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Night, 0.65f to Color.Transparent)))
                if (!tv) {
                    IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White)
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(start = hPad(), end = hPad(), top = if (tv) 56.dp else 12.dp, bottom = 12.dp)) {
                    Text(
                        e.title, style = if (tv) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        details?.year, details?.duration, details?.genre, details?.rating?.let { "★ $it" },
                        details?.age?.let { if (it.firstOrNull()?.isDigit() == true) "-$it ans".replace("--", "-") else it },
                        details?.country,
                        if (isSeries) eps?.map { it.season }?.distinct()?.size?.let { if (it > 1) "$it saisons" else "1 saison" } else null,
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) Text(meta, color = Color(0xFFCFCFD6), maxLines = 1)
                    details?.tech?.takeIf { it.isNotEmpty() }?.let { TechBadges(it, Modifier.padding(top = 8.dp)) }
                }
            }
        }

        item {
            Column(Modifier.padding(horizontal = hPad()).widthIn(max = 760.dp)) {
                val movieProgress = if (!isSeries) vm.progress(e.url) else null
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onPlay@{
                            if (isSeries) {
                                val all = eps ?: return@onPlay
                                val target = nextEp ?: return@onPlay
                                val list = all.filter { it.season == target.season }
                                playEpisodes(list, list.indexOf(target).coerceAtLeast(0))
                            } else ctx.playEntry(e)
                        },
                        enabled = !isSeries || !eps.isNullOrEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.focusRequester(playFocus).focusGlow(RoundedCornerShape(50), 1.06f),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        val resume = if (isSeries) nextEp?.let { vm.progress(it.url) } != null else movieProgress != null
                        Text(
                            when {
                                isSeries && nextEp != null && resume -> "Reprendre S${nextEp.season} É${nextEp.number}"
                                isSeries && nextEp != null -> "Lecture S${nextEp.season} É${nextEp.number}"
                                resume -> "Reprendre"
                                else -> "Lecture"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    val inList = e.key in vm.favorites
                    FilledTonalButton(
                        onClick = { vm.toggleFavorite(e) },
                        modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f),
                    ) {
                        Icon(if (inList) Icons.Filled.Check else Icons.Filled.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Ma liste")
                    }
                    FilledTonalButton(
                        onClick = {
                            val known = TrailerFinder.youtubeId(details?.trailer)
                            if (known != null) TrailerActivity.start(ctx, known)
                            else scope.launch {
                                Toast.makeText(ctx, "Recherche de la bande-annonce…", Toast.LENGTH_SHORT).show()
                                val found = TrailerFinder.find(ctx, e.key, e.title, details?.year)
                                if (found != null) TrailerActivity.start(ctx, found)
                                else Toast.makeText(ctx, "Aucune bande-annonce trouvée pour ce titre.", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f),
                    ) {
                        Text("▶  Bande-annonce")
                    }
                }
                if (movieProgress != null) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { movieProgress }, color = Accent, trackColor = Color(0x33FFFFFF),
                        modifier = Modifier.fillMaxWidth(0.5f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                }
                details?.plot?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(it, color = Color(0xFFDADAE0), style = MaterialTheme.typography.bodyMedium)
                }
                val d = details
                if (d != null && (d.cast.isNotEmpty() || d.director != null || d.genre != null)) {
                    Spacer(Modifier.height(12.dp))
                    if (d.cast.isNotEmpty()) InfoLine("Avec", d.cast.take(6).joinToString(", "))
                    d.director?.let { InfoLine("Réalisation", it) }
                    d.genre?.let { InfoLine("Genres", it) }
                }
                error?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        val cast = details?.cast.orEmpty()
        if (cast.isNotEmpty()) {
            item {
                Text(
                    "Distribution", color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = hPad(), top = 22.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad(), vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (tv) 22.dp else 14.dp),
                ) {
                    items(cast) { name -> ActorCard(name, if (tv) 96.dp else 72.dp) }
                }
            }
        }

        if (isSeries) {
            when {
                eps == null && error == null -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                }
                eps != null && eps.isEmpty() -> item {
                    Text("Aucun épisode trouvé.", modifier = Modifier.padding(hPad()))
                }
                eps != null -> {
                    val seasons = eps.map { it.season }.distinct().sorted()
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = hPad(), vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(seasons) { s ->
                                FilterChip(
                                    selected = season == s, onClick = { season = s },
                                    label = { Text("Saison $s") },
                                    modifier = Modifier.focusGlow(RoundedCornerShape(8.dp), 1.05f),
                                )
                            }
                        }
                    }
                    seasonInfos.firstOrNull { it.number == season }?.overview?.let { ov ->
                        item {
                            Text(ov, color = Color(0xFFB3B3B3), style = MaterialTheme.typography.bodyMedium, maxLines = 3,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = hPad()).padding(bottom = 8.dp))
                        }
                    }
                    val list = eps.filter { it.season == season }
                    itemsIndexed(list, key = { _, ep -> ep.id }) { i, ep ->
                        EpisodeRow(ep, e.logo, vm.progress(ep.url)) { playEpisodes(list, i) }
                    }
                }
            }
        }

        // Titres du même style (Netflix : « Titres similaires »)
        item {
            val similar = remember(e.key, details) { vm.similar(e) }
            Spacer(Modifier.height(12.dp))
            Rail("Titres similaires", similar, { other, _ -> onOpen(other) }) { o -> o.url?.let { vm.progress(it) } }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFF777777))) { append("$label : ") }
            append(value)
        },
        color = Color(0xFFDADADA), style = MaterialTheme.typography.bodyMedium,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

/** Vignette d'acteur : initiales sur un fond dont la teinte dépend du nom. */
@Composable
private fun ActorCard(name: String, size: Dp) {
    val hue = (name.hashCode() and 0x7fffffff) % 360
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
    val ctx = LocalContext.current
    var photo by remember(name) { mutableStateOf<String?>(null) }
    LaunchedEffect(name) { photo = ActorPhotos.get(ctx, name) }
    Column(Modifier.width(size + 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color.hsl(hue.toFloat(), 0.35f, 0.32f), Color.hsl(((hue + 40) % 360).toFloat(), 0.35f, 0.16f)))),
            contentAlignment = Alignment.Center,
        ) {
            // Initiales en attendant la photo (ou si aucune photo n'est trouvée)
            Text(initials, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            if (photo != null) {
                AsyncImage(
                    model = photo, contentDescription = name, contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            name, color = Color(0xFFCFCFCF), style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}



@Composable
private fun EpisodeRow(ep: Episode, fallback: String?, progress: Float?, onClick: () -> Unit) {
    val tv = LocalIsTv.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = hPad(), vertical = 6.dp)
            .focusGlow(RoundedCornerShape(10.dp), 1.02f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(if (tv) 200.dp else 140.dp).aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E1E26)),
        ) {
            AsyncImage(
                model = ep.image ?: fallback, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Icon(
                Icons.Filled.PlayArrow, null, tint = Color.White,
                modifier = Modifier.align(Alignment.Center).background(Color(0x88000000), RoundedCornerShape(50)).padding(6.dp),
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress }, color = Accent, trackColor = Color(0x66FFFFFF),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (ep.number > 0) "${ep.number}. ${cleanTitle(ep.title)}" else cleanTitle(ep.title),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false),
                )
                ep.duration?.let {
                    Spacer(Modifier.width(10.dp))
                    Text(it.removePrefix("00:"), color = Color(0xFF9A9A9A), style = MaterialTheme.typography.bodySmall)
                }
            }
            ep.plot?.let {
                Text(it, color = Color(0xFFB3B3B3), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** Badges techniques façon Netflix : 4K, HDR, 5.1… */
@Composable
fun TechBadges(tags: List<String>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { t ->
            Text(
                t, color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
