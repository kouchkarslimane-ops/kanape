package fr.perso.kanape

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Photos des acteurs, prises sur Wikipédia (gratuit, sans clé ni compte).
 * On vérifie que la page trouvée parle bien d'un acteur, d'une actrice, d'un chanteur, d'un réalisateur…
 * pour éviter les homonymes. Résultats gardés en mémoire et sur l'appareil.
 */
object ActorPhotos {
    /** Wikipédia demande que chaque application s'identifie. */
    const val AGENT = "KanapeApp/1.2 (lecteur IPTV personnel Android)"

    private val memory = HashMap<String, String>()   // "" = pas de photo trouvée
    private val KEYWORDS = listOf(
        "actor", "actress", "singer", "rapper", "director", "comedian", "model", "presenter", "entertainer", "idol", "musician", "filmmaker", "screenwriter",
        "acteur", "actrice", "chanteu", "réalisat", "humoriste", "comédien", "mannequin", "animat", "rappeu", "scénariste", "cinéaste",
    )

    suspend fun get(context: Context, name: String): String? {
        val key = name.trim().lowercase()
        if (key.isBlank()) return null
        memory[key]?.let { return it.ifBlank { null } }
        val prefs = context.getSharedPreferences("actor_photos", Context.MODE_PRIVATE)
        prefs.getString(key, null)?.let { memory[key] = it; return it.ifBlank { null } }

        val found = withContext(Dispatchers.IO) {
            listOf("en", "fr", "ko").firstNotNullOfOrNull { lang -> runCatching { lookup(lang, name.trim()) }.getOrNull() }
        }
        memory[key] = found.orEmpty()
        prefs.edit().putString(key, found.orEmpty()).apply()
        return found
    }

    private fun lookup(lang: String, name: String): String? {
        val title = URLEncoder.encode(name.replace(' ', '_'), "UTF-8").replace("+", "%20")
        val text = Http.getText("https://$lang.wikipedia.org/api/rest_v1/page/summary/$title?redirect=true", AGENT, quick = true)
        val o = JSONObject(text)
        if (o.optString("type") == "disambiguation") return null
        val desc = (o.optString("description") + " " + o.optString("extract").take(300)).lowercase()
        if (KEYWORDS.none { desc.contains(it) }) return null
        return o.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null }
    }
}
