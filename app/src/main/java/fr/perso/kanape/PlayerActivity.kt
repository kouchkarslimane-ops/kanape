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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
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
        // Tampon : généreux en durée, mais plafonné en mémoire. Un flux 4K/8K pèse 40 à 120 Mbit/s :
        // 60 s de tampon dépasseraient la mémoire de la Fire TV (saccades, plantages).
        val tvDevice = isTvDevice(this)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 2_500, 5_000)
            .setTargetBufferBytes(if (tvDevice) 80 * 1024 * 1024 else 120 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        // Si le décodeur matériel principal refuse un flux, on essaie les autres au lieu d'abandonner.
        val renderers = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        val exo = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        storage = Storage(this)
        val settings = storage!!.settings()
        // Qualité : la meilleure disponible sans dépasser le réglage (4K, 1080p…) ; langues préférées.
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(true)
            // « Auto » ne dépasse jamais ce que l'appareil sait décoder (4K sur Fire TV Stick 4K)
            .setMaxVideoSize(Int.MAX_VALUE, minOf(settings.quality.maxHeight, maxDecodableHeight()))
            .setPreferredAudioLanguage(settings.audio)
            .apply {
                if (settings.subtitles == "off") setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(settings.subtitles)
            }
            .build()
        player = exo
        val tv = isTvDevice(this)

        setContent {
            KanapeTheme {
                CompositionLocalProvider(LocalIsTv provides tv) {
                    PlayerScreen(this, exo, items, PlayQueue.index, settings, onClose = { finish() })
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

/** Plus grande hauteur d'image que les décodeurs de l'appareil savent lire (2160 sur une Fire TV 4K). */
private fun maxDecodableHeight(): Int = runCatching {
    android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { !it.isEncoder }
        .flatMap { info ->
            info.supportedTypes.filter { it.startsWith("video/") }.mapNotNull { type ->
                runCatching { info.getCapabilitiesForType(type).videoCapabilities?.supportedHeights?.upper }.getOrNull()
            }
        }
        .maxOrNull()
}.getOrNull()?.takeIf { it >= 480 } ?: Int.MAX_VALUE

@Composable
private fun PlayerScreen(
    activity: PlayerActivity,
    player: ExoPlayer,
    items: List<Playable>,
    startIndex: Int,
    settings: AppSettings,
    onClose: () -> Unit,
) {
    val tv = LocalIsTv.current
    var index by rememberSaveable { mutableIntStateOf(startIndex) }
    var lastIndex by rememberSaveable { mutableIntStateOf(startIndex) }   // pour ◀ « chaîne précédente »
    var mode by rememberSaveable { mutableIntStateOf(settings.format.coerceIn(0, 2)) }
    var panelOpen by remember { mutableStateOf(false) }    // Audio, sous-titres, qualité, image
    var typed by remember { mutableStateOf("") }            // numéro de chaîne en cours de saisie
    var tracks by remember { mutableStateOf(player.currentTracks) }
    var videoHeight by remember { mutableIntStateOf(0) }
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

    // ---- Saisie d'un numéro de chaîne : on attend 1,5 s après le dernier chiffre
    LaunchedEffect(typed) {
        if (typed.isEmpty()) return@LaunchedEffect
        delay(1_500)
        val n = typed.toIntOrNull() ?: 0
        typed = ""
        val here = items.indexOfFirst { it.num == n }
        if (here >= 0) {
            zapTo(here)
        } else {
            val all = PlayQueue.allLive
            val there = all.indexOfFirst { it.num == n }
            if (there >= 0) {
                // Chaîne hors de la catégorie actuelle : on bascule sur la liste complète
                PlayQueue.items = all
                PlayQueue.index = there
                activity.recreate()
            } else {
                toast = "Pas de chaîne n° $n"
            }
        }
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

            override fun onTracksChanged(t: Tracks) {
                tracks = t
                // Flux vidéo que l'appareil ne sait pas décoder (souvent du 8K) : sinon on aurait le son sans l'image
                val video = t.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                if (video.isNotEmpty() && video.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }) {
                    val h = video.flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).height } }.maxOrNull() ?: 0
                    error = if (h > 2160)
                        "Ce flux est en ${if (h >= 4000) "8K" else "${h}p"} : ta Fire TV ne lit que jusqu'à la 4K. Choisis la version 4K ou HD de cette chaîne ou de ce film."
                    else
                        "Ton appareil ne sait pas décoder la vidéo de ce flux (codec non pris en charge). Essaie une autre version de la chaîne."
                    player.stop()
                }
            }
            override fun onVideoSizeChanged(v: VideoSize) { videoHeight = v.height }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) retries = 0
                if (state != Player.STATE_ENDED) return
                val current = items[index]
                when {
                    current.live && retries < MAX_RETRIES -> { retries++; reconnecting = true }
                    !current.live && settings.autoNext && index < items.lastIndex -> zapTo(index + 1)   // épisode suivant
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

            if (panelOpen) {
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE || code == KeyEvent.KEYCODE_MENU) {
                    if (down) panelOpen = false
                    return@handler true
                }
                return@handler false   // le panneau gère les flèches et OK
            }

            if (listOpen) {
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
                    if (down) listOpen = false
                    return@handler true
                }
                return@handler false   // la liste gère ▲ ▼ et OK
            }

            if (code == KeyEvent.KEYCODE_MENU) {
                if (down) { panelOpen = true; listOpen = false; banner = false; playerView?.hideController() }
                return@handler true
            }

            if (live) {
                val digit = when (code) {
                    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
                    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
                    else -> -1
                }
                if (digit >= 0) {
                    if (down && typed.length < 4) typed += digit.toString()
                    return@handler true
                }
                val next = if (settings.upIsNext) 1 else -1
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

    BackHandler(enabled = listOpen || panelOpen) { listOpen = false; panelOpen = false }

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
            ChannelBanner(item, if (item.num > 0) item.num else index + 1, tv, videoHeight)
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
                TextButton(onClick = { panelOpen = true; banner = false; playerView?.hideController() }) {
                    Text("Audio · Qualité", color = Color.White)
                }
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

        // ---- Radio : pas d'image, on affiche le logo en grand
        if (item.radio) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(if (tv) 220.dp else 150.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF1C1C1C)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(item.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(20.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                Text("Radio", color = Color(0xFF9A9A9A))
            }
        }

        // ---- Numéro de chaîne tapé
        if (typed.isNotEmpty()) {
            Text(
                typed, color = Color.White, fontWeight = FontWeight.Black, fontSize = 56.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(32.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(12.dp)).padding(horizontal = 22.dp, vertical = 6.dp),
            )
        }

        // ---- Audio, sous-titres, qualité, format (touche ≡)
        if (panelOpen) {
            TrackPanel(player, tracks, mode, tv, onMode = { mode = it }, onClose = { panelOpen = false })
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
private fun ChannelBanner(item: Playable, number: Int, tv: Boolean, videoHeight: Int) {
    val now = rememberNow()
    val (cur, next) = rememberEpg(Epg.idOf(item.key)).nowAndNext(now)
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000))))
            .padding(horizontal = if (tv) 56.dp else 20.dp, vertical = if (tv) 36.dp else 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Numéro de la chaîne dans une vignette, façon Netflix
            Box(
                Modifier.size(if (tv) 68.dp else 48.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1F1F1F)).border(1.dp, Color(0xFF333333), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$number", color = Color.White, fontWeight = FontWeight.Black,
                    style = if (tv) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                )
            }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "EN DIRECT", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.background(Accent, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    if (videoHeight > 0) {
                        Text(
                            qualityShort(videoHeight), color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    item.group?.let { Text(it, color = Color(0xB3FFFFFF), maxLines = 1) }
                }
            }
        }
        // Programme TV : en ce moment, descriptif, ensuite
        if (cur != null) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${hhmm(cur.start)} – ${hhmm(cur.end)}", color = Color(0xB3FFFFFF), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(12.dp))
                Text(cur.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
            }
            EpgBar(cur.progress(now), Modifier.fillMaxWidth(if (tv) 0.45f else 0.7f).padding(vertical = 6.dp))
            if (cur.desc.isNotBlank()) {
                Text(cur.desc, color = Color(0xD9FFFFFF), maxLines = if (tv) 2 else 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth(if (tv) 0.7f else 1f))
            }
        }
        next?.let {
            Text("Ensuite  ${hhmm(it.start)}  ·  ${it.title}", color = Color(0x99FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (tv) "▲ ▼ zapper   ·   OK liste des chaînes   ·   ◀ chaîne précédente   ·   ≡ audio, sous-titres et qualité"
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
                        Text("${if (p.num > 0) p.num else i + 1}", color = if (selected) Accent else Color(0xFF8A8A95), modifier = Modifier.width(52.dp), maxLines = 1)
                        AsyncImage(
                            model = p.logo, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.size(width = 56.dp, height = 34.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(p.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val nowT = rememberNow()
                            rememberEpg(Epg.idOf(p.key)).nowAndNext(nowT).first?.let { prog ->
                                Text(prog.title, color = Color(0xFF9A9A9A), style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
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
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
        "Cette vidéo dépasse ce que ton appareil sait lire (souvent un flux 8K). Choisis la version 4K ou HD."
    in 4000..4999 -> "Ton appareil n'arrive pas à décoder cette vidéo (codec). Essaie une autre version."
    else -> "Lecture impossible (${e.errorCodeName})"
}

// ---------------------------------------------------------------- Audio, sous-titres, qualité

fun qualityShort(h: Int): String = when {
    h >= 2000 -> "4K"
    h >= 1400 -> "1440p"
    h >= 1000 -> "1080p"
    h >= 700 -> "720p"
    else -> "${h}p"
}

private fun qualityLong(h: Int): String = when {
    h >= 2000 -> "4K · 2160p"
    h >= 1400 -> "QHD · 1440p"
    h >= 1000 -> "Full HD · 1080p"
    h >= 700 -> "HD · 720p"
    else -> "SD · ${h}p"
}

private data class TrackOption(val label: String, val selected: Boolean, val onPick: () -> Unit)

@Composable
private fun TrackPanel(
    player: ExoPlayer,
    tracks: Tracks,
    mode: Int,
    tv: Boolean,
    onMode: (Int) -> Unit,
    onClose: () -> Unit,
) {
    fun update(block: androidx.media3.common.TrackSelectionParameters.Builder.() -> Unit) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply(block).build()
    }
    fun options(type: Int) = tracks.groups.filter { it.type == type }
        .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }

    val audio = options(C.TRACK_TYPE_AUDIO).map { (g, i) ->
        val f = g.getTrackFormat(i)
        val extra = listOfNotNull(f.label, if (f.channelCount >= 6) "5.1" else null).joinToString(" · ")
        TrackOption(languageName(f.language) + if (extra.isNotBlank()) " · $extra" else "", g.isTrackSelected(i)) {
            update { setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)) }
        }
    }
    val textTracks = options(C.TRACK_TYPE_TEXT)
    val subtitles = listOf(
        TrackOption("Désactivés", textTracks.none { (g, i) -> g.isTrackSelected(i) }) {
            update { setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true) }
        }
    ) + textTracks.map { (g, i) ->
        val f = g.getTrackFormat(i)
        TrackOption(languageName(f.language) + (f.label?.let { " · $it" } ?: ""), g.isTrackSelected(i)) {
            update { setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)) }
        }
    }
    val videoTracks = options(C.TRACK_TYPE_VIDEO).sortedByDescending { (g, i) -> g.getTrackFormat(i).height }
    val autoVideo = player.trackSelectionParameters.overrides.values.none { it.type == C.TRACK_TYPE_VIDEO }
    val quality = listOf(
        TrackOption("Automatique (la meilleure)", autoVideo) {
            update { clearOverridesOfType(C.TRACK_TYPE_VIDEO) }
        }
    ) + videoTracks.distinctBy { (g, i) -> g.getTrackFormat(i).height }.map { (g, i) ->
        val f = g.getTrackFormat(i)
        val mbps = if (f.bitrate > 0) " · %.1f Mb/s".format(f.bitrate / 1_000_000f) else ""
        TrackOption(qualityLong(f.height) + mbps, !autoVideo && g.isTrackSelected(i)) {
            update { setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)) }
        }
    }
    val image = resizeModes.mapIndexed { i, (label, _) -> TrackOption(label, i == mode) { onMode(i) } }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Color(0xE6000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = if (tv) 64.dp else 20.dp, vertical = if (tv) 40.dp else 16.dp)) {
            Text("Audio, sous-titres et qualité", color = Color.White, fontWeight = FontWeight.Bold,
                style = if (tv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(if (tv) 24.dp else 12.dp))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(if (tv) 40.dp else 14.dp)) {
                TrackColumn("Audio", audio.ifEmpty { listOf(TrackOption("Piste unique", true) {}) }, Modifier.weight(1f), focus)
                TrackColumn("Sous-titres", subtitles, Modifier.weight(1f), null)
                TrackColumn(
                    "Qualité", quality, Modifier.weight(1f), null,
                    note = if (videoTracks.size <= 1) "Ce flux n'existe qu'en une seule qualité." else null,
                )
                TrackColumn("Image", image, Modifier.weight(0.8f), null)
            }
        }
    }
}

@Composable
private fun TrackColumn(title: String, opts: List<TrackOption>, modifier: Modifier, focus: FocusRequester?, note: String? = null) {
    Column(modifier) {
        Text(title, color = Color(0xFFB3B3B3), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyColumn {
            itemsIndexed(opts) { i, o ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .then(if (focus != null && (o.selected || (i == 0 && opts.none { it.selected }))) Modifier.focusRequester(focus) else Modifier)
                        .focusGlow(RoundedCornerShape(6.dp), 1.03f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { o.onPick() }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(26.dp)) { if (o.selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold) }
                    Text(o.label, color = if (o.selected) Color.White else Color(0xFF9A9A9A),
                        fontWeight = if (o.selected) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (note != null) Text(note, color = Color(0xFF6F6F6F), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
}
