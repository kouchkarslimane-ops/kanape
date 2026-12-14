package fr.perso.kanape

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage

// ---------------------------------------------------------------- Thème

// Palette Netflix
val Accent = Color(0xFFE50914)   // rouge
val Night = Color(0xFF141414)    // fond
val Panel = Color(0xFF181818)    // cartes, panneaux
val Muted = Color(0xFF808080)    // texte secondaire

/** Police du logotype (Anton, licence libre SIL OFL, incluse dans l'app). */
val Brand = FontFamily(Font(R.font.anton))

@Composable
fun KanapeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            secondaryContainer = Color(0xB36D6D6E),
            onSecondaryContainer = Color.White,
            background = Night,
            onBackground = Color.White,
            surface = Panel,
            onSurface = Color.White,
            surfaceVariant = Color(0xFF2F2F2F),
            onSurfaceVariant = Color(0xFFB3B3B3),
            surfaceContainer = Panel,
            surfaceContainerHigh = Color(0xFF232323),
            error = Color(0xFFFF4D57),
        ),
        content = content,
    )
}

// ---------------------------------------------------------------- Téléviseur ?

val LocalIsTv = staticCompositionLocalOf { false }

fun isTvDevice(ctx: Context): Boolean {
    val pm = ctx.packageManager
    val ui = ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        pm.hasSystemFeature("amazon.hardware.fire_tv")
}

/** Marge horizontale des écrans. */
@Composable
fun hPad(): Dp = if (LocalIsTv.current) 48.dp else 16.dp

// ---------------------------------------------------------------- Mise en avant au focus (télécommande)

/**
 * Agrandit l'élément et l'entoure de blanc quand la télécommande est dessus.
 * À placer AVANT `clickable` dans la chaîne de modifiers.
 */
@Composable
fun Modifier.focusGlow(shape: Shape = RoundedCornerShape(8.dp), scale: Float = 1.08f): Modifier {
    var focused by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (focused) scale else 1f, label = "focusScale")
    return this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .zIndex(if (focused) 1f else 0f)
        .graphicsLayer { scaleX = s; scaleY = s }
        .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
}

// ---------------------------------------------------------------- Mémoire du focus (Fire TV)

/**
 * Retient, pour une section, l'élément sélectionné et l'affiche mise en avant,
 * pour revenir exactement au même endroit après une fiche ou un film.
 */
class FocusMemory {
    var key: String? = null
    var featuredKey: String? = null
    /** Fire TV : grande affiche affichée (true) ou rangées parcourues (false). */
    var heroMode: Boolean = true
    val requester = androidx.compose.ui.focus.FocusRequester()
}

val LocalFocusMemory = staticCompositionLocalOf<FocusMemory?> { null }

/** À placer avant focusGlow/clickable : mémorise l'élément quand il est sélectionné. */
@Composable
fun Modifier.rememberFocus(id: String): Modifier {
    val mem = LocalFocusMemory.current ?: return this
    return this
        .then(if (mem.key == id) Modifier.focusRequester(mem.requester) else Modifier)
        .onFocusChanged { if (it.isFocused) mem.key = id }
}

// ---------------------------------------------------------------- Cartes

@Composable
fun PosterCard(e: Entry, width: Dp, progress: Float?, id: String = e.key, showTitle: Boolean = true, onClick: () -> Unit) {
    val spot = LocalSpotlight.current
    Column(Modifier.width(width)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .rememberFocus(id)
                .onFocusChanged { if (it.isFocused) spot?.invoke(e) }
                .focusGlow()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick),
        ) {
            if (e.logo == null) {
                Text(
                    e.title, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                )
            }
            AsyncImage(
                model = e.logo, contentDescription = e.name, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = Accent, trackColor = Color(0x66FFFFFF),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                )
            } else if (e.added > 0 && System.currentTimeMillis() - e.added < 10 * 86_400_000L) {
                // Ruban rouge façon Netflix
                Text(
                    if (e.kind == Kind.SERIES) "Nouvel épisode" else "Nouveau",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Accent, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (showTitle && spot == null) {
            Spacer(Modifier.height(6.dp))
            Text(
                e.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ChannelCard(e: Entry, width: Dp, id: String = e.key, onClick: () -> Unit) {
    val spot = LocalSpotlight.current
    Column(Modifier.width(width)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .rememberFocus(id)
                .onFocusChanged { if (it.isFocused) spot?.invoke(e) }
                .focusGlow()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E1E26))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (e.logo == null) {
                Text(e.title, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(8.dp))
            }
            AsyncImage(
                model = e.logo, contentDescription = e.name, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(14.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            e.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Rangée horizontale façon Netflix. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun Rail(
    title: String,
    entries: List<Entry>,
    onOpen: (Entry, List<Entry>) -> Unit,
    progressOf: (Entry) -> Float? = { null },
) {
    if (entries.isEmpty()) return
    val tv = LocalIsTv.current
    val pad = hPad()
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(
            cleanRailTitle(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.padding(horizontal = pad, vertical = 4.dp),
        )
        LazyRow(
            // En revenant sur une rangée, on retrouve l'affiche où l'on était (comme Netflix)
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = pad, vertical = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(if (tv) 16.dp else 8.dp),
        ) {
            items(entries, key = { it.key }) { e ->
                if (e.kind == Kind.LIVE) {
                    ChannelCard(e, if (tv) 200.dp else 150.dp, "$title|${e.key}") { onOpen(e, entries) }
                } else {
                    PosterCard(e, if (tv) 140.dp else 108.dp, progressOf(e), "$title|${e.key}") { onOpen(e, entries) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Logo

@Composable
fun Wordmark(size: TextUnit = 28.sp, modifier: Modifier = Modifier) {
    Text(
        "KANAPÉ", color = Accent, fontFamily = Brand, fontSize = size,
        letterSpacing = (size.value * 0.04f).sp, modifier = modifier,
    )
}

@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo_mark), contentDescription = "Kanapé", modifier = modifier.size(size))
}

@Composable
fun Lockup(height: Dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LogoMark(height)
        Spacer(Modifier.width(height * 0.18f))
        Wordmark((height.value * 0.78f).sp)
    }
}
