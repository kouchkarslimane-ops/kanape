package fr.perso.kanape

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** Catégories reconnues comme « adultes » par leur nom, quand le fournisseur ne le signale pas. */
private val ADULT_NAME = Regex("""(?i)\b(adult|adulte|xxx|porn|18\s*\+|\+\s*18|for adults)\b""")

class XtreamApi(private val acc: Account.Xtream) {

    val base: String = acc.server.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
    }

    private val qUser = URLEncoder.encode(acc.user, "UTF-8")
    private val qPass = URLEncoder.encode(acc.pass, "UTF-8")

    private fun call(params: String): String =
        Http.getText("$base/player_api.php?username=$qUser&password=$qPass$params")

    /** Vérifie le compte avec un agent donné (essai rapide). */
    fun checkAuth(ua: String? = null, quick: Boolean = false): AccountInfo {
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
        val server = json.optJSONObject("server_info") ?: JSONObject()
        val formats = info.optJSONArray("allowed_output_formats")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        fun ts(k: String) = info.s(k).toLongOrNull()?.takeIf { it > 0 }?.times(1000)
        return AccountInfo(
            status = info.s("status"),
            expires = ts("exp_date"),
            created = ts("created_at"),
            maxConnections = info.s("max_connections").toIntOrNull() ?: 0,
            activeConnections = info.s("active_cons").toIntOrNull() ?: 0,
            trial = info.s("is_trial") == "1",
            formats = formats,
            timezone = server.s("timezone").ifBlank { null },
            serverUrl = base.removePrefix("http://").removePrefix("https://"),
        )
    }

    companion object {
        /**
         * Trouve une façon de se connecter qui marche : l'adresse telle quelle avec chaque agent,
         * puis, si aucun port n'est indiqué, les ports Xtream courants. Renvoie le compte corrigé
         * (adresse avec le bon port) et retient l'agent dans [Http.userAgent].
         */
        /** Extension des flux directs : « ts » si le fournisseur l'autorise, sinon « m3u8 ». */
        @Volatile
        var liveExt: String = "ts"

        /** Fuseau horaire du serveur (pour les adresses de replay). */
        @Volatile
        var serverZone: java.util.TimeZone = java.util.TimeZone.getDefault()

        private fun remember(info: AccountInfo) {
            liveExt = if (info.formats.isEmpty() || "ts" in info.formats) "ts" else if ("m3u8" in info.formats) "m3u8" else info.formats.first()
            info.timezone?.let { serverZone = java.util.TimeZone.getTimeZone(it) }
        }

        fun connect(acc: Account.Xtream): Pair<Account.Xtream, AccountInfo> {
            val urls = candidates(acc.server)
            val main = acc.copy(server = urls.first())
            var firstError: Exception? = null

            // 1) Exactement comme la première version : adresse telle quelle, agent VLC, délais normaux.
            //    Les erreurs 5xx sont souvent passagères (serveur surchargé) : on réessaie un peu plus tard.
            for (attempt in 0 until 3) {
                try {
                    val info = XtreamApi(main).checkAuth(Http.USER_AGENTS[0], quick = false)
                    Http.userAgent = Http.USER_AGENTS[0]
                    remember(info)
                    return main to info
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
                    val info = XtreamApi(main).checkAuth(ua, quick = false)
                    Http.userAgent = ua
                    remember(info)
                    return main to info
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
                        val info = XtreamApi(alt).checkAuth(Http.USER_AGENTS[0], quick = true)
                        Http.userAgent = Http.USER_AGENTS[0]
                        remember(info)
                        return alt to info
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

    /** Catégories + identifiants des catégories adultes (signalées ou reconnues par leur nom). */
    private fun categories(action: String): Pair<List<Category>, Set<String>> {
        val objs = array(call("&action=$action")).objects()
        val cats = objs.map { Category(it.s("category_id"), it.s("category_name").ifBlank { "Sans nom" }) }
        val adult = objs.filter { it.s("is_adult") == "1" || ADULT_NAME.containsMatchIn(it.s("category_name")) }
            .map { it.s("category_id") }.toSet()
        return cats to adult
    }

    /** Lit une liste Xtream (tableau, ou objet indexé chez certains panneaux) objet par objet. */
    private fun streamEntries(action: String, map: (Map<String, String>) -> Entry?): List<Entry> =
        Http.readStream("$base/player_api.php?username=$qUser&password=$qPass&action=$action") { reader ->
            val out = ArrayList<Entry>()
            val jr = android.util.JsonReader(reader)
            jr.isLenient = true
            fun readObj(): Map<String, String> {
                val m = HashMap<String, String>(24)
                jr.beginObject()
                while (jr.hasNext()) {
                    val k = jr.nextName()
                    when (jr.peek()) {
                        android.util.JsonToken.STRING, android.util.JsonToken.NUMBER -> m[k] = jr.nextString()
                        android.util.JsonToken.BOOLEAN -> m[k] = jr.nextBoolean().toString()
                        android.util.JsonToken.NULL -> jr.nextNull()
                        else -> jr.skipValue()   // sous-objets (images, infos…) : inutiles ici
                    }
                }
                jr.endObject()
                return m
            }
            when (jr.peek()) {
                android.util.JsonToken.BEGIN_ARRAY -> {
                    jr.beginArray()
                    while (jr.hasNext()) {
                        if (jr.peek() == android.util.JsonToken.BEGIN_OBJECT) map(readObj())?.let { out.add(it) } else jr.skipValue()
                    }
                    jr.endArray()
                }
                android.util.JsonToken.BEGIN_OBJECT -> {
                    jr.beginObject()
                    while (jr.hasNext()) {
                        jr.nextName()
                        if (jr.peek() == android.util.JsonToken.BEGIN_OBJECT) map(readObj())?.let { out.add(it) } else jr.skipValue()
                    }
                    jr.endObject()
                }
                else -> {}
            }
            out
        }

    private fun Map<String, String>.v(key: String): String = this[key].orEmpty()

    private fun Map<String, String>.added(vararg keys: String): Long =
        keys.firstNotNullOfOrNull { v(it).toDoubleOrNull()?.toLong()?.takeIf { x -> x > 0 } }?.times(1000) ?: 0L

    private fun Map<String, String>.rating10(): Float =
        v("rating").replace(',', '.').toFloatOrNull()?.takeIf { it > 0 }
            ?: v("rating_5based").replace(',', '.').toFloatOrNull()?.times(2) ?: 0f

    private fun JSONObject.addedMs(vararg keys: String): Long =
        keys.firstNotNullOfOrNull { s(it).toLongOrNull()?.takeIf { v -> v > 0 } }?.times(1000) ?: 0L

    private fun JSONObject.rating10(): Float =
        s("rating").replace(',', '.').toFloatOrNull()?.takeIf { it > 0 }
            ?: s("rating_5based").replace(',', '.').toFloatOrNull()?.times(2) ?: 0f

    suspend fun loadLibrary(): Library = coroutineScope {
        val empty = emptyList<Category>() to emptySet<String>()
        val liveCats = async { runCatching { categories("get_live_categories") }.getOrDefault(empty) }
        val vodCats = async { runCatching { categories("get_vod_categories") }.getOrDefault(empty) }
        val seriesCats = async { runCatching { categories("get_series_categories") }.getOrDefault(empty) }
        val ext = liveExt

        // Les trois grandes listes sont lues au fil de l'eau (JsonReader) : on ne garde en mémoire
        // que les champs utiles, jamais le texte complet. Sinon une ancienne Fire TV sature et bloque.
        val live = async {
            runCatching {
                streamEntries("get_live_streams") {
                    val id = it.v("stream_id")
                    Entry(
                        id, it.v("name"), it.v("stream_icon").ifBlank { null }, it.v("category_id"),
                        Kind.LIVE, "$base/live/${acc.user}/${acc.pass}/$id.$ext",
                        added = it.added("added"),
                        num = it.v("num").toDoubleOrNull()?.toInt() ?: 0,
                        archiveDays = if (it.v("tv_archive") == "1") (it.v("tv_archive_duration").toDoubleOrNull()?.toInt() ?: 1).coerceAtLeast(1) else 0,
                        adult = it.v("is_adult") == "1",
                        radio = it.v("stream_type").contains("radio", ignoreCase = true),
                    )
                }
            }.getOrDefault(emptyList())
        }
        val movies = async {
            runCatching {
                streamEntries("get_vod_streams") {
                    val id = it.v("stream_id")
                    val fileExt = it.v("container_extension").ifBlank { "mp4" }
                    Entry(
                        id, it.v("name"), it.v("stream_icon").ifBlank { null }, it.v("category_id"),
                        Kind.MOVIE, "$base/movie/${acc.user}/${acc.pass}/$id.$fileExt",
                        added = it.added("added"),
                        rating = it.rating10(),
                        adult = it.v("is_adult") == "1",
                    )
                }
            }.getOrDefault(emptyList())
        }
        val series = async {
            runCatching {
                streamEntries("get_series") {
                    Entry(
                        it.v("series_id"), it.v("name"), it.v("cover").ifBlank { null }, it.v("category_id"),
                        Kind.SERIES, null,
                        added = it.added("last_modified", "added"),
                        rating = it.rating10(),
                        adult = it.v("is_adult") == "1",
                    )
                }
            }.getOrDefault(emptyList())
        }

        val (lc, la) = liveCats.await()
        val (vc, va) = vodCats.await()
        val (sc, sa) = seriesCats.await()
        val allLive = live.await().distinctBy { it.key }.map { if (it.categoryId in la) it.copy(adult = true) else it }
        val lib = Library(
            live = allLive.filter { !it.radio },
            movies = movies.await().distinctBy { it.key }.map { if (it.categoryId in va) it.copy(adult = true) else it },
            series = series.await().distinctBy { it.key }.map { if (it.categoryId in sa) it.copy(adult = true) else it },
            liveCats = lc, movieCats = vc, seriesCats = sc,
            radios = allLive.filter { it.radio },
        )
        if (lib.live.isEmpty() && lib.movies.isEmpty() && lib.series.isEmpty() && lib.radios.isEmpty()) {
            throw IOException("Aucun contenu reçu du serveur")
        }
        lib
    }

    /** Programme complet (passé compris) d'une chaîne avec replay. */
    fun fullEpg(streamId: String): List<Program> =
        parseEpg(JSONObject(call("&action=get_simple_data_table&stream_id=$streamId")))

    /**
     * Adresse de replay d'une émission passée (format Xtream « timeshift »).
     * L'heure de début est exprimée dans le fuseau du serveur.
     */
    fun replayUrl(streamId: String, p: Program): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.US).apply { timeZone = serverZone }
        val minutes = ((p.end - p.start + 59_999) / 60_000).coerceAtLeast(1)
        return "$base/timeshift/${acc.user}/${acc.pass}/$minutes/${fmt.format(java.util.Date(p.start))}/$streamId.ts"
    }

    /** Programme TV d'une chaîne : émission en cours et suivantes. */
    fun shortEpg(streamId: String, limit: Int): List<Program> =
        parseEpg(JSONObject(call("&action=get_short_epg&stream_id=$streamId&limit=$limit")))

    private fun parseEpg(o: JSONObject): List<Program> {
        val arr = o.optJSONArray("epg_listings") ?: return emptyList()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply { timeZone = serverZone }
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

    /** Fiche + saisons + épisodes d'une série, en un seul appel. */
    fun seriesInfo(seriesId: String): SeriesInfo {
        val json = JSONObject(call("&action=get_series_info&series_id=$seriesId"))
        val details = (json.optJSONObject("info") ?: JSONObject()).toDetails()
        val out = mutableListOf<Episode>()

        fun add(seasonKey: String?, arr: JSONArray) {
            arr.objects().forEach { e ->
                val id = e.s("id")
                val ext = e.s("container_extension").ifBlank { "mp4" }
                val info = e.optJSONObject("info") ?: JSONObject()
                out += Episode(
                    id = id,
                    title = e.s("title").ifBlank { "Épisode" },
                    season = e.s("season").toIntOrNull() ?: seasonKey?.toIntOrNull() ?: 1,
                    number = e.s("episode_num").toIntOrNull() ?: 0,
                    url = "$base/series/${acc.user}/${acc.pass}/$id.$ext",
                    image = info.s("movie_image").ifBlank { null },
                    plot = info.s("plot").ifBlank { info.s("overview") }.ifBlank { null },
                    duration = info.s("duration").ifBlank { null },
                    rating = info.s("rating").takeIf { it.isNotBlank() && it != "0" },
                    airDate = info.s("releasedate").ifBlank { info.s("air_date") }.ifBlank { null },
                )
            }
        }

        when (val eps = json.opt("episodes")) {
            is JSONObject -> eps.keys().forEach { k -> eps.optJSONArray(k)?.let { add(k, it) } }
            is JSONArray -> for (i in 0 until eps.length()) eps.optJSONArray(i)?.let { add(null, it) }
        }
        val seasons = json.optJSONArray("seasons")?.objects().orEmpty().mapNotNull { o ->
            val n = o.s("season_number").toIntOrNull() ?: return@mapNotNull null
            SeasonInfo(
                n, o.s("name").ifBlank { null }, o.s("overview").ifBlank { null },
                o.s("cover_big").ifBlank { o.s("cover") }.ifBlank { null },
            )
        }
        return SeriesInfo(details, out.sortedWith(compareBy({ it.season }, { it.number })), seasons)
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
        tech = techBadges(),
        age = s("age").ifBlank { s("mpaa_rating") }.ifBlank { null },
        country = s("country").ifBlank { null },
    )
}

/** Badges techniques lus dans « video » / « audio » de la fiche (format ffprobe envoyé par beaucoup de serveurs). */
private fun JSONObject.techBadges(): List<String> {
    val out = mutableListOf<String>()
    val v = optJSONObject("video")
    val a = optJSONObject("audio")
    if (v != null) {
        val h = v.s("height").toIntOrNull() ?: 0
        val w = v.s("width").toIntOrNull() ?: 0
        when {
            h >= 2000 || w >= 3800 -> out += "4K"
            h >= 1000 || w >= 1900 -> out += "Full HD"
            h >= 700 || w >= 1270 -> out += "HD"
            h > 0 -> out += "SD"
        }
        val transfer = (v.s("color_transfer") + " " + v.s("color_primaries")).lowercase()
        if ("2084" in transfer || "hlg" in transfer || "arib" in transfer) out += "HDR"
        when (v.s("codec_name").lowercase()) {
            "hevc", "h265" -> out += "HEVC"
            "av1" -> out += "AV1"
        }
    }
    if (a != null) {
        when (a.s("channels").toIntOrNull() ?: 0) {
            in 8..32 -> out += "7.1"
            6, 7 -> out += "5.1"
        }
        when (a.s("codec_name").lowercase()) {
            "eac3", "ac3" -> out += "Dolby Digital"
            "truehd" -> out += "Dolby TrueHD"
            "dts" -> out += "DTS"
        }
    }
    return out.distinct()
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
