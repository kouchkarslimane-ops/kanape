package fr.perso.kanape

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Racine

@Composable
fun App(vm: AppViewModel = viewModel()) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    // Logo animé à l'ouverture (désactivable dans les réglages) ; la liste se charge en dessous.
    var showSplash by rememberSaveable { mutableStateOf(vm.settings.splash) }
    Box(Modifier.fillMaxSize().background(Night)) {
        val lib = vm.library
        when {
            vm.profiles.isEmpty() || vm.addingAccount -> LoginScreen(vm)
            !vm.profileChosen -> ProfilePicker(vm)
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
            Lockup(56.dp)
            Spacer(Modifier.height(28.dp))
            if (vm.loading) {
                CircularProgressIndicator(color = Accent)
                Spacer(Modifier.height(16.dp))
                Text("Chargement de ${vm.activeProfile?.name ?: "ta liste"}…", color = Muted)
            } else {
                Text(vm.error ?: "Erreur", color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { vm.reload() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.05f),
                ) { Text("Réessayer", fontWeight = FontWeight.Bold) }
                if (vm.profiles.size > 1) {
                    TextButton(onClick = { vm.switchProfile() }, modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.05f)) {
                        Text("Changer de profil", color = Color.White)
                    }
                }
                TextButton(onClick = { vm.startAddAccount() }, modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.05f)) {
                    Text("Ajouter un autre compte", color = Color.White)
                }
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
    GUIDE("Programme TV", Icons.Filled.DateRange),
    MYLIST("Ma liste", Icons.Filled.Favorite),
    SETTINGS("Réglages", Icons.Filled.Settings),
}

