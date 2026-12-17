package fr.perso.kanape

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Erreur HTTP avec son code, pour pouvoir réessayer autrement et l'expliquer clairement. */
class HttpError(val code: Int) : IOException("Erreur du serveur (HTTP $code)")

/** Le serveur a répondu mais refuse l'identifiant ou le mot de passe : inutile d'essayer autre chose. */
class AuthRefused(msg: String) : IOException(msg)

object Http {
    /**
     * Façons de se présenter au serveur. Certains fournisseurs n'acceptent que les applications connues
     * (ils répondent alors 403, 513, 884…) : on les essaie dans l'ordre et on garde celle qui marche.
     */
    val USER_AGENTS = listOf(
        "VLC/3.0.20 LibVLC/3.0.20",   // celui de la première version, qui fonctionnait
        "IPTVSmartersPro",
        "TiviMate/5.1.6 (Android 11)",
        "Mozilla/5.0 (Linux; Android 11; AFTKA) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
        "okhttp/4.12.0",
    )

    /** Agent retenu après la connexion ; utilisé aussi par le lecteur vidéo. */
    @Volatile
    var userAgent: String = USER_AGENTS[0]

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val ua = when {
                req.header("User-Agent") != null -> null
                host.endsWith("wikipedia.org") || host.endsWith("wikimedia.org") -> ActorPhotos.AGENT
                else -> userAgent
            }
            if (ua == null) chain.proceed(req) else chain.proceed(req.newBuilder().header("User-Agent", ua).build())
        }
        .build()

    /** Client rapide pour les essais de connexion. */
    private val probe: OkHttpClient = client.newBuilder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun getText(url: String, ua: String? = null, quick: Boolean = false): String {
        val req = Request.Builder().url(url).apply { if (ua != null) header("User-Agent", ua) }.build()
        return (if (quick) probe else client).newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            r.body?.string() ?: ""
        }
    }

    /**
     * Lit une réponse au fil de l'eau, sans la charger entière en mémoire.
     * Indispensable pour les gros catalogues (dizaines de milliers de films) sur les anciennes Fire TV.
     */
    fun <T> readStream(url: String, block: (java.io.Reader) -> T): T {
        val req = Request.Builder().url(url).build()
        return client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            val body = r.body ?: throw IOException("Réponse vide")
            block(body.charStream())
        }
    }

    /** Lit une playlist ligne par ligne ; essaie plusieurs agents si le serveur refuse. */
    fun <T> readLines(url: String, block: (Sequence<String>) -> T): T {
        var last: Exception? = null
        for (ua in USER_AGENTS) {
            try {
                val req = Request.Builder().url(url).header("User-Agent", ua).build()
                return client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw HttpError(r.code)
                    val body = r.body ?: throw IOException("Réponse vide")
                    userAgent = ua
                    body.charStream().buffered().useLines(block)
                }
            } catch (e: HttpError) {
                last = e
            }
        }
        throw last ?: IOException("Connexion impossible")
    }

    /** Message clair en français, avec quoi faire. */
    fun explain(e: Throwable): String = when (e) {
        is AuthRefused -> e.message ?: "Identifiant ou mot de passe refusé."
        is HttpError -> when (e.code) {
            401, 403 -> "Le serveur refuse l'accès (code ${e.code}). Vérifie l'identifiant et le mot de passe, ou que ton abonnement est actif."
            404 -> "Adresse introuvable (code 404). Vérifie l'adresse du serveur et son port, par exemple http://serveur.com:8080."
            in 500..599 -> "Le serveur de ton fournisseur ne répond pas correctement en ce moment (code ${e.code}). " +
                "Ce n'est pas un problème d'identifiants : réessaie dans quelques minutes. Si une autre application IPTV n'y arrive pas non plus, le souci vient du fournisseur."
            else -> "Le serveur refuse la connexion (code ${e.code}). Vérifie l'adresse exacte donnée par ton fournisseur, " +
                "avec son port (par exemple :8080), ou si ton abonnement est actif."
        }
        is UnknownHostException -> "Serveur introuvable. Vérifie l'adresse et ta connexion internet."
        is SocketTimeoutException -> "Le serveur ne répond pas. Réessaie dans un instant ou vérifie le port de l'adresse."
        is ConnectException -> "Connexion refusée par le serveur. Vérifie l'adresse et le port."
        is IllegalArgumentException -> "Adresse invalide. Exemple : http://serveur.com:8080"
        else -> e.message ?: "Erreur inconnue. Réessaie."
    }
}
