package fr.perso.kanape

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Boutons façon Netflix

/**
 * Bouton rectangulaire façon Netflix.
 * Sur TV : gris translucide, devient blanc quand il est sélectionné.
 * Sur téléphone : blanc si `primary`, sinon gris.
 */
@Composable
fun NfButton(
    text: String,
    icon: ImageVector?,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tv = LocalIsTv.current
    var focused by remember { mutableStateOf(false) }
    val white = if (tv) focused else primary
    val s by animateFloatAsState(if (focused) 1.06f else 1f, label = "nfButton")
    val fg = if (white) Color.Black else Color.White
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { scaleX = s; scaleY = s }
            .clip(RoundedCornerShape(6.dp))
            .background(if (white) Color.White else Color(0xB36D6D6E))
            .clickable(onClick = onClick)
            .padding(horizontal = if (tv) 26.dp else 18.dp, vertical = if (tv) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(if (tv) 26.dp else 22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = if (tv) 18.sp else 16.sp, maxLines = 1)
    }
}

/** Bouton rond (Ma liste, Recommencer…) façon Netflix. */
@Composable
fun NfRoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tv = LocalIsTv.current
    var focused by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (focused) 1.1f else 1f, label = "nfRound")
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { scaleX = s; scaleY = s }
            .size(if (tv) 50.dp else 44.dp)
            .clip(CircleShape)
            .background(if (focused) Color.White else Color(0x992A2A2A))
            .border(2.dp, if (focused) Color.White else Color(0xFFA3A3A3), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (focused) Color.Black else Color.White)
    }
}

