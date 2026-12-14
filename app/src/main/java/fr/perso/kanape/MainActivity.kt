package fr.perso.kanape

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val tv = isTvDevice(this)
        setContent {
            KanapeTheme {
                CompositionLocalProvider(LocalIsTv provides tv) { App() }
            }
        }
    }
}

fun Context.play(items: List<Playable>, index: Int) {
    if (items.isEmpty()) return
    PlayQueue.items = items
    PlayQueue.index = index.coerceIn(0, items.lastIndex)
    startActivity(Intent(this, PlayerActivity::class.java))
}
