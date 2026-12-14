package fr.perso.kanape

import java.text.Normalizer

enum class Kind { LIVE, MOVIE, SERIES }

data class Category(val id: String, val name: String)

/** Une chaîne, un film ou une série. [url] est null pour une série Xtream (épisodes chargés à part). */
data class Entry(
    val id: String,
    val name: String,
    val logo: String?,
    val categoryId: String,
    val kind: Kind,
    val url: String?,
    /** Date d'ajout chez le fournisseur (ms), 0 si inconnue. */
    val added: Long = 0,
    /** Note sur 10, 0 si inconnue. */
    val rating: Float = 0f,
    /** Numéro de chaîne officiel du fournisseur, 0 si inconnu. */
    val num: Int = 0,
    /** Jours de replay disponibles (0 = pas de replay). */
    val archiveDays: Int = 0,
    val adult: Boolean = false,
    val radio: Boolean = false,
) {
    val key: String = "${kind.name}:$id"
    val search: String = normalize(name)
    /** Titre affiché, sans les étiquettes du fournisseur (« FR - », « (2023) », « (KR) »…). */
    val title: String = cleanTitle(name)
}

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val url: String,
    val image: String?,
    val plot: String? = null,
    val duration: String? = null,
    val rating: String? = null,
    val airDate: String? = null,
)

data class SeasonInfo(val number: Int, val name: String?, val overview: String?, val cover: String?)

data class SeriesInfo(val details: Details, val episodes: List<Episode>, val seasons: List<SeasonInfo>)

/** Informations d'abonnement renvoyées par le serveur à la connexion. */
data class AccountInfo(
    val status: String = "",
    /** Expiration en ms, null = illimité ou inconnu. */
    val expires: Long? = null,
    val created: Long? = null,
    val maxConnections: Int = 0,
    val activeConnections: Int = 0,
    val trial: Boolean = false,
    val formats: List<String> = emptyList(),
    val timezone: String? = null,
    val serverUrl: String = "",
)

sealed class Account {
    data class Xtream(val server: String, val user: String, val pass: String) : Account()
    data class M3u(val url: String) : Account()
}

data class Library(
    val live: List<Entry>,
    val movies: List<Entry>,
    val series: List<Entry>,
    val liveCats: List<Category>,
    val movieCats: List<Category>,
    val seriesCats: List<Category>,
    val radios: List<Entry> = emptyList(),
) {
    val byKey: Map<String, Entry> by lazy { (live + movies + series + radios).associateBy { it.key } }
    val liveCatNames: Map<String, String> by lazy { liveCats.associate { it.id to it.name } }

    val adultCount: Int get() = (live + movies + series + radios).count { it.adult }

    /** Même bibliothèque sans les contenus adultes (et sans les catégories devenues vides). */
    fun withoutAdult(): Library {
        if (adultCount == 0) return this
        val l = live.filter { !it.adult }
        val m = movies.filter { !it.adult }
        val s = series.filter { !it.adult }
        fun keep(cats: List<Category>, items: List<Entry>): List<Category> {
            val used = items.mapTo(HashSet()) { it.categoryId }
            return cats.filter { it.id in used }
        }
        return Library(l, m, s, keep(liveCats, l), keep(movieCats, m), keep(seriesCats, s), radios.filter { !it.adult })
    }
}

/** Fiche détaillée (synopsis, image de fond…), chargée à la demande. */
data class Details(
    val plot: String?,
    val backdrop: String?,
    val year: String?,
    val rating: String?,
    val genre: String?,
    val duration: String?,
    /** Identifiant ou adresse YouTube de la bande-annonce. */
    val trailer: String? = null,
    val cast: List<String> = emptyList(),
    val director: String? = null,
    /** Badges techniques : « 4K », « HDR », « HEVC », « 5.1 », « Dolby »… */
    val tech: List<String> = emptyList(),
    val age: String? = null,
    val country: String? = null,
)

/** Un compte IPTV enregistré, présenté comme un profil (écran « Qui regarde ? »). */
data class Profile(val id: String, val name: String, val account: Account, val color: Int)

/** Qualité vidéo maximale souhaitée. */
enum class Quality(val label: String, val maxHeight: Int) {
    AUTO("Automatique (la meilleure possible)", Int.MAX_VALUE),
    UHD("4K · 2160p", 2160),
    FHD("Full HD · 1080p", 1080),
    HD("HD · 720p", 720),
    SD("SD · 480p", 480),
    LOW("Économie de données · 360p", 360),
}

/** Langues proposées pour les sous-titres et l'audio (code ISO 639-1 → nom affiché). */
val LANGUAGES = listOf(
    "fr" to "Français", "en" to "Anglais", "ar" to "Arabe", "es" to "Espagnol", "de" to "Allemand",
    "it" to "Italien", "pt" to "Portugais", "tr" to "Turc", "nl" to "Néerlandais", "ru" to "Russe",
    "pl" to "Polonais", "ro" to "Roumain", "ja" to "Japonais", "ko" to "Coréen", "zh" to "Chinois", "hi" to "Hindi",
)

fun languageName(code: String?): String {
    if (code.isNullOrBlank() || code == "und") return "Inconnue"
    val short = code.take(2).lowercase()
    LANGUAGES.firstOrNull { it.first == short }?.let { return it.second }
    val n = java.util.Locale(code).getDisplayLanguage(java.util.Locale.FRENCH)
    return if (n.isBlank()) code else n.replaceFirstChar { it.uppercase() }
}

data class AppSettings(
    val quality: Quality = Quality.AUTO,
    /** "off" = désactivés, sinon code de langue. */
    val subtitles: String = "off",
    val audio: String = "fr",
    val upIsNext: Boolean = true,
    val autoNext: Boolean = true,
    val splash: Boolean = true,
    /** 0 = Adapter, 1 = Remplir, 2 = Étirer */
    val format: Int = 0,
    /** Code parental (4 chiffres) ; vide = pas encore créé. */
    val pin: String = "",
)

/** Élément à lire dans le lecteur. */
data class Playable(
    val title: String,
    val url: String,
    val live: Boolean,
    /** Clé de l'élément de la bibliothèque (pour « Continuer à regarder »). */
    val key: String? = null,
    val logo: String? = null,
    /** Catégorie affichée dans le bandeau de zapping. */
    val group: String? = null,
    /** Numéro de chaîne officiel (0 = inconnu). */
    val num: Int = 0,
    /** Radio : pas d'image, on affiche le logo en grand. */
    val radio: Boolean = false,
)

/** File de lecture partagée entre l'écran principal et le lecteur. */
object PlayQueue {
    var items: List<Playable> = emptyList()
    var index: Int = 0
    /** Toutes les chaînes, pour aller à un numéro tapé au clavier même hors de la catégorie. */
    var allLive: List<Playable> = emptyList()
}

private val MARKS = Regex("\\p{Mn}+")
private val TAG_PREFIX = Regex("^\\s*(?:\\[[^\\]]{1,12}\\]|[A-Z0-9+]{2,6})\\s*[-|:]\\s+")
private val TAG_SUFFIX = Regex("\\s*[\\[(](?:\\d{4}|[A-Z]{2,4}|MULTI|VOSTFR|VF|VO|4K|HD|FHD|UHD|HDR)[\\])]\\s*$")

fun cleanTitle(raw: String): String {
    var t = raw.trim()
    repeat(2) { t = TAG_PREFIX.replace(t, "") }
    repeat(3) { t = TAG_SUFFIX.replace(t, "") }
    return t.ifBlank { raw.trim() }
}

fun normalize(s: String): String =
    MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()
