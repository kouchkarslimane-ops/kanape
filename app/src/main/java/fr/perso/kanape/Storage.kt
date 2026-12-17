package fr.perso.kanape

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tout est stocké sur l'appareil : comptes, favoris, récents, positions, réglages.
 * Favoris et récents sont propres à chaque compte.
 */
class Storage(context: Context) {
    private val prefs = context.getSharedPreferences("zen", Context.MODE_PRIVATE)
    private val positions = context.getSharedPreferences("positions_v2", Context.MODE_PRIVATE)

    init { migrate() }

    // ---------------------------------------------------------------- Comptes

    fun profiles(): List<Profile> {
        val raw = prefs.getString("profiles", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.toProfile() }
        }.getOrDefault(emptyList())
    }

    fun saveProfiles(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("profiles", arr.toString()).apply()
    }

    var activeId: String?
        get() = prefs.getString("active", null)
        set(v) { prefs.edit().putString("active", v).apply() }

    fun removeProfileData(id: String) {
        prefs.edit().remove("$id:favs").remove("$id:recent").apply()
    }

    /** Ancienne version (un seul compte) → premier profil. */
    private fun migrate() {
        if (prefs.contains("profiles")) return
        val acc = when (prefs.getString("type", null)) {
            "xtream" -> Account.Xtream(
                prefs.getString("server", "").orEmpty(), prefs.getString("user", "").orEmpty(),
                prefs.getString("pass", "").orEmpty(),
            )
            "m3u" -> Account.M3u(prefs.getString("url", "").orEmpty())
            else -> null
        } ?: return
        val p = Profile("p1", "Mon compte", acc, 0)
        val e = prefs.edit()
        e.putString("profiles", JSONArray().put(p.toJson()).toString()).putString("active", p.id)
        prefs.getStringSet("favs", null)?.let { e.putStringSet("p1:favs", it) }
        prefs.getString("recent", null)?.let { e.putString("p1:recent", it) }
        e.apply()
    }

    // ---------------------------------------------------------------- Favoris et récents (par compte)

    private fun scoped(k: String) = "${activeId ?: "p0"}:$k"

    fun favorites(): Set<String> = prefs.getStringSet(scoped("favs"), emptySet()).orEmpty().toSet()

    fun setFavorites(favs: Set<String>) {
        prefs.edit().putStringSet(scoped("favs"), favs).apply()
    }

    fun recent(): List<String> =
        prefs.getString(scoped("recent"), "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun addRecent(key: String) {
        val list = (listOf(key) + recent().filter { it != key }).take(50)
        prefs.edit().putString(scoped("recent"), list.joinToString("\n")).apply()
    }

    // ---------------------------------------------------------------- Réglages

    /** Ordre choisi par l'utilisateur pour une liste (catégories, chaînes d'une catégorie), propre au compte. */
    fun order(name: String): List<String> =
        prefs.getString(scoped("order:$name"), "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun saveOrder(name: String, keys: List<String>) {
        prefs.edit().apply { if (keys.isEmpty()) remove(scoped("order:$name")) else putString(scoped("order:$name"), keys.joinToString("\n")) }.apply()
    }

    fun settings(): AppSettings {
        val o = runCatching { JSONObject(prefs.getString("settings", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val d = AppSettings()
        return AppSettings(
            quality = runCatching { Quality.valueOf(o.optString("quality", d.quality.name)) }.getOrDefault(d.quality),
            subtitles = o.optString("subtitles", d.subtitles),
            audio = o.optString("audio", d.audio),
            upIsNext = o.optBoolean("upIsNext", d.upIsNext),
            autoNext = o.optBoolean("autoNext", d.autoNext),
            splash = o.optBoolean("splash", d.splash),
            format = o.optInt("format", d.format),
            pin = o.optString("pin", d.pin),
        )
    }

    fun saveSettings(s: AppSettings) {
        val o = JSONObject()
            .put("quality", s.quality.name).put("subtitles", s.subtitles).put("audio", s.audio)
            .put("upIsNext", s.upIsNext).put("autoNext", s.autoNext).put("splash", s.splash).put("format", s.format).put("pin", s.pin)
        prefs.edit().putString("settings", o.toString()).apply()
    }

    // ---------------------------------------------------------------- Reprise de lecture : "position:durée" en ms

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

private fun Profile.toJson(): JSONObject {
    val o = JSONObject().put("id", id).put("name", name).put("color", color)
    when (account) {
        is Account.Xtream -> o.put("type", "xtream").put("server", account.server)
            .put("user", account.user).put("pass", account.pass)
        is Account.M3u -> o.put("type", "m3u").put("url", account.url)
    }
    return o
}

private fun JSONObject.toProfile(): Profile? {
    val acc = when (optString("type")) {
        "xtream" -> Account.Xtream(optString("server"), optString("user"), optString("pass"))
        "m3u" -> Account.M3u(optString("url"))
        else -> return null
    }
    return Profile(optString("id"), optString("name", "Compte"), acc, optInt("color", 0))
}