/** Lance une chaîne en direct avec toute sa liste pour zapper. */
fun Context.playLive(lib: Library, target: Entry, list: List<Entry>) {
    fun toPlayable(e: Entry) = Playable(e.title, e.url!!, true, e.key, e.logo, lib.liveCatNames[e.categoryId] ?: e.categoryId, e.num, e.radio)
    val lives = list.filter { it.kind == Kind.LIVE && it.url != null }.ifEmpty { listOf(target) }
    val queue = lives.map { toPlayable(it) }
    PlayQueue.allLive = (lib.live + lib.radios).filter { it.url != null && it.num > 0 }.sortedBy { it.num }.map { toPlayable(it) }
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
    // Pile des fiches ouvertes (une fiche peut en ouvrir une autre via « Titres similaires »)
    val details = remember { mutableStateListOf<Entry>() }

    val open: (Entry, List<Entry>) -> Unit = { e, list ->
        if (e.kind == Kind.LIVE) ctx.playLive(lib, e, list) else details.add(e)
    }

    // Une mémoire (position, élément sélectionné, affiche) par section
    val memories = remember { HashMap<Section, FocusMemory>() }
    val listStates = remember { HashMap<Section, androidx.compose.foundation.lazy.LazyListState>() }
    val mem = memories.getOrPut(section) { FocusMemory() }
    val listState = listStates.getOrPut(section) { androidx.compose.foundation.lazy.LazyListState() }

    val shown = details.lastOrNull()
    // Au retour d'une fiche : on revient sur l'affiche où l'on était
    LaunchedEffect(shown) {
        if (shown == null && tv && mem.key != null) {
            delay(150)
            runCatching { mem.requester.requestFocus() }
        }
    }
    if (shown != null) {
        BackHandler { details.removeAt(details.lastIndex) }
        DetailScreen(vm, shown, onBack = { details.removeAt(details.lastIndex) }, onOpen = { details.add(it) })
        return
    }
    BackHandler(enabled = section != Section.HOME) { section = Section.HOME }

    val content: @Composable () -> Unit = { CompositionLocalProvider(LocalFocusMemory provides mem) {
        when (section) {
            Section.HOME -> HomeFeed(vm, lib, open, listState)
            Section.LIVE -> LiveScreen(vm, lib)
            Section.GUIDE -> GuideScreen(vm, lib)
            Section.MOVIES -> Catalog(vm, lib.movies, lib.movieCats, "Films", open, listState)
            Section.SERIES -> Catalog(vm, lib.series, lib.seriesCats, "Séries", open, listState)
            Section.MYLIST -> MyList(vm, lib, open)
            Section.SEARCH -> SearchScreen(lib, open)
            Section.SETTINGS -> SettingsScreen(vm)
        }
    } }

    if (tv) {
        // Fire TV : menu latéral qui se déplie quand on y entre, comme Netflix sur téléviseur
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.fillMaxSize().padding(start = 84.dp)) {
                content()
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = Accent)
            }
            SideMenu(vm, section, onSelect = { section = it })
        }
    } else {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF0C0C0C)) {
                    listOf(Section.HOME, Section.LIVE, Section.GUIDE, Section.MOVIES, Section.SERIES, Section.MYLIST).forEach { s ->
                        NavigationBarItem(
                            selected = section == s, onClick = { section = s },
                            icon = { Icon(s.icon, null) }, label = { Text(if (s == Section.GUIDE) "Guide" else s.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White, selectedTextColor = Color.White,
                                unselectedIconColor = Muted, unselectedTextColor = Muted,
                                indicatorColor = Color(0xFF2A2A2A),
                            ),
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
                    ).statusBarsPadding().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (section == Section.HOME || section == Section.MOVIES || section == Section.SERIES) {
                        Wordmark(24.sp, Modifier.clickable { section = Section.HOME })
                    } else {
                        LogoMark(34.dp, Modifier.clickable { section = Section.HOME })
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { section = Section.SEARCH }) { Icon(Icons.Filled.Search, "Rechercher", tint = Color.White) }
                    IconButton(onClick = { section = Section.SETTINGS }) { Icon(Icons.Filled.Settings, "Réglages", tint = Color.White) }
                    vm.activeProfile?.let { p ->
                        ProfileAvatar(p, 30.dp, Modifier.clickable { if (vm.profiles.size > 1) vm.switchProfile() else section = Section.SETTINGS })
                    }
                }
                if (section == Section.HOME || section == Section.MOVIES || section == Section.SERIES) {
                    // Filtres façon Netflix mobile, sous la barre du haut
                    Row(
                        Modifier.statusBarsPadding().padding(top = 50.dp, start = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(Section.SERIES to "Séries", Section.MOVIES to "Films", Section.LIVE to "Direct").forEach { (s, label) ->
                            val sel = section == s
                            Text(
                                label, color = if (sel) Color.Black else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                    .background(if (sel) Color.White else Color(0x66000000))
                                    .border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(18.dp))
                                    .clickable { section = if (sel) Section.HOME else s }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding(), color = Accent)
            }
        }
    }
}

@Composable
private fun SideMenu(vm: AppViewModel, current: Section, onSelect: (Section) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (expanded) 250.dp else 84.dp, label = "menu")
    Column(
        Modifier.fillMaxHeight().width(width)
            .background(
                if (expanded) Brush.horizontalGradient(listOf(Color(0xF2000000), Color(0xE6000000), Color(0x00000000)))
                else Brush.horizontalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF0A0A0A)))
            )
            .onFocusChanged { expanded = it.hasFocus }
            .padding(vertical = 26.dp, horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.height(48.dp).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) {
            if (expanded) Lockup(34.dp) else LogoMark(40.dp)
        }
        Spacer(Modifier.height(10.dp))
        vm.activeProfile?.let { p ->
            MenuRow(expanded, selected = false, label = p.name, sub = if (vm.profiles.size > 1) "Changer de profil" else null,
                icon = { ProfileAvatar(p, 28.dp) }) { if (vm.profiles.size > 1) vm.switchProfile() else onSelect(Section.SETTINGS) }
        }
        Spacer(Modifier.height(12.dp))
        Section.entries.filter { it != Section.SETTINGS }.forEach { s ->
            MenuRow(expanded, s == current, s.label, null, { Icon(s.icon, null, tint = it) }) { onSelect(s) }
        }
        Spacer(Modifier.weight(1f))
        MenuRow(expanded, current == Section.SETTINGS, Section.SETTINGS.label, null,
            { Icon(Section.SETTINGS.icon, null, tint = it) }) { onSelect(Section.SETTINGS) }
    }
}

