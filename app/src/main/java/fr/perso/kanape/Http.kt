package fr.perso.kanape

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

object Http {
    /** Beaucoup de serveurs IPTV acceptent l'agent de VLC. À changer si ton fournisseur en exige un autre. */
    const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()

    fun getText(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Erreur du serveur (HTTP ${r.code})")
            r.body?.string() ?: ""
        }

    fun <T> readLines(url: String, block: (Sequence<String>) -> T): T =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Erreur du serveur (HTTP ${r.code})")
            val body = r.body ?: throw IOException("Réponse vide")
            body.charStream().buffered().useLines(block)
        }
}
