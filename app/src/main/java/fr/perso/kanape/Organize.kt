package fr.perso.kanape

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Écran « Organiser » du Direct : on range les catégories et les chaînes dans l'ordre voulu.
 * Télécommande : OK prend l'élément, ▲▼ le déplacent, OK le pose. Retour quitte.
 * Téléphone : flèches ▲▼ sur chaque ligne.
 * L'ordre est propre à chaque compte et sert aussi au zapping.
 */
@Composable
fun OrganizeLive(
    vm: AppViewModel,
    cats: List<Category>,
    channelsOf: (String) -> List<Entry>,
    startCat: String,
    onDone: () -> Unit,
) {
    val tv = LocalIsTv.current
    var cat by remember { mutableStateOf(startCat) }
    var phoneTab by remember { mutableStateOf(0) } // téléphone : 0 = catégories, 1 = chaînes
    val catItems = cats.map { it.id to it.name }
    val chans = channelsOf(cat)
    val chanItems = chans.map { it.key to it.title }
    val catName = cats.firstOrNull { it.id == cat }?.name ?: ""

    BackHandler { onDone() }

    Column(Modifier.fillMaxSize().then(if (tv) Modifier.padding(top = 24.dp) else Modifier.statusBarsPadding().padding(top = 56.dp))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Organiser le Direct", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (tv) 26.sp else 20.sp)
                Text(
                    if (tv) "OK : prendre ou poser · ▲▼ : déplacer · Retour : terminer"
                    else "Flèches ▲▼ pour déplacer. L'ordre sert aussi au zapping.",
                    color = Color(0xFFA3A3A3), fontSize = 14.sp,
                )
            }
            NfButton("Terminé", null, primary = true, onClick = onDone)
        }
        if (tv) {
            Row(Modifier.fillMaxSize()) {
                ReorderableList(
                    "Catégories", catItems, selected = cat,
                    onSelect = { cat = it },
                    onMove = { from, to -> vm.moveInOrder("livecats", catItems.map { it.first }, from, to) },
                    onReset = { vm.resetOrder("livecats") },
                    focusFirst = true,
                    modifier = Modifier.width(340.dp).fillMaxHeight(),
                )
                ReorderableList(
                    "Chaînes · $catName", chanItems, selected = null,
                    onSelect = null,
                    onMove = { from, to -> vm.moveInOrder("chan:$cat", chanItems.map { it.first }, from, to) },
                    onReset = { vm.resetOrder("chan:$cat") },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Catégories", "Chaînes").forEachIndexed { i, l ->
                    val sel = phoneTab == i
                    Text(
                        l, color = if (sel) Color.Black else Color.White, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) Color.White else Color(0xFF2A2A2A))
                            .clickable { phoneTab = i }.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            if (phoneTab == 0) {
                ReorderableList(
                    "Touchez une catégorie pour ranger ses chaînes", catItems, selected = cat,
                    onSelect = { cat = it; phoneTab = 1 },
                    onMove = { from, to -> vm.moveInOrder("livecats", catItems.map { it.first }, from, to) },
                    onReset = { vm.resetOrder("livecats") },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ReorderableList(
                    "Chaînes · $catName", chanItems, selected = null, onSelect = null,
                    onMove = { from, to -> vm.moveInOrder("chan:$cat", chanItems.map { it.first }, from, to) },
                    onReset = { vm.resetOrder("chan:$cat") },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Liste dont on peut changer l'ordre, à la télécommande comme au doigt. */
@Composable
fun ReorderableList(
    title: String,
    items: List<Pair<String, String>>,
    selected: String?,
    onSelect: ((String) -> Unit)?,
    onMove: (Int, Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    focusFirst: Boolean = false,
) {
    val tv = LocalIsTv.current
    var moving by remember { mutableStateOf<String?>(null) }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    if (focusFirst && tv) LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    // Retour pendant un déplacement : on pose l'élément au lieu de quitter
    BackHandler(enabled = moving != null) { moving = null }

    Column(modifier.padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                "Ordre d'origine", color = Color(0xFFA3A3A3), fontSize = 13.sp,
                modifier = Modifier.focusGlow(RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
                    .clickable { moving = null; onReset() }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Aucune chaîne", color = Color(0xFFA3A3A3)) }
            return@Column
        }
        LazyColumn(state = state, contentPadding = PaddingValues(vertical = 6.dp)) {
            itemsIndexed(items, key = { _, it -> it.first }) { i, (key, label) ->
                val isMoving = moving == key
                var focused by remember { mutableStateOf(false) }
                fun move(d: Int) {
                    val to = i + d
                    if (to !in items.indices) return
                    onMove(i, to)
                    scope.launch {
                        val vis = state.layoutInfo.visibleItemsInfo
                        val firstVis = vis.firstOrNull()?.index ?: 0
                        val lastVis = vis.lastOrNull()?.index ?: 0
                        if (to <= firstVis || to >= lastVis) state.animateScrollToItem((to - 3).coerceAtLeast(0))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                        .onPreviewKeyEvent { ev ->
                            if (!isMoving) return@onPreviewKeyEvent false
                            when (ev.key) {
                                Key.DirectionUp -> { if (ev.type == KeyEventType.KeyDown) move(-1); true }
                                Key.DirectionDown -> { if (ev.type == KeyEventType.KeyDown) move(1); true }
                                Key.DirectionLeft, Key.DirectionRight -> true   // on reste sur l'élément tant qu'il n'est pas posé
                                else -> false
                            }
                        }
                        .onFocusChanged { focused = it.isFocused; if (it.isFocused && tv && moving == null) onSelect?.invoke(key) }
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                isMoving -> Accent
                                focused -> Color.White
                                key == selected -> Color(0xFF2A2A2A)
                                else -> Color(0xFF181818)
                            }
                        )
                        .clickable {
                            if (tv) moving = if (isMoving) null else key
                            else onSelect?.invoke(key)
                        }
                        .padding(start = 14.dp, end = if (tv) 14.dp else 4.dp, top = if (tv) 10.dp else 4.dp, bottom = if (tv) 10.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", color = if (focused && !isMoving) Color(0xFF555555) else Color(0xFF8A8A8A),
                        fontSize = 13.sp, modifier = Modifier.width(40.dp))
                    Text(
                        (if (isMoving) "↕  " else "") + label,
                        color = if (focused && !isMoving) Color.Black else Color.White,
                        fontWeight = if (isMoving || key == selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (!tv) {
                        IconButton(onClick = { move(-1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Monter", tint = Color.White) }
                        IconButton(onClick = { move(1) }, enabled = i < items.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Descendre", tint = Color.White) }
                    } else if (isMoving) {
                        Spacer(Modifier.width(8.dp))
                        Text("OK pour poser", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
