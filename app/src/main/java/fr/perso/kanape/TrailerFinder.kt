package fr.perso.kanape

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

/**
 * Trouve une bande-annonce sur YouTube quand le fournisseur n'en donne pas :
 * recherche « titre année bande annonce », lecture de la page de résultats, choix du meilleur résultat
 * (titre contenant « bande-annonce », « trailer » ou « teaser » et les mots du film), sans clé ni compte.
 * Le résultat est gardé sur l'appareil.
 */
object TrailerFinder {
    private const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private val RESULT = Regex(""""videoRenderer":\{"videoId":"([A-Za-z0-9_-]{11})".{0,1500}?"title":\{"runs":\[\{"text":"((?:[^"\\]|\\.)*)"""")
    private val TRAILER_WORDS = listOf("bande annonce", "bande-annonce", "trailer", "teaser", "official", "officielle", "vf", "vostfr")

    fun youtubeId(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return null
        Regex("""(?:v=|youtu\.be/|embed/|shorts/)([A-Za-z0-9_-]{11})""").find(t)?.let { return it.groupValues[1] }
        return t.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
    }

    suspend fun find(context: Context, key: String, title: String, year: String?): String? {
        val prefs = context.getSharedPreferences("trailers", Context.MODE_PRIVATE)
        prefs.getString(key, null)?.let { return it.ifBlank { null } }
        val found = withContext(Dispatchers.IO) {
            val y = year?.takeIf { it.length == 4 }.orEmpty()
            listOf("$title $y bande annonce", "$title $y trailer", "$title bande annonce")
                .map { it.replace(Regex("\\s+"), " ").trim() }.distinct()
                .firstNotNullOfOrNull { q -> runCatching { search(q, title) }.getOrNull() }
        }
        prefs.edit().putString(key, found.orEmpty()).apply()
        return found
    }

    private fun search(query: String, title: String): String? {
        val url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8") + "&hl=fr&gl=FR"
        val req = Request.Builder().url(url)
            .header("User-Agent", BROWSER)
            .header("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.8")
            // Évite la page de consentement aux cookies (Europe)
            .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
            .build()
        val html = Http.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            r.body?.string().orEmpty()
        }
        val results = RESULT.findAll(html).take(8).map { it.groupValues[1] to normalize(it.groupValues[2]) }.toList()
        if (results.isEmpty()) return null
        val words = normalize(title).split(Regex("[^a-z0-9]+")).filter { it.length > 2 }
        fun score(t: String): Int =
            (if (TRAILER_WORDS.any { t.contains(it) }) 10 else 0) + words.count { t.contains(it) } * 3
        // Le meilleur score, et à égalité le premier résultat de YouTube
        return results.withIndex().maxByOrNull { (i, r) -> score(r.second) * 10 - i }?.value?.first
    }
}