/** Petite étiquette encadrée (16+, 4K…). */
@Composable
fun OutlineTag(text: String) {
    Text(
        text, color = Color(0xFFD2D2D2), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.border(1.dp, Color(0xFFA3A3A3), RoundedCornerShape(2.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
fun RedTag(text: String) {
    Text(
        text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, letterSpacing = 0.5.sp,
        modifier = Modifier.background(Accent, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

fun isRecent(e: Entry) = e.added > 0 && System.currentTimeMillis() - e.added < 10 * 86_400_000L

fun ageLabel(age: String?): String? =
    age?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it.first().isDigit()) "${it.filter { c -> c.isDigit() }}+" else it }

// ---------------------------------------------------------------- Mise en avant du titre sélectionné

/** Appelé par les cartes quand elles reçoivent le focus (pour mettre leur titre en grand, comme Netflix). */
val LocalSpotlight = staticCompositionLocalOf<((Entry) -> Unit)?> { null }

data class RailSpec(
    val title: String,
    val entries: List<Entry>,
    val top10: Boolean = false,
    val progress: ((Entry) -> Float?)? = null,
)

/**
 * Accueil Fire TV façon Netflix :
 * - en haut, la grande affiche avec Lecture / Plus d'infos / Ma liste ;
 * - dès qu'on descend dans les rangées, le haut de l'écran présente le titre sélectionné
 *   (image, titre, infos, résumé) et les rangées restent en bas ;
 * - ▲ depuis la première rangée remonte sur la grande affiche.
 */
@Composable
fun TvBrowse(
    vm: AppViewModel,
    featured: Entry?,
    rails: List<RailSpec>,
    open: (Entry, List<Entry>) -> Unit,
    listState: LazyListState,
    initialFocus: InitialFocus,
    notice: String? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mem = LocalFocusMemory.current
    var hero by remember { mutableStateOf(featured != null && (mem?.heroMode ?: true)) }
    fun setHero(v: Boolean) { hero = v; mem?.heroMode = v }
    var spot by remember { mutableStateOf<Entry?>(null) }
    var backToHero by remember { mutableIntStateOf(0) }
    var focusedRow by remember { mutableIntStateOf(-1) }
    val playFocus = remember { FocusRequester() }

    val shown = if (hero || spot == null) featured else spot
    var details by remember { mutableStateOf<Details?>(null) }
    LaunchedEffect(shown?.key) {
        val s = shown ?: run { details = null; return@LaunchedEffect }
        if (s.kind == Kind.LIVE) { details = null; return@LaunchedEffect }
        // Fiche déjà connue : affichée tout de suite ; sinon on attend que la sélection se pose
        details = vm.cachedDetails(s)
        if (details != null) return@LaunchedEffect
        if (!hero) delay(180)
        details = runCatching { vm.details(s) }.getOrNull()
    }

    // Focus initial sur « Lecture », une seule fois
    LaunchedEffect(Unit) {
        if (hero && !initialFocus.done && mem?.key == null) {
            delay(150)
            initialFocus.done = true
            runCatching { playFocus.requestFocus() }
        }
    }
    // ▲ depuis la première rangée : retour sur la grande affiche
    LaunchedEffect(backToHero) {
        if (backToHero > 0) {
            listState.scrollToItem(0)
            delay(80)
            runCatching { playFocus.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(Night)) {
        // Image du titre en avant, à droite, fondue dans le noir
        Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).fillMaxHeight(0.78f)) {
            Crossfade(targetState = details?.backdrop ?: shown?.logo, label = "backdrop") { url ->
                if (url != null) {
                    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Night, 0.35f to Color(0xCC141414), 0.7f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Night)))
        }

        Column(Modifier.fillMaxSize()) {
            val headerH by animateDpAsState(if (hero) 400.dp else 270.dp, label = "header")
            Box(Modifier.fillMaxWidth().height(headerH)) {
                if (shown != null) {
                    Spotlight(vm, shown, details, hero, playFocus, notice,
                        onPlay = {
                            if (shown.kind == Kind.LIVE) open(shown, emptyList())
                            else if (shown.url != null) ctx.playEntry(shown) else open(shown, emptyList())
                        },
                        onInfo = { open(shown, emptyList()) })
                }
            }
            CompositionLocalProvider(LocalSpotlight provides { e -> spot = e; if (hero) setHero(false) }) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                        if (!hero && featured != null && focusedRow == 0 &&
                            ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp
                        ) {
                            setHero(true); backToHero++; true
                        } else false
                    },
                    contentPadding = PaddingValues(bottom = 60.dp),
                ) {
                    itemsIndexed(rails, key = { i, r -> "$i|${r.title}" }) { i, r ->
                        Box(Modifier.onFocusChanged {
                            if (it.hasFocus && focusedRow != i) {
                                focusedRow = i
                                // Comme Netflix : la rangée sélectionnée se cale en haut, rien de coupé au-dessus
                                scope.launch { listState.animateScrollToItem(i) }
                            }
                        }) {
                            if (r.top10) Top10Rail(r.title, r.entries, open)
                            else Rail(r.title, r.entries, open, r.progress ?: { _: Entry -> null })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spotlight(
    vm: AppViewModel,
    e: Entry,
    d: Details?,
    hero: Boolean,
    playFocus: FocusRequester,
    notice: String?,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
) {
    Column(
        Modifier.padding(start = 48.dp, top = if (hero) 48.dp else 34.dp, end = 48.dp).widthIn(max = 620.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hero) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoMark(22.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    when (e.kind) { Kind.SERIES -> "SÉRIE"; Kind.LIVE -> "DIRECT"; else -> "FILM" },
                    color = Color(0xFFD2D2D2), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp,
                )
            }
        }
        Text(
            e.title.uppercase(), fontFamily = Brand, color = Color.White,
            fontSize = if (hero) 58.sp else 42.sp, lineHeight = if (hero) 60.sp else 44.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (e.kind == Kind.LIVE) {
            LiveSpot(e)
        } else {
            MetaRow(e, d)
            d?.plot?.let {
                Text(it, color = Color(0xFFE5E5E5), fontSize = 17.sp, lineHeight = 24.sp,
                    maxLines = if (hero) 3 else 2, overflow = TextOverflow.Ellipsis)
            }
            if (!hero) d?.genre?.let { Text(it, color = Color(0xFFA3A3A3), fontSize = 14.sp, maxLines = 1) }
        }
        if (hero) {
            if (notice != null) RedTag(notice)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                NfButton("Lecture", Icons.Filled.PlayArrow, primary = true,
                    modifier = Modifier.focusRequester(playFocus).rememberFocus("hero-play"), onClick = onPlay)
                if (e.kind != Kind.LIVE) NfButton("Plus d'infos", Icons.Filled.Info, primary = false, onClick = onInfo)
                val inList = e.key in vm.favorites
                NfRoundButton(if (inList) Icons.Filled.Check else Icons.Filled.Add, "Ma liste") { vm.toggleFavorite(e) }
            }
        }
    }
}

@Composable
fun MetaRow(e: Entry, d: Details?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (isRecent(e)) RedTag(if (e.kind == Kind.SERIES) "NOUVEL ÉPISODE" else "NOUVEAU")
        d?.year?.let { Text(it, color = Color(0xFFD2D2D2), fontSize = 15.sp) }
        ageLabel(d?.age)?.let { OutlineTag(it) }
        d?.duration?.let { Text(it, color = Color(0xFFD2D2D2), fontSize = 15.sp, maxLines = 1) }
        (d?.rating ?: e.rating.takeIf { it > 0f }?.let { "%.1f".format(it) })?.let {
            Text("★ $it", color = Color(0xFF46D369), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        d?.tech?.take(3)?.forEach { OutlineTag(it) }
    }
}

@Composable
private fun LiveSpot(e: Entry) {
    val now = rememberNow()
    val (cur, next) = rememberEpg(Epg.idOf(e.key)).nowAndNext(now)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RedTag("EN DIRECT")
        if (e.num > 0) OutlineTag("N° ${e.num}")
        if (cur != null) Text("${hhmm(cur.start)} – ${hhmm(cur.end)}", color = Color(0xFFD2D2D2), fontSize = 15.sp)
    }
    if (cur != null) {
        Text(cur.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        EpgBar(cur.progress(now), Modifier.fillMaxWidth(0.6f))
        if (cur.desc.isNotBlank()) Text(cur.desc, color = Color(0xFFE5E5E5), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    next?.let { Text("Ensuite à ${hhmm(it.start)} · ${it.title}", color = Color(0xFFA3A3A3), fontSize = 14.sp, maxLines = 1) }
}

// ---------------------------------------------------------------- Top 10

/** Rangée « Top 10 » avec les grands chiffres en contour, comme Netflix. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Top10Rail(title: String, entries: List<Entry>, onOpen: (Entry, List<Entry>) -> Unit) {
    val list = entries.take(10)
    if (list.isEmpty()) return
    val tv = LocalIsTv.current
    val pad = hPad()
    val posterW = if (tv) 128.dp else 96.dp
    val numSize = if (tv) 170.sp else 120.sp
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(cleanRailTitle(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = pad, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tv) 12.dp else 6.dp),
        ) {
            itemsIndexed(list, key = { _, e -> e.key }) { i, e ->
                Box(Modifier.width(posterW + if (tv) 92.dp else 66.dp).height(posterW * 1.5f)) {
                    Text(
                        "${i + 1}", fontFamily = Brand, fontSize = numSize, lineHeight = numSize,
                        color = Color(0xFF6A6A6A), maxLines = 1,
                        style = TextStyle(drawStyle = Stroke(width = if (tv) 6f else 4f)),
                        modifier = Modifier.align(Alignment.BottomStart).offset(y = if (tv) 22.dp else 16.dp),
                    )
                    Box(Modifier.align(Alignment.BottomEnd)) {
                        PosterCard(e, posterW, null, "$title|${e.key}", showTitle = false) { onOpen(e, list) }
                    }
                }
            }
        }
    }
}


/** Nom de catégorie sans les étiquettes du fournisseur : « SRS - DISNEY+ KIDS (FR) » → « Disney+ Kids ». */
fun cleanRailTitle(raw: String): String {
    var t = raw.trim()
    t = t.replace(Regex("^(?:[A-Z0-9]{2,5}\\s*[-|:]\\s*)+"), "")
    t = t.replace(Regex("\\s*[\\[(](?:FR|EN|VF|VO|VOST|VOSTFR|MULTI|FRENCH)[\\])]\\s*$", RegexOption.IGNORE_CASE), "")
    t = t.trim().ifEmpty { raw.trim() }
    // TOUT EN MAJUSCULES → Première lettre de chaque mot en capitale
    if (t.any { it.isLetter() } && t == t.uppercase()) {
        t = t.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
    return t
}
