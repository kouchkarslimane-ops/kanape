package fr.perso.kanape

import android.content.Context

class Storage(context: Context) {
    private val prefs = context.getSharedPreferences("zen", Context.MODE_PRIVATE)

    fun loadAccount(): Account? = when (prefs.getString("type", null)) {
        "xtream" -> Account.Xtream(
            prefs.getString("server", "").orEmpty(),
            prefs.getString("user", "").orEmpty(),
            prefs.getString("pass", "").orEmpty(),
        )
        "m3u" -> Account.M3u(prefs.getString("url", "").orEmpty())
        else -> null
    }

    fun saveAccount(account: Account) {
        val e = prefs.edit()
        when (account) {
            is Account.Xtream -> e.putString("type", "xtream")
                .putString("server", account.server)
                .putString("user", account.user)
                .putString("pass", account.pass)
            is Account.M3u -> e.putString("type", "m3u").putString("url", account.url)
        }
        e.apply()
    }

    fun clearAccount() {
        prefs.edit().remove("type").remove("server").remove("user").remove("pass").remove("url").apply()
    }

    fun favorites(): Set<String> = prefs.getStringSet("favs", emptySet()).orEmpty().toSet()

    fun setFavorites(favs: Set<String>) {
        prefs.edit().putStringSet("favs", favs).apply()
    }

    // ---- Récemment regardé (clés de la bibliothèque, du plus récent au plus ancien)

    fun recent(): List<String> =
        prefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun addRecent(key: String) {
        val list = (listOf(key) + recent().filter { it != key }).take(50)
        prefs.edit().putString("recent", list.joinToString("\n")).apply()
    }

    // ---- Reprise de lecture (films et épisodes) : "position:durée" en millisecondes

    private val positions = context.getSharedPreferences("positions_v2", Context.MODE_PRIVATE)

    private fun posKey(url: String) = url.hashCode().toString()

    fun position(url: String): Long =
        positions.getString(posKey(url), null)?.substringBefore(':')?.toLongOrNull() ?: 0L

    /** Avancement entre 0 et 1, ou null si jamais commencé / terminé. */
    fun progress(url: String): Float? {
        val raw = positions.getString(posKey(url), null) ?: return null
        val pos = raw.substringBefore(':').toLongOrNull() ?: return null
        val dur = raw.substringAfter(':', "").toLongOrNull() ?: return null
        return if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else null
    }

    fun savePosition(url: String, positionMs: Long, durationMs: Long) {
        val key = posKey(url)
        val nearEnd = durationMs > 0 && positionMs > durationMs - 90_000
        if (positionMs < 30_000 || nearEnd) positions.edit().remove(key).apply()
        else positions.edit().putString(key, "$positionMs:${durationMs.coerceAtLeast(0)}").apply()
    }
}
