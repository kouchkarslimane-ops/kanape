package fr.perso.kanape

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)

    var account by mutableStateOf(storage.loadAccount())
        private set
    var library by mutableStateOf<Library?>(null)
        private set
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

    fun onResume() {
        recent = storage.recent()
        tick++
    }

    fun progress(url: String?): Float? {
        @Suppress("UNUSED_VARIABLE") val t = tick
        return url?.let { storage.progress(it) }
    }

    init {
        account?.let { load(it, save = false) }
    }

    fun login(acc: Account) = load(acc, save = true)

    fun reload() {
        account?.let { load(it, save = false) }
    }

    fun logout() {
        storage.clearAccount()
        account = null
        library = null
        error = null
    }

    private fun load(acc: Account, save: Boolean) {
        if (loading) return
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val lib = withContext(Dispatchers.IO) {
                    when (acc) {
                        is Account.Xtream -> XtreamApi(acc).run {
                            checkAuth()
                            loadLibrary()
                        }
                        is Account.M3u -> Http.readLines(acc.url.trim()) { M3uParser.parse(it) }
                    }
                }
                if (save) storage.saveAccount(acc)
                account = acc
                library = lib
            } catch (e: Exception) {
                error = e.message ?: "Erreur inconnue"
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
                    Kind.SERIES -> if (e.url == null) XtreamApi(acc).seriesInfo(e.id).first else null
                    Kind.LIVE -> null
                }
            }.getOrNull()
        }
        if (d != null) detailsCache[e.key] = d
        return d
    }

    suspend fun seriesInfo(series: Entry): Pair<Details?, List<Episode>> = withContext(Dispatchers.IO) {
        val acc = account as? Account.Xtream ?: return@withContext null to emptyList<Episode>()
        val (d, eps) = XtreamApi(acc).seriesInfo(series.id)
        detailsCache[series.key] = d
        d to eps
    }
}
