package `in`.algofunds.colorrush

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.util.Log
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

// Same bridges as the iOS wrapper (rush-ios/App/main.swift): webkit.messageHandlers.haptic,
// navigator.vibrate, a tick on every touch, plus suspendable WebAudio for backgrounding.
private const val BRIDGE = """
window.webkit={messageHandlers:{haptic:{postMessage:function(m){RushNative.haptic(String(m))}}}};
navigator.vibrate=function(){RushNative.haptic('hit');return true};
document.addEventListener('touchstart',function(){if(localStorage.getItem('colorRush.vib')!=='0')RushNative.haptic('tap')},{passive:true});
(function(){var A=window.AudioContext||window.webkitAudioContext;if(!A)return;var all=[];
function W(o){var c=new A(o);all.push(c);return c}W.prototype=A.prototype;window.AudioContext=window.webkitAudioContext=W;
window.__rushAudio=function(on){all.forEach(function(c){try{on?c.resume():c.suspend()}catch(e){}})}})();
"""

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var vib: Vibrator

    inner class Native {
        @JavascriptInterface
        fun haptic(kind: String) {
            if (!vib.hasVibrator()) return
            val fx = when {
                Build.VERSION.SDK_INT >= 29 && kind == "tap" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                Build.VERSION.SDK_INT >= 29 && kind == "ach" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                Build.VERSION.SDK_INT >= 26 -> VibrationEffect.createOneShot(if (kind == "tap") 8 else 40, VibrationEffect.DEFAULT_AMPLITUDE)
                else -> null
            }
            @Suppress("DEPRECATION")
            if (fx != null) vib.vibrate(fx) else vib.vibrate(if (kind == "tap") 8L else 40L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        vib = if (Build.VERSION.SDK_INT >= 31)
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        immersive()

        // Lets CI inspect the page over adb (game only, no secrets in it).
        WebView.setWebContentsDebuggingEnabled(true)
        // https origin so fetch/WebSocket to rush-api work and localStorage persists.
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web = WebView(this)
        web.setBackgroundColor(Color.rgb(7, 7, 15))
        web.overScrollMode = WebView.OVER_SCROLL_NEVER
        web.isVerticalScrollBarEnabled = false
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            textZoom = 100
            setSupportZoom(false)
        }
        web.addJavascriptInterface(Native(), "RushNative")
        val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (early) WebViewCompat.addDocumentStartJavaScript(web, BRIDGE, setOf("*"))
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(r.url)
            override fun onPageStarted(v: WebView, url: String?, f: android.graphics.Bitmap?) {
                if (!early) v.evaluateJavascript(BRIDGE, null)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                Log.i("ColorRush", "${m.messageLevel()} ${m.message()} @${m.lineNumber()}")
                return true
            }
        }
        setContentView(web)
        if (state == null || web.restoreState(state) == null)
            web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    private fun immersive() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    override fun onPause() {
        // pause the run when the app leaves the foreground (calls, home, recents)
        web.evaluateJavascript("window.rushPause&&window.rushPause();window.__rushAudio&&window.__rushAudio(false)", null)
        web.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        web.evaluateJavascript("window.__rushAudio&&window.__rushAudio(true)", null)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        web.saveState(out)
    }

    @Deprecated("Activity back handling")
    override fun onBackPressed() {
        // keep the game alive (paused) instead of destroying it
        moveTaskToBack(true)
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
