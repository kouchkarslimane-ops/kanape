package fr.perso.kanape

import android.content.Context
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Racine

@Composable
fun App(vm: AppViewModel = viewModel()) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    // Logo animé à l'ouverture ; la liste se charge pendant ce temps, en dessous.
    var showSplash by rememberSaveable { mutableStateOf(true) }
    Box(Modifier.fillMaxSize()) {
        val lib = vm.library
        when {
            vm.account == null -> LoginScreen(vm)
            lib == null -> LoadingOrError(vm)
            else -> HomeRoot(vm, lib)
        }
        if (showSplash) SplashScreen(onDone = { showSplash = false })
    }
}

@Composable
private fun LoadingOrError(vm: AppViewModel) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("Kanapé", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = Accent)
            Spacer(Modifier.height(24.dp))
            if (vm.loading) {
                CircularProgressIndicator(color = Accent)
                Spacer(Modifier.height(16.dp))
                Text("On prépare ton canapé…")
            } else {
                Text(vm.error ?: "Erreur", color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { vm.reload() }, modifier = Modifier.focusGlow(scale = 1.05f)) { Text("Réessayer") }
                TextButton(onClick = { vm.logout() }) { Text("Changer de compte") }
            }
        }
    }
}

enum class Section(val label: String, val icon: ImageVector) {
    SEARCH("Recherche", Icons.Filled.Search),
    HOME("Accueil", Icons.Filled.Home),
    LIVE("Direct", Icons.Filled.PlayArrow),
    MOVIES("Films", Icons.Filled.Star),
    SERIES("Séries", Icons.AutoMirrored.Filled.List),
    MYLIST("Ma liste", Icons.Filled.Favorite),
}

/** Lance une chaîne en direct avec toute sa liste pour zapper. */
fun Context.playLive(lib: Library, target: Entry, list: List<Entry>) {
    val lives = list.filter { it.kind == Kind.LIVE && it.url != null }.ifEmpty { listOf(target) }
    val queue = lives.map { Playable(it.name, it.url!!, true, it.key, it.logo, lib.liveCatNames[it.categoryId] ?: it.categoryId) }
    play(queue, lives.indexOfFirst { it.key == target.key }.coerceAtLeast(0))
}

fun Context.playEntry(e: Entry) {
    val url = e.url ?: return
    play(listOf(Playable(e.name, url, false, e.key, e.logo)), 0)
}

@Composable
private fun HomeRoot(vm: AppViewModel, lib: Library) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var detail by remember { mutableStateOf<Entry?>(null) }

    val shown = detail
    if (shown != null) {
        BackHandler { detail = null }
        DetailScreen(vm, shown, onBack = { detail = null })
        return
    }
    BackHandler(enabled = section != Section.HOME) { section = Section.HOME }

    val open: (Entry, List<Entry>) -> Unit = { e, list ->
        if (e.kind == Kind.LIVE) ctx.playLive(lib, e, list) else detail = e
    }

    val content: @Composable () -> Unit = {
        when (section) {
            Section.HOME -> HomeFeed(vm, lib, open)
            Section.LIVE -> LiveScreen(vm, lib)
            Section.MOVIES -> Catalog(vm, lib.movies, lib.movieCats, "Films", open)
            Section.SERIES -> Catalog(vm, lib.series, lib.seriesCats, "Séries", open)
            Section.MYLIST -> MyList(vm, lib, open)
            Section.SEARCH -> SearchScreen(lib, open)
        }
    }

    if (tv) {
        // Fire TV : menu latéral à gauche, comme Netflix sur téléviseur
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            SideMenu(section, onSelect = { section = it }, onReload = { vm.reload() }, onLogout = { vm.logout() })
            Box(Modifier.weight(1f).fillMaxHeight()) {
                content()
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = Accent)
            }
        }
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF0E0E13)) {
                    Section.entries.filter { it != Section.SEARCH }.forEach { s ->
                        NavigationBarItem(
                            selected = section == s, onClick = { section = s },
                            icon = { Icon(s.icon, null) }, label = { Text(s.label, maxLines = 1) },
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(bottom = pad.calculateBottomPadding()).fillMaxSize()) {
                content()
                // Barre du haut transparente façon Netflix mobile
                Row(
                    Modifier.fillMaxWidth().background(
                        Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))
                    ).statusBarsPadding().padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Kanapé", color = Accent, fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { section = Section.SEARCH }) { Icon(Icons.Filled.Search, "Rechercher") }
                    IconButton(onClick = { vm.reload() }) { Icon(Icons.Filled.Refresh, "Actualiser") }
                    IconButton(onClick = { vm.logout() }) { Icon(Icons.AutoMirrored.Filled.ExitToApp, "Se déconnecter") }
                }
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding(), color = Accent)
            }
        }
    }
}

