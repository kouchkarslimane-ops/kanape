package fr.perso.kanape

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory

/** Les images (affiches, logos, photos d'acteurs) passent par le même client réseau que le reste de l'app. */
class KanapeApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Http.client)
            .crossfade(true)
            .build()
}
