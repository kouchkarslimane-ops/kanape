package fr.perso.kanape

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)

    var profiles by mutableStateOf(storage.profiles())
        private set
    var activeId by mutableStateOf(storage.activeId)
        private set

    /** Vrai une fois qu'un profil a été choisi pendant cette session (écran « Qui regarde ? »). */
    var profileChosen by mutableStateOf(storage.profiles().size <= 1)
        private set

    /** Vrai pendant l'ajout d'un compte depuis les réglages ou l'écran des profils. */
    var addingAccount by mutableStateOf(false)
        private set

    var settings by mutableStateOf(storage.settings())
        private set

    var library by mutableStateOf<Library?>(null)
        private set
    /** Bibliothèque complète, contenus adultes compris. */
    private var fullLibrary: Library? = null
    /** Abonnement (expiration, écrans…) ; null pour une playlist M3U. */
    var accountInfo by mutableStateOf<AccountInfo?>(null)
        private set
    /** Contenus adultes visibles jusqu'à la fermeture de l'app (après le code parental). */
    var adultUnlocked by mutableStateOf(false)
        private set
    val hiddenAdult: Int get() = if (adultUnlocked) 0 else (fullLibrary?.adultCount ?: 0)
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var favorites by mutableStateOf(storage.favorites())
        private set
    var recent by mutableStateOf(storage.recent())
        private set

    /** Incrémenté à chaque retour sur l'app, pour rafraîchir les barres de progression. */
    var tick by mutableIntStateOf(0)
        private set

    private val detailsCache = HashMap<String, Details>()

    // ---------------------------------------------------------------- Ordre personnalisé (catégories, chaînes)

    /** Change à chaque déplacement, pour recalculer les listes affichées. */
    var orderTick by mutableStateOf(0)
        private set

    /** Remet les éléments dans l'ordre choisi ; ceux jamais déplacés gardent leur place d'origine, à la suite. */
    fun <T> ordered(name: String, items: List<T>, key: (T) -> String): List<T> {
        val order = storage.order(name)
        if (order.isEmpty()) return items
        val pos = HashMap<String, Int>(order.size * 2)
        order.forEachIndexed { i, k -> pos[k] = i }
        return items.sortedBy { pos[key(it)] ?: Int.MAX_VALUE }
    }

    /** Déplace un élément de `from` à `to` dans la liste affichée `keys`, et mémorise le nouvel ordre. */
    fun moveInOrder(name: String, keys: List<String>, from: Int, to: Int) {
        if (from !in keys.indices || to !in keys.indices || from == to) return
        val l = keys.toMutableList()
        l.add(to, l.removeAt(from))
        storage.saveOrder(name, l)
        orderTick++
    }

    fun resetOrder(name: String) {
        storage.saveOrder(name, emptyList())
        orderTick++
    }

    /** Fiche déjà chargée (sans réseau), ou null. */
    fun cachedDetails(e: Entry): Details? = detailsCache[e.key]
    private var loadJob: Job? = null

    val activeProfile: Profile? get() = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    val account: Account? get() = activeProfile?.account

    init {
        if (activeProfile != null && activeId == null) setActive(activeProfile!!.id)
        if (profileChosen) account?.let { load(it) }
    }

    fun onResume() {
        recent = storage.recent()
        tick++
    }

    fun progress(url: String?): Float? {
        @Suppress("UNUSED_VARIABLE") val t = tick
        return url?.let { storage.progress(it) }
    }

    // ---------------------------------------------------------------- Comptes

    private fun setActive(id: String) {
        storage.activeId = id
        activeId = id
        favorites = storage.favorites()
        recent = storage.recent()
        detailsCache.clear()
    }

    /** Choisit un profil (écran « Qui regarde ? » ou réglages) et charge sa liste. */
    fun chooseProfile(id: String) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        val changed = id != activeId || library == null
        setActive(id)
        profileChosen = true
        if (changed) {
            library = null
            fullLibrary = null
            accountInfo = null
            adultUnlocked = false
            load(p.account)
        }
    }

    fun startAddAccount() { error = null; addingAccount = true }
    fun cancelAddAccount() { error = null; addingAccount = false }

    /** Vérifie le compte en chargeant sa liste, puis l'enregistre et l'active. */
    fun addAccount(name: String, acc: Account) {
        val id = "p" + System.currentTimeMillis()
        val profile = Profile(id, name.ifBlank { "Compte ${profiles.size + 1}" }, acc, profiles.size % PROFILE_COLORS.size)
        load(acc) { fixed ->
            profiles = profiles + profile.copy(account = fixed)
            storage.saveProfiles(profiles)
            setActive(id)
            profileChosen = true
            addingAccount = false
        }
    }

    fun renameProfile(id: String, name: String) {
        if (name.isBlank()) return
        profiles = profiles.map { if (it.id == id) it.copy(name = name.trim()) else it }
        storage.saveProfiles(profiles)
    }

    fun deleteProfile(id: String) {
        profiles = profiles.filter { it.id != id }
        storage.saveProfiles(profiles)
        storage.removeProfileData(id)
        if (activeId == id) {
            library = null
            val next = profiles.firstOrNull()
            if (next != null) chooseProfile(next.id) else {
                storage.activeId = null
                activeId = null
            }
        }
    }

    /** Retour à l'écran « Qui regarde ? ». */
    fun switchProfile() {
        if (profiles.size > 1) profileChosen = false
    }

    // ---------------------------------------------------------------- Réglages

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = transform(settings)
        storage.saveSettings(settings)
    }

    // ---------------------------------------------------------------- Contrôle parental

    private fun applyFilter() {
        library = fullLibrary?.let { if (adultUnlocked) it else it.withoutAdult() }
    }

    /** Vrai si le code est bon : les contenus adultes deviennent visibles jusqu'à la fermeture de l'app. */
    fun unlockAdult(pin: String): Boolean {
        if (settings.pin.isBlank() || pin != settings.pin) return false
        adultUnlocked = true
        applyFilter()
        return true
    }

    fun lockAdult() {
        adultUnlocked = false
        applyFilter()
    }

    fun setPin(pin: String) = updateSettings { it.copy(pin = pin) }

    // ---------------------------------------------------------------- Chargement

    fun reload() {
        account?.let { load(it) }
    }

    private fun load(acc: Account, onSuccess: ((Account) -> Unit)? = null) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                val (fixed, lib, info) = withContext(Dispatchers.IO) {
                    when (acc) {
                        is Account.Xtream -> {
                            val (ok, inf) = XtreamApi.connect(acc)
                            Triple(ok, XtreamApi(ok).loadLibrary(), inf)
                        }
                        is Account.M3u -> Triple(acc, Http.readLines(acc.url.trim()) { M3uParser.parse(it) }, null)
                    }
                }
                Epg.account = fixed as? Account.Xtream
                accountInfo = info
                if (onSuccess != null) onSuccess(fixed)
                else if (fixed != acc) {
                    // Adresse corrigée (port trouvé) : on l'enregistre pour la prochaine fois
                    profiles = profiles.map { if (it.account == acc) it.copy(account = fixed) else it }
                    storage.saveProfiles(profiles)
                }
                fullLibrary = lib
                applyFilter()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = Http.explain(e)
            } finally {
                loading = false
            }
        }
    }

    fun toggleFavorite(e: Entry) {
        favorites = if (e.key in favorites) favorites - e.key else favorites + e.key
        storage.setFavorites(favorites)
    }

    suspend fun details(e: Entry): Details? {
        detailsCache[e.key]?.let { return it }
        val acc = account as? Account.Xtream ?: return null
        val d = withContext(Dispatchers.IO) {
            runCatching {
                when (e.kind) {
                    Kind.MOVIE -> XtreamApi(acc).vodInfo(e.id)
                    Kind.SERIES -> if (e.url == null) XtreamApi(acc).seriesInfo(e.id).details else null
                    Kind.LIVE -> null
                }
            }.getOrNull()
        }
        if (d != null) detailsCache[e.key] = d
        return d
    }

    suspend fun seriesInfo(series: Entry): SeriesInfo? = withContext(Dispatchers.IO) {
        val acc = account as? Account.Xtream ?: return@withContext null
        val info = XtreamApi(acc).seriesInfo(series.id)
        detailsCache[series.key] = info.details
        info
    }

    /** Adresse de replay d'une émission passée. */
    fun replayUrl(channel: Entry, p: Program): String? {
        val acc = account as? Account.Xtream ?: return null
        return XtreamApi(acc).replayUrl(channel.id, p)
    }

    /** Titres du même genre : même catégorie d'abord, puis même genre si la fiche est connue. */
    fun similar(e: Entry, limit: Int = 24): List<Entry> {
        val lib = library ?: return emptyList()
        val pool = if (e.kind == Kind.SERIES) lib.series else lib.movies
        val sameCat = pool.filter { it.categoryId == e.categoryId && it.key != e.key }
        val genre = detailsCache[e.key]?.genre?.lowercase()?.split(',', '/', '&')?.map { it.trim() }?.filter { it.length > 2 }.orEmpty()
        val byGenre = if (genre.isEmpty()) emptyList() else pool.filter { o ->
            o.key != e.key && o.categoryId != e.categoryId &&
                detailsCache[o.key]?.genre?.lowercase()?.let { g -> genre.any { g.contains(it) } } == true
        }
        // Mélange stable : toujours le même ordre pour un même titre
        val seed = e.key.hashCode().toLong()
        return (sameCat.shuffled(java.util.Random(seed)) + byGenre).distinctBy { it.key }.take(limit)
    }
}

/** Couleurs des avatars de profil (style Netflix). */
val PROFILE_COLORS = listOf(0xFFE50914, 0xFF2B7BE4, 0xFFF5B50E, 0xFF1DB954, 0xFF8E44AD, 0xFF16A3B8)