@Composable
private fun SideMenu(current: Section, onSelect: (Section) -> Unit, onReload: () -> Unit, onLogout: () -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(210.dp)
            .background(Brush.horizontalGradient(listOf(Color(0xFF060608), Color(0xFF0B0B0F))))
            .padding(vertical = 28.dp, horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "Kanapé", color = Accent, fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 12.dp, bottom = 24.dp),
        )
        Section.entries.forEach { s ->
            MenuItem(s.label, s.icon, selected = s == current) { onSelect(s) }
        }
        Spacer(Modifier.weight(1f))
        MenuItem("Actualiser", Icons.Filled.Refresh, selected = false, onClick = onReload)
        MenuItem("Déconnexion", Icons.AutoMirrored.Filled.ExitToApp, selected = false, onClick = onLogout)
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = when {
            focused -> Color.Black
            selected -> Color.White
            else -> Color(0xFF9A9AA5)
        }
        Icon(icon, null, tint = if (selected && !focused) Accent else c)
        Spacer(Modifier.width(14.dp))
        Text(label, color = c, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

// ---------------------------------------------------------------- Accueil

@Composable
private fun HomeFeed(vm: AppViewModel, lib: Library, open: (Entry, List<Entry>) -> Unit) {
    val favs = vm.favorites
    val recentEntries = remember(lib, vm.recent) { vm.recent.mapNotNull { lib.byKey[it] } }
    val continueWatching = recentEntries.filter { it.kind != Kind.LIVE }.take(20)
    val recentChannels = recentEntries.filter { it.kind == Kind.LIVE }.take(20)
    val myList = remember(lib, favs) { favs.mapNotNull { lib.byKey[it] }.filter { it.kind != Kind.LIVE } }
    val featured = remember(lib) {
        continueWatching.firstOrNull { it.logo != null }
            ?: (lib.movies + lib.series).filter { it.logo != null }.shuffled().firstOrNull()
    }
    val rails = remember(lib) { categoryRails(lib, perKind = 8) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { if (featured != null) Hero(vm, featured, open) else Spacer(Modifier.height(80.dp)) }
        item { Rail("Continuer à regarder", continueWatching, open) { e -> e.url?.let { vm.progress(it) } } }
        item { Rail("Tes chaînes récentes", recentChannels, open) }
        item { Rail("Ma liste", myList, open) }
        items(rails, key = { it.first }) { (title, entries) -> Rail(title, entries, open) }
    }
}

/** Alterne les rangées films / séries par catégorie. */
private fun categoryRails(lib: Library, perKind: Int): List<Pair<String, List<Entry>>> {
    fun build(entries: List<Entry>, cats: List<Category>, label: String): List<Pair<String, List<Entry>>> {
        val byCat = entries.groupBy { it.categoryId }
        return cats.mapNotNull { c -> byCat[c.id]?.let { "$label · ${c.name}" to it.take(50) } }.take(perKind)
    }
    val m = build(lib.movies, lib.movieCats, "Films")
    val s = build(lib.series, lib.seriesCats, "Séries")
    val out = mutableListOf<Pair<String, List<Entry>>>()
    for (i in 0 until maxOf(m.size, s.size)) {
        m.getOrNull(i)?.let { out += it }
        s.getOrNull(i)?.let { out += it }
    }
    return out.distinctBy { it.first }
}

/** Grande affiche en haut de l'écran, avec Lecture / Plus d'infos. */
@Composable
fun Hero(vm: AppViewModel, e: Entry, open: (Entry, List<Entry>) -> Unit) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    var details by remember(e.key) { mutableStateOf<Details?>(null) }
    LaunchedEffect(e.key) { details = vm.details(e) }
    val playFocus = remember { FocusRequester() }
    if (tv) LaunchedEffect(Unit) { delay(150); runCatching { playFocus.requestFocus() } }

    val inList = e.key in vm.favorites
    Box(Modifier.fillMaxWidth().height(if (tv) 360.dp else 480.dp)) {
        AsyncImage(
            model = details?.backdrop ?: e.logo, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color(0x33000000), 0.6f to Color(0x99000000), 1f to Night)
            )
        )
        if (tv) {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Night, 0.6f to Color.Transparent)))
        }
        Column(
            Modifier.align(if (tv) Alignment.BottomStart else Alignment.BottomCenter)
                .padding(horizontal = hPad(), vertical = 20.dp)
                .widthIn(max = 620.dp),
            horizontalAlignment = if (tv) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Text(
                e.name, style = if (tv) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White,
            )
            val meta = listOfNotNull(details?.year, details?.genre, details?.rating?.let { "★ $it" }).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(meta, color = Color(0xFFCFCFD6), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            if (tv) details?.plot?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFFE0E0E6), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { if (e.url != null) ctx.playEntry(e) else open(e, emptyList()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier.focusRequester(playFocus).focusGlow(RoundedCornerShape(50), 1.06f),
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Lecture", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = { vm.toggleFavorite(e) },
                    modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f),
                ) {
                    Icon(if (inList) Icons.Filled.Check else Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ma liste")
                }
                FilledTonalButton(
                    onClick = { open(e, emptyList()) },
                    modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f),
                ) {
                    Icon(Icons.Filled.Info, null)
                    if (tv) {
                        Spacer(Modifier.width(6.dp))
                        Text("Plus d'infos")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Films / Séries

@Composable
private fun Catalog(
    vm: AppViewModel,
    entries: List<Entry>,
    cats: List<Category>,
    label: String,
    open: (Entry, List<Entry>) -> Unit,
) {
    val featured = remember(entries) { entries.filter { it.logo != null }.shuffled().firstOrNull() }
    val rails = remember(entries, cats) {
        val byCat = entries.groupBy { it.categoryId }
        val known = cats.mapNotNull { c -> byCat[c.id]?.let { c.name to it } }
        val knownIds = cats.map { it.id }.toSet()
        val others = entries.filter { it.categoryId !in knownIds }
        if (others.isEmpty()) known else known + ("Autres" to others)
    }
    if (entries.isEmpty()) {
        EmptyMessage("Aucun contenu dans « $label » chez ton fournisseur.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { if (featured != null) Hero(vm, featured, open) else Spacer(Modifier.height(80.dp)) }
        items(rails, key = { it.first }) { (title, list) ->
            Rail(title, list, open) { e -> e.url?.let { vm.progress(it) } }
        }
    }
}

// ---------------------------------------------------------------- Direct

@Composable
private fun LiveScreen(vm: AppViewModel, lib: Library) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    val favs = vm.favorites
    var cat by rememberSaveable { mutableStateOf("__all") }
    val cats = remember(lib) {
        val used = lib.live.mapTo(HashSet()) { it.categoryId }
        listOf(Category("__fav", "★ Favoris"), Category("__all", "Toutes les chaînes")) +
            lib.liveCats.filter { it.id in used }
    }
    val channels = remember(lib, cat, favs) {
        when (cat) {
            "__fav" -> lib.live.filter { it.key in favs }
            "__all" -> lib.live
            else -> lib.live.filter { it.categoryId == cat }
        }
    }
    val wide = tv || LocalConfiguration.current.screenWidthDp >= 600

    val list: @Composable (Modifier) -> Unit = { mod ->
        if (channels.isEmpty()) {
            Box(mod, contentAlignment = Alignment.Center) {
                Text(
                    if (cat == "__fav") "Ajoute des chaînes en favori avec ♡" else "Aucune chaîne",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(mod, contentPadding = PaddingValues(vertical = 8.dp)) {
                itemsIndexed(channels, key = { _, c -> c.key }) { i, c ->
                    ChannelRow(i + 1, c, c.key in favs,
                        onClick = { ctx.playLive(lib, c, channels) },
                        onFav = { vm.toggleFavorite(c) })
                }
            }
        }
    }

    if (wide) {
        Row(Modifier.fillMaxSize().padding(top = if (tv) 24.dp else 64.dp)) {
            LazyColumn(Modifier.width(if (tv) 280.dp else 220.dp).fillMaxHeight(), contentPadding = PaddingValues(8.dp)) {
                items(cats, key = { it.id }) { c ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = c.id == cat
                    Text(
                        c.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (focused) Color.Black else if (selected) Accent else Color(0xFFBDBDC6),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth()
                            .onFocusChanged {
                                focused = it.isFocused
                                // Sur TV, la liste de droite suit la catégorie survolée
                                if (it.isFocused && tv) cat = c.id
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (focused) Color.White else Color.Transparent)
                            .clickable { cat = c.id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
            list(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 48.dp)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cats, key = { it.id }) { c ->
                    FilterChip(selected = c.id == cat, onClick = { cat = c.id }, label = { Text(c.name, maxLines = 1) })
                }
            }
            list(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ChannelRow(number: Int, c: Entry, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .focusGlow(RoundedCornerShape(10.dp), 1.02f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF15151B))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$number", color = Color(0xFF8A8A95), modifier = Modifier.width(44.dp))
            AsyncImage(
                model = c.logo, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 64.dp, height = 40.dp),
            )
            Spacer(Modifier.width(14.dp))
            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        IconButton(onClick = onFav, modifier = Modifier.focusGlow(RoundedCornerShape(50))) {
            Icon(
                if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favori",
                tint = if (fav) Accent else Color(0xFF8A8A95),
            )
        }
    }
}

// ---------------------------------------------------------------- Ma liste

@Composable
private fun MyList(vm: AppViewModel, lib: Library, open: (Entry, List<Entry>) -> Unit) {
    val favs = vm.favorites
    val all = remember(lib, favs) { favs.mapNotNull { lib.byKey[it] } }
    if (all.isEmpty()) {
        EmptyMessage("Ta liste est vide. Ajoute des films, séries ou chaînes avec « Ma liste » ou ♡.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = if (LocalIsTv.current) 24.dp else 72.dp, bottom = 32.dp)) {
        item { Rail("Chaînes", all.filter { it.kind == Kind.LIVE }, open) }
        item { Rail("Films", all.filter { it.kind == Kind.MOVIE }, open) { e -> e.url?.let { vm.progress(it) } } }
        item { Rail("Séries", all.filter { it.kind == Kind.SERIES }, open) }
    }
}

// ---------------------------------------------------------------- Recherche

@Composable
private fun SearchScreen(lib: Library, open: (Entry, List<Entry>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = normalize(query.trim())
    val results = remember(lib, q) {
        if (q.length < 2) null
        else Triple(
            lib.live.filter { it.search.contains(q) }.take(60),
            lib.movies.filter { it.search.contains(q) }.take(60),
            lib.series.filter { it.search.contains(q) }.take(60),
        )
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { focus.requestFocus() } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = if (LocalIsTv.current) 24.dp else 72.dp, bottom = 32.dp)) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Titre, chaîne…") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Effacer") }
                },
                singleLine = true, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = hPad()).focusRequester(focus),
            )
        }
        if (results == null) {
            item {
                Text(
                    "Tape au moins 2 lettres.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(hPad()),
                )
            }
        } else {
            val (l, m, s) = results
            if (l.isEmpty() && m.isEmpty() && s.isEmpty()) {
                item { Text("Aucun résultat.", modifier = Modifier.padding(hPad())) }
            }
            item { Rail("Chaînes", l, open) }
            item { Rail("Films", m, open) }
            item { Rail("Séries", s, open) }
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
