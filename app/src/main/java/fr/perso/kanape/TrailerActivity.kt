package fr.perso.kanape

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Bande-annonce lue directement dans Kanapé (lecteur YouTube intégré), car l'app YouTube de la Fire TV
 * ignore les liens vers une vidéo précise.
 * Télécommande : OK ou ⏯ = pause/lecture, ◀ ▶ = −10 s / +10 s, Retour = fermer.
 * Si la vidéo refuse d'être lue hors de YouTube, on ouvre l'app YouTube en secours.
 */
class TrailerActivity : ComponentActivity() {
    private var web: WebView? = null
    private var id: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getStringExtra(EXTRA_ID).orEmpty()
        if (id.isBlank()) { finish(); return }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).run {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val w = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(), "Kanape")
        }
        web = w
        setContentView(w)
        // Une adresse de base est nécessaire : YouTube refuse les lecteurs intégrés sans origine.
        w.loadDataWithBaseURL("https://kanape.app/", html(id), "text/html", "utf-8", null)
    }

    private inner class Bridge {
        @JavascriptInterface
        fun error(code: Int) {
            runOnUiThread { fallbackToYouTube() }
        }
    }

    private fun fallbackToYouTube() {
        Toast.makeText(this, "Lecture impossible ici, ouverture dans YouTube…", Toast.LENGTH_SHORT).show()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val w = web ?: return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> true
                else -> super.dispatchKeyEvent(event)
            }
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ->
                w.evaluateJavascript("toggle()", null)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> w.evaluateJavascript("seek(-10)", null)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> w.evaluateJavascript("seek(10)", null)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun onPause() {
        super.onPause()
        web?.evaluateJavascript("if(window.player&&player.pauseVideo)player.pauseVideo()", null)
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "id"

        fun start(context: Context, youtubeId: String) {
            context.startActivity(Intent(context, TrailerActivity::class.java).putExtra(EXTRA_ID, youtubeId))
        }

        private fun html(id: String) = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:fixed;inset:0;width:100%;height:100%}</style>
</head><body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
var player, done=false;
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
    playerVars:{autoplay:1,controls:1,rel:0,modestbranding:1,playsinline:1,hl:'fr',cc_lang_pref:'fr',iv_load_policy:3,origin:'https://kanape.app'},
    events:{onReady:function(e){e.target.playVideo();},
            onError:function(e){if(!done){done=true;Kanape.error(e.data);}}}});
}
setTimeout(function(){ if(!window.YT||!player){ if(!done){done=true;Kanape.error(-1);} } },12000);
function toggle(){ if(!player||!player.getPlayerState)return; if(player.getPlayerState()==1)player.pauseVideo(); else player.playVideo(); }
function seek(d){ if(!player||!player.getCurrentTime)return; player.seekTo(Math.max(0,player.getCurrentTime()+d),true); }
</script></body></html>
""".trimIndent()
    }
}
