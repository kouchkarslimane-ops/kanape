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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage

// ---------------------------------------------------------------- Thème

val Accent = Color(0xFFE8743B)   // orange « cuir de canapé »
val Night = Color(0xFF0B0B0F)

@Composable
fun KanapeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            secondaryContainer = Color(0xFF4A2A1A),
            onSecondaryContainer = Color.White,
            background = Night,
            surface = Color(0xFF141419),
            surfaceVariant = Color(0xFF23232B),
            surfaceContainer = Color(0xFF141419),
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

// ---------------------------------------------------------------- Cartes

@Composable
fun PosterCard(e: Entry, width: Dp, progress: Float?, onClick: () -> Unit) {
    Column(Modifier.width(width)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .focusGlow()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick),
        ) {
            if (e.logo == null) {
                Text(
                    e.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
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
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            e.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ChannelCard(e: Entry, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .focusGlow()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E1E26))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (e.logo == null) {
                Text(e.name, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(8.dp))
            }
            AsyncImage(
                model = e.logo, contentDescription = e.name, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(14.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            e.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Rangée horizontale façon Netflix. */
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
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = pad, vertical = 4.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = pad, vertical = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(if (tv) 16.dp else 8.dp),
        ) {
            items(entries, key = { it.key }) { e ->
                if (e.kind == Kind.LIVE) {
                    ChannelCard(e, if (tv) 200.dp else 150.dp) { onOpen(e, entries) }
                } else {
                    PosterCard(e, if (tv) 140.dp else 108.dp, progressOf(e)) { onOpen(e, entries) }
                }
            }
        }
    }
}
