package fr.perso.kanape

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Une émission du programme TV. Heures en millisecondes. */
data class Program(val title: String, val desc: String, val start: Long, val end: Long) {
    fun isNow(t: Long) = t in start until end
    fun progress(t: Long) = ((t - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

/**
 * Programme TV (EPG) fourni par le serveur Xtream (`get_short_epg`), chargé chaîne par chaîne,
 * à la demande, jamais plus de 4 à la fois, et gardé 20 minutes en mémoire.
 */
object Epg {
    @Volatile
    var account: Account.Xtream? = null
        set(v) { if (v != field) synchronized(cache) { cache.clear() }; field = v }

    private val cache = HashMap<String, Pair<Long, List<Program>>>()
    private val limiter = Semaphore(4)

    val available: Boolean get() = account != null

    fun cached(streamId: String, full: Boolean = false): List<Program>? =
        synchronized(cache) { cache[if (full) "full:$streamId" else streamId]?.second }

    /**
     * [full] = programme complet, passé compris (chaînes avec replay) ; sinon émission en cours et suivantes.
     */
    suspend fun get(streamId: String, full: Boolean = false): List<Program> {
        val acc = account ?: return emptyList()
        val now = System.currentTimeMillis()
        val key = if (full) "full:$streamId" else streamId
        synchronized(cache) {
            cache[key]?.let { (at, list) ->
                val stillValid = list.isEmpty() || list.last().end > now + 60 * 60_000
                if (now - at < 20 * 60_000 && stillValid) return list
            }
        }
        val list = withContext(Dispatchers.IO) {
            limiter.withPermit {
                runCatching {
                    if (full) XtreamApi(acc).fullEpg(streamId).ifEmpty { XtreamApi(acc).shortEpg(streamId, 14) }
                    else XtreamApi(acc).shortEpg(streamId, 14)
                }.getOrDefault(emptyList())
            }
        }
        synchronized(cache) { cache[key] = now to list }
        return list
    }

    /** Identifiant de chaîne à partir d'une clé « LIVE:123 ». */
    fun idOf(key: String?): String? = key?.takeIf { it.startsWith("LIVE:") }?.removePrefix("LIVE:")
}

fun List<Program>.nowAndNext(t: Long): Pair<Program?, Program?> {
    val i = indexOfFirst { it.isNow(t) }
    return if (i >= 0) this[i] to getOrNull(i + 1) else null to firstOrNull { it.start > t }
}

private val HHMM = SimpleDateFormat("HH:mm", Locale.FRANCE)
fun hhmm(t: Long): String = synchronized(HHMM) { HHMM.format(Date(t)) }

/** Heure actuelle, mise à jour toutes les 30 secondes. */
@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(30_000); value = System.currentTimeMillis() }
    }
    return now
}

/** Programme d'une chaîne (vide si le fournisseur n'en donne pas ou pour une playlist M3U). */
@Composable
fun rememberEpg(streamId: String?, full: Boolean = false): List<Program> {
    var list by remember(streamId, full) { mutableStateOf(streamId?.let { Epg.cached(it, full) } ?: emptyList()) }
    LaunchedEffect(streamId, full) { if (streamId != null && Epg.available) list = Epg.get(streamId, full) }
    return list
}

/** L'émission est-elle encore disponible en replay sur cette chaîne ? */
fun Entry.canReplay(p: Program, now: Long): Boolean =
    archiveDays > 0 && p.end <= now && p.start >= now - archiveDays * 24L * 3_600_000L

/** Barre de progression fine de l'émission en cours. */
@Composable
fun EpgBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Accent))
    }
}

/** Encadré « En ce moment / Ensuite » avec le descriptif, utilisé dans Direct. */
@Composable
fun NowNextPanel(channel: Entry?, modifier: Modifier = Modifier) {
    val now = rememberNow()
    val epg = rememberEpg(if (Epg.available) channel?.id else null)
    val (cur, next) = epg.nowAndNext(now)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C1C1C)).padding(16.dp)) {
        Box(
            Modifier.size(width = 128.dp, height = 72.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(channel?.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.padding(8.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(channel?.title.orEmpty(), color = Color(0xFFB3B3B3), fontSize = 14.sp, maxLines = 1)
            if (cur == null && next == null) {
                Text(
                    if (Epg.available) "Pas de programme disponible pour cette chaîne." else "Le programme TV n'est disponible qu'avec un compte Xtream.",
                    color = Color(0xFF8A8A8A), fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
            cur?.let { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("EN DIRECT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Accent).padding(horizontal = 5.dp, vertical = 1.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${hhmm(p.start)} – ${hhmm(p.end)}", color = Color(0xFFB3B3B3), fontSize = 13.sp)
                }
                Text(p.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                EpgBar(p.progress(now), Modifier.fillMaxWidth(0.6f).padding(vertical = 5.dp))
                if (p.desc.isNotBlank()) Text(p.desc, color = Color(0xFFD0D0D0), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            next?.let { p ->
                Text(
                    "Ensuite  ${hhmm(p.start)}  ·  ${p.title}", color = Color(0xFF9A9A9A), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
