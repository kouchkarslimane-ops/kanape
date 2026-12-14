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
) {
    val key: String = "${kind.name}:$id"
    val search: String = normalize(name)
}

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val url: String,
    val image: String?,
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
) {
    val byKey: Map<String, Entry> by lazy { (live + movies + series).associateBy { it.key } }
    val liveCatNames: Map<String, String> by lazy { liveCats.associate { it.id to it.name } }
}

/** Fiche détaillée (synopsis, image de fond…), chargée à la demande. */
data class Details(
    val plot: String?,
    val backdrop: String?,
    val year: String?,
    val rating: String?,
    val genre: String?,
    val duration: String?,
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
)

/** File de lecture partagée entre l'écran principal et le lecteur. */
object PlayQueue {
    var items: List<Playable> = emptyList()
    var index: Int = 0
}

private val MARKS = Regex("\\p{Mn}+")

fun normalize(s: String): String =
    MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()