@Composable
private fun MenuRow(
    expanded: Boolean,
    selected: Boolean,
    label: String,
    sub: String?,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val c = when {
        focused -> Color.Black
        selected -> Color.White
        else -> Color(0xFF9A9A9A)
    }
    Row(
        Modifier.fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { icon(if (selected && !focused) Accent else c) }
        if (expanded) {
            Spacer(Modifier.width(16.dp))
            Column {
                Text(label, color = c, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                if (sub != null) Text(sub, color = if (focused) Color.DarkGray else Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ---------------------------------------------------------------- Accueil

@Composable
private fun HomeFeed(vm: AppViewModel, lib: Library, open: (Entry, List<Entry>) -> Unit, listState: androidx.compose.foundation.lazy.LazyListState) {
    val favs = vm.favorites
    val recentEntries = remember(lib, vm.recent) { vm.recent.mapNotNull { lib.byKey[it] } }
    val continueWatching = recentEntries.filter { it.kind != Kind.LIVE }.take(20)
    val recentChannels = recentEntries.filter { it.kind == Kind.LIVE }.take(20)
    val myList = remember(lib, favs) { favs.mapNotNull { lib.byKey[it] }.filter { it.kind != Kind.LIVE } }
    val mem = LocalFocusMemory.current
    val featured = remember(lib) {
        mem?.featuredKey?.let { lib.byKey[it] }
            ?: (continueWatching.firstOrNull { it.logo != null }
                ?: (lib.movies + lib.series).filter { it.logo != null }.shuffled().firstOrNull()).also { mem?.featuredKey = it?.key }
    }
    val rails = remember(lib) { categoryRails(lib, perKind = 8) }
    val newest = remember(lib) { recentlyAdded(lib.movies + lib.series) }
    val topRated = remember(lib) { bestRated(lib.movies + lib.series) }

    val initialFocus = rememberSaveable(saver = InitialFocus.Saver) { InitialFocus() }
    val exp = vm.accountInfo?.expires
    val daysLeft = exp?.let { ((it - System.currentTimeMillis()) / 86_400_000L).toInt() }
    if (LocalIsTv.current) {
        val notice = when {
            daysLeft == null || daysLeft > 7 -> null
            daysLeft < 0 -> "ABONNEMENT EXPIRÉ"
            daysLeft == 0 -> "L'ABONNEMENT EXPIRE AUJOURD'HUI"
            else -> "L'ABONNEMENT EXPIRE DANS $daysLeft J"
        }
        val specs = listOf(
            RailSpec("Continuer à regarder", continueWatching, progress = { e -> e.url?.let { vm.progress(it) } }),
            RailSpec("Tes chaînes récentes", recentChannels),
            RailSpec("Ma liste", myList),
            RailSpec("Top 10 des mieux notés", topRated, top10 = true),
            RailSpec("Nouveautés", newest),
        ) + rails.map { RailSpec(it.first, it.second) }
        TvBrowse(vm, featured, specs.filter { it.entries.isNotEmpty() }, open, listState, initialFocus, notice)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
        item { if (featured != null) Hero(vm, featured, open, initialFocus) else Spacer(Modifier.height(80.dp)) }
        if (daysLeft != null && daysLeft <= 7) {
            item {
                Text(
                    if (daysLeft < 0) "Ton abonnement a expiré. Renouvelle-le chez ton fournisseur."
                    else if (daysLeft == 0) "Ton abonnement expire aujourd'hui."
                    else "Ton abonnement expire dans $daysLeft jour${if (daysLeft > 1) "s" else ""}.",
                    color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad(), vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Accent).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        item { Rail("Continuer à regarder", continueWatching, open) { e -> e.url?.let { vm.progress(it) } } }
        item { Rail("Tes chaînes récentes", recentChannels, open) }
        item { Rail("Ma liste", myList, open) }
        item { Top10Rail("Top 10 des mieux notés", topRated, open) }
        item { Rail("Nouveautés", newest, open) }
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
fun Hero(vm: AppViewModel, e: Entry, open: (Entry, List<Entry>) -> Unit, initialFocus: InitialFocus? = null) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    var details by remember(e.key) { mutableStateOf<Details?>(null) }
    LaunchedEffect(e.key) { details = vm.details(e) }
    val playFocus = remember { FocusRequester() }
    // Le bouton Lecture reçoit le focus UNE seule fois, à l'ouverture de l'écran.
    // (Avant, il le reprenait chaque fois que l'affiche réapparaissait en mémoire → l'écran remontait tout seul.)
    val remembered = LocalFocusMemory.current?.key != null
    if (tv && initialFocus != null && !initialFocus.done && !remembered) {
        LaunchedEffect(Unit) {
            delay(150)
            if (!initialFocus.done) {
                initialFocus.done = true
                runCatching { playFocus.requestFocus() }
            }
        }
    }

    val inList = e.key in vm.favorites
    if (!tv) {
        PhoneHero(e, details, inList,
            onPlay = { if (e.url != null) ctx.playEntry(e) else open(e, emptyList()) },
            onInfo = { open(e, emptyList()) },
            onFav = { vm.toggleFavorite(e) })
        return
    }
    // Sur TV : plus haut, et une marge en haut pour que rien ne passe sous le bord de l'écran
    Box(Modifier.fillMaxWidth().height(if (tv) 430.dp else 480.dp)) {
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
                .padding(start = hPad(), end = hPad(), top = if (tv) 64.dp else 20.dp, bottom = if (tv) 28.dp else 20.dp)
                .widthIn(max = 640.dp),
            horizontalAlignment = if (tv) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Text(
                e.title, style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 40.sp),
                fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White,
            )
            val meta = listOfNotNull(details?.year, details?.genre, details?.rating?.let { "★ $it" }).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(meta, color = Color(0xFFCFCFD6), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            details?.tech?.takeIf { it.isNotEmpty() }?.let { TechBadges(it, Modifier.padding(top = 6.dp)) }
            if (tv) details?.plot?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFFE0E0E6), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { if (e.url != null) ctx.playEntry(e) else open(e, emptyList()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier.focusRequester(playFocus).rememberFocus("hero-play").focusGlow(RoundedCornerShape(50), 1.06f),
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
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val mem = LocalFocusMemory.current
    val featured = remember(entries) {
        mem?.featuredKey?.let { k -> entries.firstOrNull { it.key == k } }
            ?: entries.filter { it.logo != null }.shuffled().firstOrNull().also { mem?.featuredKey = it?.key }
    }
    val newest = remember(entries) { recentlyAdded(entries) }
    val topRated = remember(entries) { bestRated(entries) }
    val initialFocus = rememberSaveable(saver = InitialFocus.Saver) { InitialFocus() }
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
    val progressOf: (Entry) -> Float? = { e -> e.url?.let { vm.progress(it) } }
    if (LocalIsTv.current) {
        val specs = listOf(
            RailSpec("Top 10 · $label", topRated, top10 = true),
            RailSpec("Ajoutés récemment", newest),
        ) + rails.map { (t, l) -> RailSpec(t, l, progress = progressOf) }
        TvBrowse(vm, featured, specs.filter { it.entries.isNotEmpty() }, open, listState, initialFocus)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
        item { if (featured != null) Hero(vm, featured, open, initialFocus) else Spacer(Modifier.height(80.dp)) }
        item { Top10Rail("Top 10 · $label", topRated, open) }
        item { Rail("Ajoutés récemment", newest, open) }
        items(rails, key = { it.first }) { (title, list) ->
            Rail(title, list, open) { e -> e.url?.let { vm.progress(it) } }
        }
    }
}

/** Les 30 derniers ajouts (selon la date donnée par le fournisseur). */
fun recentlyAdded(list: List<Entry>): List<Entry> =
    list.filter { it.added > 0 }.sortedByDescending { it.added }.take(30)

/** Les 30 mieux notés (7/10 et plus). */
fun bestRated(list: List<Entry>): List<Entry> =
    list.filter { it.rating >= 7f }.sortedByDescending { it.rating }.take(30)

// ---------------------------------------------------------------- Direct

@Composable
private fun LiveScreen(vm: AppViewModel, lib: Library) {
    val ctx = LocalContext.current
    val tv = LocalIsTv.current
    val favs = vm.favorites
    var cat by rememberSaveable { mutableStateOf("__all") }
    var organizing by rememberSaveable { mutableStateOf(false) }
    val tick = vm.orderTick
    val baseCats = remember(lib) {
        val used = lib.live.mapTo(HashSet()) { it.categoryId }
        listOf(Category("__fav", "★ Favoris"), Category("__all", "Toutes les chaînes")) +
            (if (lib.radios.isNotEmpty()) listOf(Category("__radio", "Radios")) else emptyList()) +
            lib.liveCats.filter { it.id in used }
    }
    // Ordre choisi par l'utilisateur (écran « Organiser »)
    val cats = remember(baseCats, tick) { vm.ordered("livecats", baseCats) { it.id } }
    fun channelsOf(c: String): List<Entry> = vm.ordered(
        "chan:$c",
        when (c) {
            "__radio" -> lib.radios
            "__fav" -> (lib.live + lib.radios).filter { it.key in favs }
            "__all" -> lib.live
            else -> lib.live.filter { it.categoryId == c }
        },
    ) { it.key }
    val channels = remember(lib, cat, favs, tick) { channelsOf(cat) }
    if (organizing) {
        OrganizeLive(vm, cats, { channelsOf(it) }, cat, onDone = { organizing = false })
        return
    }
    val wide = tv || LocalConfiguration.current.screenWidthDp >= 600
    // Chaîne survolée à la télécommande : son programme s'affiche dans l'encadré du haut
    var hovered by remember(cat) { mutableStateOf<Entry?>(null) }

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
                        onFav = { vm.toggleFavorite(c) },
                        onFocused = { hovered = c })
                }
            }
        }
    }

    if (wide) {
        Row(Modifier.fillMaxSize().padding(top = if (tv) 24.dp else 64.dp).onPreviewKeyEvent { ev ->
            // Touche ≡ de la télécommande : ouvre « Organiser »
            if (ev.key == Key.Menu && ev.type == KeyEventType.KeyDown) { organizing = true; true } else false
        }) {
            Column(Modifier.width(if (tv) 280.dp else 220.dp).fillMaxHeight()) {
            // Bouton fixe, toujours visible au-dessus des catégories (touche ≡ aussi)
            var orgFocused by remember { mutableStateOf(false) }
            Row(
                Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp).fillMaxWidth()
                    .onFocusChanged { orgFocused = it.isFocused }
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (orgFocused) Color.White else Color(0xFF2A2A2A))
                    .clickable { organizing = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "✎  Organiser la liste", maxLines = 1, fontWeight = FontWeight.SemiBold,
                    color = if (orgFocused) Color.Black else Color.White,
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(8.dp)) {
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
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                NowNextPanel(hovered ?: channels.firstOrNull(), Modifier.padding(start = 12.dp, end = 24.dp, top = 8.dp, bottom = 4.dp))
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 48.dp)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "__organize") {
                    FilterChip(selected = false, onClick = { organizing = true }, label = { Text("✎ Organiser", maxLines = 1) })
                }
                items(cats, key = { it.id }) { c ->
                    FilterChip(selected = c.id == cat, onClick = { cat = c.id }, label = { Text(c.name, maxLines = 1) })
                }
            }
            list(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ChannelRow(number: Int, c: Entry, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit, onFocused: () -> Unit = {}) {
    val now = rememberNow()
    val epg = rememberEpg(if (Epg.available) c.id else null)
    val cur = epg.nowAndNext(now).first
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .focusGlow(RoundedCornerShape(10.dp), 1.02f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF15151B))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${if (c.num > 0) c.num else number}", color = Color(0xFF8A8A95), modifier = Modifier.width(52.dp), maxLines = 1)
            AsyncImage(
                model = c.logo, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 64.dp, height = 40.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (c.archiveDays > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text("↺ Replay ${c.archiveDays} j", color = Color(0xFFCFCFCF), fontSize = 11.sp,
                            modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFF2F2F2F)).padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
                if (cur != null) {
                    Text(
                        "${hhmm(cur.start)}  ${cur.title}", color = Color(0xFF9A9A9A), fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    EpgBar(cur.progress(now), Modifier.fillMaxWidth(0.5f).padding(top = 3.dp))
                }
            }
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
            if (LocalIsTv.current) {
                FormField(
                    "Rechercher un titre ou une chaîne", query, { query = it }, last = true,
                    modifier = Modifier.padding(horizontal = hPad()).focusRequester(focus),
                )
            } else OutlinedTextField(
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


/** Mémorise si le focus initial a déjà été donné sur un écran (survit au défilement et à la rotation). */
class InitialFocus(var done: Boolean = false) {
    companion object {
        val Saver: androidx.compose.runtime.saveable.Saver<InitialFocus, Boolean> =
            androidx.compose.runtime.saveable.Saver(save = { it.done }, restore = { InitialFocus(it) })
    }
}


/** Téléphone : grande affiche arrondie au centre, façon Netflix mobile. */
@Composable
private fun PhoneHero(e: Entry, d: Details?, inList: Boolean, onPlay: () -> Unit, onInfo: () -> Unit, onFav: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 96.dp, bottom = 8.dp)
            .height(460.dp).clip(RoundedCornerShape(10.dp)).background(Panel).clickable(onClick = onInfo),
    ) {
        AsyncImage(model = e.logo ?: d?.backdrop, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                e.title.uppercase(), fontFamily = Brand, fontSize = 34.sp, lineHeight = 36.sp, color = Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            d?.genre?.let { Text(it.replace(",", " ·"), color = Color(0xFFD2D2D2), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NfButton("Lecture", Icons.Filled.PlayArrow, primary = true, modifier = Modifier.weight(1f), onClick = onPlay)
                NfButton("Ma liste", if (inList) Icons.Filled.Check else Icons.Filled.Add, primary = false, modifier = Modifier.weight(1f), onClick = onFav)
            }
        }
    }
}
