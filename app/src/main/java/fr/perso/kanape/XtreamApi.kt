package fr.perso.kanape

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** Extension utilisée pour les chaînes en direct. "ts" marche sur presque tous les panneaux Xtream ; "m3u8" est une alternative. */
private const val LIVE_EXT = "ts"

class XtreamApi(private val acc: Account.Xtream) {

    val base: String = acc.server.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
    }

    private val qUser = URLEncoder.encode(acc.user, "UTF-8")
    private val qPass = URLEncoder.encode(acc.pass, "UTF-8")

    private fun call(params: String): String =
        Http.getText("$base/player_api.php?username=$qUser&password=$qPass$params")

    /** Vérifie le compte avec un agent donné (essai rapide). */
    fun checkAuth(ua: String? = null, quick: Boolean = false) {
        val text = Http.getText("$base/player_api.php?username=$qUser&password=$qPass", ua, quick = quick)
        val json = try {
            JSONObject(text.trim())
        } catch (e: org.json.JSONException) {
            throw IOException("Réponse inattendue : vérifie l'adresse du serveur")
        }
        val info = json.optJSONObject("user_info")
            ?: throw IOException("Réponse inattendue : vérifie l'adresse du serveur")
        if (info.optInt("auth", 0) != 1) {
            val status = info.optString("status", "")
            throw AuthRefused(
                if (status.equals("Expired", true)) "Ton abonnement a expiré chez ton fournisseur."
                else "Identifiant ou mot de passe refusé. Vérifie-les (attention aux espaces et aux majuscules)."
            )
        }
    }

    companion object {
        /**
         * Trouve une façon de se connecter qui marche : l'adresse telle quelle avec chaque agent,
         * puis, si aucun port n'est indiqué, les ports Xtream courants. Renvoie le compte corrigé
         * (adresse avec le bon port) et retient l'agent dans [Http.userAgent].
         */
        fun connect(acc: Account.Xtream): Account.Xtream {
            val urls = candidates(acc.server)
            val main = acc.copy(server = urls.first())
            var firstError: Exception? = null

            // 1) Exactement comme la première version : adresse telle quelle, agent VLC, délais normaux.
            //    Les erreurs 5xx sont souvent passagères (serveur surchargé) : on réessaie un peu plus tard.
            for (attempt in 0 until 3) {
                try {
                    XtreamApi(main).checkAuth(Http.USER_AGENTS[0], quick = false)
                    Http.userAgent = Http.USER_AGENTS[0]
                    return main
                } catch (e: AuthRefused) {
                    throw e
                } catch (e: HttpError) {
                    if (firstError == null) firstError = e
                    if (e.code !in 500..599) break
                    Thread.sleep(1500L * (attempt + 1))
                } catch (e: java.net.UnknownHostException) {
                    throw e
                } catch (e: Exception) {
                    if (firstError == null) firstError = e
                    break
                }
            }

            // 2) Même adresse, autres façons de se présenter (si le serveur refuse l'agent).
            for (ua in Http.USER_AGENTS.drop(1)) {
                try {
                    XtreamApi(main).checkAuth(ua, quick = false)
                    Http.userAgent = ua
                    return main
                } catch (e: AuthRefused) {
                    throw e
                } catch (e: Exception) {
                    // on garde la première erreur, la plus parlante
                }
            }

            // 3) Seulement si le serveur ne répondait pas du tout et qu'aucun port n'est indiqué : ports courants.
            val noAnswer = firstError is java.net.ConnectException || firstError is java.net.SocketTimeoutException
            if (noAnswer) {
                for (server in urls.drop(1)) {
                    try {
                        val alt = acc.copy(server = server)
                        XtreamApi(alt).checkAuth(Http.USER_AGENTS[0], quick = true)
                        Http.userAgent = Http.USER_AGENTS[0]
                        return alt
                    } catch (e: AuthRefused) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
            throw firstError ?: IOException("Connexion impossible")
        }

        private fun candidates(raw: String): List<String> {
            val clean = raw.trim().trimEnd('/').let {
                if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
            }.substringBefore("/player_api.php").substringBefore("/get.php")
            val uri = runCatching { java.net.URI(clean) }.getOrNull() ?: return listOf(clean)
            val host = uri.host ?: return listOf(clean)
            if (uri.port != -1) return listOf(clean)
            val scheme = uri.scheme ?: "http"
            return listOf(clean, "$scheme://$host:8080", "$scheme://$host:25461", "$scheme://$host:8000", "$scheme://$host:2095")
                .distinct()
        }
    }

    private fun categories(action: String): List<Category> =
        array(call("&action=$action")).objects().map {
            Category(it.s("category_id"), it.s("category_name").ifBlank { "Sans nom" })
        }

    suspend fun loadLibrary(): Library = coroutineScope {
        val liveCats = async { runCatching { categories("get_live_categories") }.getOrDefault(emptyList()) }
        val vodCats = async { runCatching { categories("get_vod_categories") }.getOrDefault(emptyList()) }
        val seriesCats = async { runCatching { categories("get_series_categories") }.getOrDefault(emptyList()) }

        val live = async {
            runCatching {
                array(call("&action=get_live_streams")).objects().map {
                    val id = it.s("stream_id")
                    Entry(id, it.s("name"), it.s("stream_icon").ifBlank { null }, it.s("category_id"),
                        Kind.LIVE, "$base/live/${acc.user}/${acc.pass}/$id.$LIVE_EXT")
                }
            }.getOrDefault(emptyList())
        }
        val movies = async {
            runCatching {
                array(call("&action=get_vod_streams")).objects().map {
                    val id = it.s("stream_id")
                    val ext = it.s("container_extension").ifBlank { "mp4" }
                    Entry(id, it.s("name"), it.s("stream_icon").ifBlank { null }, it.s("category_id"),
                        Kind.MOVIE, "$base/movie/${acc.user}/${acc.pass}/$id.$ext")
                }
            }.getOrDefault(emptyList())
        }
        val series = async {
            runCatching {
                array(call("&action=get_series")).objects().map {
                    Entry(it.s("series_id"), it.s("name"), it.s("cover").ifBlank { null }, it.s("category_id"),
                        Kind.SERIES, null)
                }
            }.getOrDefault(emptyList())
        }

        val lib = Library(
            live.await().distinctBy { it.key },
            movies.await().distinctBy { it.key },
            series.await().distinctBy { it.key },
            liveCats.await(), vodCats.await(), seriesCats.await(),
        )
        if (lib.live.isEmpty() && lib.movies.isEmpty() && lib.series.isEmpty()) {
            throw IOException("Aucun contenu reçu du serveur")
        }
        lib
    }

    /** Programme TV d'une chaîne : émission en cours et suivantes. */
    fun shortEpg(streamId: String, limit: Int): List<Program> {
        val o = JSONObject(call("&action=get_short_epg&stream_id=$streamId&limit=$limit"))
        val arr = o.optJSONArray("epg_listings") ?: return emptyList()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        fun time(ts: String, txt: String): Long? =
            ts.toLongOrNull()?.times(1000) ?: runCatching { fmt.parse(txt)?.time }.getOrNull()
        return arr.objects().mapNotNull { e ->
            val start = time(e.s("start_timestamp"), e.s("start")) ?: return@mapNotNull null
            val end = time(e.s("stop_timestamp"), e.s("end").ifBlank { e.s("stop") }) ?: return@mapNotNull null
            if (end <= start) return@mapNotNull null
            Program(b64(e.s("title")).ifBlank { "Programme" }, b64(e.s("description")), start, end)
        }.sortedBy { it.start }.distinctBy { it.start }
    }

    fun vodInfo(vodId: String): Details {
        val json = JSONObject(call("&action=get_vod_info&vod_id=$vodId"))
        return (json.optJSONObject("info") ?: JSONObject()).toDetails()
    }

    /** Fiche + épisodes d'une série, en un seul appel. */
    fun seriesInfo(seriesId: String): Pair<Details, List<Episode>> {
        val json = JSONObject(call("&action=get_series_info&series_id=$seriesId"))
        val details = (json.optJSONObject("info") ?: JSONObject()).toDetails()
        val out = mutableListOf<Episode>()

        fun add(seasonKey: String?, arr: JSONArray) {
            arr.objects().forEach { e ->
                val id = e.s("id")
                val ext = e.s("container_extension").ifBlank { "mp4" }
                out += Episode(
                    id = id,
                    title = e.s("title").ifBlank { "Épisode" },
                    season = e.s("season").toIntOrNull() ?: seasonKey?.toIntOrNull() ?: 1,
                    number = e.s("episode_num").toIntOrNull() ?: 0,
                    url = "$base/series/${acc.user}/${acc.pass}/$id.$ext",
                    image = e.optJSONObject("info")?.s("movie_image")?.ifBlank { null },
                )
            }
        }

        when (val eps = json.opt("episodes")) {
            is JSONObject -> eps.keys().forEach { k -> eps.optJSONArray(k)?.let { add(k, it) } }
            is JSONArray -> for (i in 0 until eps.length()) eps.optJSONArray(i)?.let { add(null, it) }
        }
        return details to out.sortedWith(compareBy({ it.season }, { it.number }))
    }
}

private fun JSONObject.toDetails(): Details {
    val backdrop = when (val b = opt("backdrop_path")) {
        is JSONArray -> b.optString(0, "").ifBlank { null }
        is String -> b.ifBlank { null }
        else -> null
    }
    return Details(
        plot = s("plot").ifBlank { s("description") }.ifBlank { null },
        backdrop = backdrop ?: s("cover_big").ifBlank { null },
        year = s("releasedate").ifBlank { s("releaseDate") }.take(4).ifBlank { null },
        rating = s("rating").takeIf { it.isNotBlank() && it != "0" },
        genre = s("genre").ifBlank { null },
        duration = s("duration").ifBlank { null },
        trailer = s("youtube_trailer").ifBlank { s("trailer") }.ifBlank { null },
        cast = s("cast").ifBlank { s("actors") }.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }.take(15),
        director = s("director").ifBlank { null },
    )
}

/** Les serveurs Xtream envoient titres et descriptifs en base64 (parfois en clair). */
private fun b64(s: String): String {
    if (s.isBlank()) return ""
    return try {
        val d = String(android.util.Base64.decode(s, android.util.Base64.DEFAULT), Charsets.UTF_8).trim()
        if (d.isBlank() || d.contains('\uFFFD') || d.any { it.code < 9 }) s else d
    } catch (e: IllegalArgumentException) {
        s
    }
}

private fun array(text: String): JSONArray {
    val t = text.trim()
    return if (t.startsWith("[")) JSONArray(t) else JSONArray()
}

private fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.s(key: String): String =
    if (!has(key) || isNull(key)) "" else optString(key, "")
