@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.perso.kanape

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * Touches de la télécommande Fire TV pendant le DIRECT :
 *  ▲ / ▼ (ou ⏩ / ⏪, CH+ / CH-) : chaîne suivante / précédente
 *  OK                            : liste des chaînes (mini-guide)
 *  ◀                             : retour à la chaîne regardée juste avant
 *  ▶                             : afficher / masquer le bandeau d'infos
 *  ≡ (menu)                      : format d'image
 *  ⏯                             : pause / lecture
 *  Retour                        : ferme la liste, sinon quitte le lecteur
 *
 * Pendant un FILM / ÉPISODE :
 *  ◀ / ▶ (commandes masquées) ou ⏪ / ⏩ : reculer / avancer de 10 s
 *  OK : commandes,  ≡ : format d'image,  Retour : masque les commandes puis quitte
 */
private const val UP_IS_NEXT_CHANNEL = true

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var storage: Storage? = null

    /** Gestionnaire de touches installé par l'écran du lecteur (prioritaire sur la vue vidéo). */
    var keyHandler: ((KeyEvent) -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val items = PlayQueue.items
        if (items.isEmpty()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).run {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val dataSource = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(Http.client))
        // Tampon plus généreux que celui par défaut : moins de coupures sur les flux IPTV instables.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 2_000, 5_000)
            .build()
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        // Toujours la meilleure qualité disponible (évite les chaînes HD affichées en SD).
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(true)
            .build()
        player = exo
        storage = Storage(this)
        val tv = isTvDevice(this)

        setContent {
            KanapeTheme {
                CompositionLocalProvider(LocalIsTv provides tv) {
                    PlayerScreen(this, exo, items, PlayQueue.index, onClose = { finish() })
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        keyHandler?.invoke(event) == true || super.dispatchKeyEvent(event)

    override fun onStart() {
        super.onStart()
        player?.play()
    }

    override fun onStop() {
        super.onStop()
        player?.let { p ->
            val item = PlayQueue.items.getOrNull(PlayQueue.index)
            if (item != null && !item.live) storage?.savePosition(item.url, p.currentPosition, p.duration)
            p.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        keyHandler = null
        player?.release()
        player = null
    }
}

private val resizeModes = listOf(
    "Adapter" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
    "Remplir" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    "Étirer" to AspectRatioFrameLayout.RESIZE_MODE_FILL,
)

private const val MAX_RETRIES = 5

@Composable
private fun PlayerScreen(
    activity: PlayerActivity,
    player: ExoPlayer,
    items: List<Playable>,
    startIndex: Int,
    onClose: () -> Unit,
) {
    val tv = LocalIsTv.current
    var index by rememberSaveable { mutableIntStateOf(startIndex) }
    var lastIndex by rememberSaveable { mutableIntStateOf(startIndex) }   // pour ◀ « chaîne précédente »
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var banner by remember { mutableStateOf(true) }        // bandeau d'infos (direct)
    var listOpen by remember { mutableStateOf(false) }     // mini-guide des chaînes
    var controlsVisible by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retries by remember { mutableIntStateOf(0) }
    var reconnecting by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    val storage = remember { Storage(activity) }
    val item = items[index]

    fun zapTo(target: Int) {
        if (items.isEmpty()) return
        val n = if (items[index].live) ((target % items.size) + items.size) % items.size   // le direct boucle
        else target.coerceIn(0, items.lastIndex)
        if (n != index) {
            lastIndex = index
            index = n
        }
        banner = true
    }

    fun cycleFormat() {
        mode = (mode + 1) % resizeModes.size
        toast = "Format : ${resizeModes[mode].first}"
    }

    // ---- Chargement de l'élément courant
    LaunchedEffect(index) {
        val prev = PlayQueue.items.getOrNull(PlayQueue.index)
        if (prev != null && prev.url != item.url && !prev.live && player.currentMediaItem != null) {
            storage.savePosition(prev.url, player.currentPosition, player.duration)
        }
        error = null
        retries = 0
        PlayQueue.index = index
        item.key?.let { storage.addRecent(it) }
        player.setMediaItem(MediaItem.fromUri(item.url))
        if (!item.live) {
            val resume = storage.position(item.url)
            if (resume > 0) {
                player.seekTo(resume)
                toast = "Reprise là où tu t'étais arrêté"
            }
        }
        player.prepare()
        player.playWhenReady = true
    }

    // ---- Masquage automatique du bandeau et des messages
    LaunchedEffect(banner, index, listOpen) {
        if (banner && !listOpen) {
            delay(4_500)
            banner = false
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2_500)
            toast = null
        }
    }

    // ---- Reconnexion automatique
    LaunchedEffect(reconnecting) {
        if (!reconnecting) return@LaunchedEffect
        delay(1_500L * retries)
        if (item.live) player.seekToDefaultPosition()
        player.prepare()
        player.play()
        reconnecting = false
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                if (e.errorCode in 2000..2999 && retries < MAX_RETRIES) {
                    retries++
                    reconnecting = true
                } else {
                    error = friendlyError(e)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) retries = 0
                if (state != Player.STATE_ENDED) return
                val current = items[index]
                when {
                    current.live && retries < MAX_RETRIES -> { retries++; reconnecting = true }
                    !current.live && index < items.lastIndex -> zapTo(index + 1)   // épisode suivant
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // ---- Télécommande (Fire TV, Android TV, clavier)
    DisposableEffect(activity) {
        activity.keyHandler = handler@{ ev ->
            val down = ev.action == KeyEvent.ACTION_DOWN
            val code = ev.keyCode
            val live = items[index].live

            if (error != null) return@handler false   // laisse le bouton « Réessayer » recevoir OK

            if (listOpen) {
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
                    if (down) listOpen = false
                    return@handler true
                }
                return@handler false   // la liste gère ▲ ▼ et OK
            }

            if (code == KeyEvent.KEYCODE_MENU) {
                if (down) cycleFormat()
                return@handler true
            }

            if (live) {
                val next = if (UP_IS_NEXT_CHANNEL) 1 else -1
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP,
                    KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        if (down) zapTo(index + next); true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        if (down) zapTo(index - next); true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (down && items.size > 1) { listOpen = true; banner = false }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_LAST_CHANNEL -> {
                        if (down && lastIndex != index) zapTo(lastIndex); true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_INFO -> {
                        if (down) banner = !banner; true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (down) { if (player.isPlaying) player.pause() else player.play() }
                        true
                    }
                    else -> false
                }
            } else {
                val pv = playerView
                val shown = pv?.isControllerFullyVisible == true
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) { player.seekBack(); pv?.showController() }; true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) { player.seekForward(); pv?.showController() }; true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (!shown) { if (down) { player.seekBack(); toast = "− 10 s" }; true } else false
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (!shown) { if (down) { player.seekForward(); toast = "+ 10 s" }; true } else false
                    KeyEvent.KEYCODE_BACK -> if (shown) { if (down) pv?.hideController(); true } else false
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (down) { if (player.isPlaying) player.pause() else player.play(); pv?.showController() }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (!shown) {
                        // Premier appui : on affiche les commandes et on leur donne la main
                        if (down) { pv?.showController(); pv?.requestFocus() }
                        true
                    } else false
                    else -> false   // les commandes de la vidéo gèrent le reste
                }
            }
        }
        onDispose { activity.keyHandler = null }
    }

    BackHandler(enabled = listOpen) { listOpen = false }

    // ---------------------------------------------------------------- Affichage
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    keepScreenOn = true
                    isFocusable = true
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setShowSubtitleButton(true)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                        controlsVisible = v == View.VISIBLE
                    })
                    playerView = this
                }
            },
            update = {
                it.resizeMode = resizeModes[mode].second
                it.useController = !item.live
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Direct au doigt (téléphone) : toucher = bandeau, glisser ↑/↓ = zapper
        if (item.live) {
            var drag by remember { mutableFloatStateOf(0f) }
            Box(
                Modifier.fillMaxSize()
                    .focusProperties { canFocus = false }
                    .pointerInput(items) {
                        detectVerticalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (drag < -120f) zapTo(index + 1) else if (drag > 120f) zapTo(index - 1)
                            },
                        ) { change, amount ->
                            change.consume()
                            drag += amount
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures(onTap = { banner = !banner }) },
            )
        }

        // ---- Bandeau d'infos de la chaîne (style TV)
        AnimatedVisibility(
            visible = item.live && banner && !listOpen,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ChannelBanner(item, index + 1, tv)
        }

        // ---- Barre du haut (téléphone en direct, ou commandes visibles en VOD)
        val showTop = if (item.live) banner && !tv && !listOpen else controlsVisible
        if (showTop) {
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White) }
                Text(
                    item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                if (item.live && items.size > 1) {
                    IconButton(onClick = { listOpen = true }) {
                        Icon(Icons.AutoMirrored.Filled.List, "Liste des chaînes", tint = Color.White)
                    }
                }
                if (!item.live && items.size > 1) {
                    IconButton(onClick = { zapTo(index - 1) }, enabled = index > 0) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Épisode précédent", tint = Color.White)
                    }
                    IconButton(onClick = { zapTo(index + 1) }, enabled = index < items.lastIndex) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Épisode suivant", tint = Color.White)
                    }
                }
                TextButton(onClick = { cycleFormat() }) { Text(resizeModes[mode].first, color = Color.White) }
            }
        }

        // ---- Mini-guide des chaînes (OK sur la télécommande)
        AnimatedVisibility(
            visible = listOpen,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
        ) {
            ChannelList(items, index, tv,
                onPick = { i -> zapTo(i); listOpen = false },
                onDismiss = { listOpen = false })
        }

        // ---- Petits messages (format, reprise, ±10 s)
        toast?.let {
            Text(
                it, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (reconnecting) {
            Text(
                "Reconnexion… ($retries/$MAX_RETRIES)", color = Color.White,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color(0xAA000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        error?.let { msg ->
            val retryFocus = remember { FocusRequester() }
            LaunchedEffect(msg) { delay(100); runCatching { retryFocus.requestFocus() } }
            Column(
                Modifier.align(Alignment.Center).padding(24.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(14.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(msg, color = Color.White)
                Spacer(Modifier.height(16.dp))
                Row {
                    Button(
                        onClick = {
                            error = null
                            retries = 0
                            if (item.live) player.seekToDefaultPosition()
                            player.prepare()
                            player.play()
                        },
                        modifier = Modifier.focusRequester(retryFocus).focusGlow(RoundedCornerShape(50), 1.06f),
                    ) { Text("Réessayer") }
                    if (item.live && items.size > 1) {
                        Spacer(Modifier.width(12.dp))
                        TextButton(onClick = { zapTo(index + 1) }, modifier = Modifier.focusGlow(RoundedCornerShape(50), 1.06f)) {
                            Text("Chaîne suivante", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelBanner(item: Playable, number: Int, tv: Boolean) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000))))
            .padding(horizontal = if (tv) 56.dp else 20.dp, vertical = if (tv) 36.dp else 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$number", color = Accent, fontWeight = FontWeight.Black,
                style = if (tv) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.width(18.dp))
            Box(
                Modifier.size(width = if (tv) 120.dp else 84.dp, height = if (tv) 68.dp else 48.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color(0x33FFFFFF)),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = item.logo, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                )
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = if (tv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                )
                item.group?.let { Text(it, color = Color(0xB3FFFFFF), maxLines = 1) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (tv) "▲ ▼ zapper   ·   OK liste des chaînes   ·   ◀ chaîne précédente   ·   ≡ format"
            else "Glisse ↑ ↓ pour zapper  ·  touche l'écran pour masquer",
            color = Color(0x99FFFFFF), style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ChannelList(
    items: List<Playable>,
    current: Int,
    tv: Boolean,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 4).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }

    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxHeight().width(if (tv) 440.dp else 320.dp)
                .background(Color(0xF20B0B0F))
                .padding(vertical = 18.dp),
        ) {
            Text(
                "Chaînes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = Color.White, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            items.getOrNull(current)?.group?.let {
                Text(it, color = Accent, modifier = Modifier.padding(horizontal = 20.dp))
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(state = state) {
                itemsIndexed(items) { i, p ->
                    val selected = i == current
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
                            .then(if (selected) Modifier.focusRequester(focus) else Modifier)
                            .focusGlow(RoundedCornerShape(10.dp), 1.03f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Accent.copy(alpha = 0.28f) else Color.Transparent)
                            .clickable { onPick(i) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", color = if (selected) Accent else Color(0xFF8A8A95), modifier = Modifier.width(48.dp))
                        AsyncImage(
                            model = p.logo, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.size(width = 56.dp, height = 34.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(p.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // Zone transparente à droite : toucher pour fermer
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .focusProperties { canFocus = false }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        )
    }
}

private fun friendlyError(e: PlaybackException): String = when (e.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        "Connexion perdue. Vérifie ton internet."
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        "Le serveur refuse cette chaîne : abonnement expiré, trop d'écrans connectés, ou chaîne hors service."
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        "Cette vidéo n'existe plus chez ton fournisseur."
    in 3000..3999 -> "Format de flux non pris en charge par le lecteur."
    in 4000..4999 -> "Ton appareil n'arrive pas à décoder cette vidéo (codec)."
    else -> "Lecture impossible (${e.errorCodeName})"
}
