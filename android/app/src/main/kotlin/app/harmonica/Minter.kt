package app.harmonica

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.sonorahq.sonora.core.MintAnswer
import org.sonorahq.sonora.core.MintAsk
import org.sonorahq.sonora.core.Sonora

private const val ORIGIN = "https://www.youtube.com"

/** How often the page is looked at for its answer, in milliseconds. */
private const val LOOK = 250L

// The same times the core gives the desktop, in milliseconds.
private const val PATIENCE = 45_000L
private const val ANSWER = 10_000L
private const val LINGER = 20_000L

/**
 * Mints the tokens YouTube asks for before it hands out some streams, which takes a real browser
 * engine. The core says when it needs one and what to run. The page is never on screen, and it closes
 * once no other token was asked for in a while.
 */
class Minter(private val context: Context, private val sonora: Sonora) {
    fun start(scope: CoroutineScope) = scope.launch(Dispatchers.Main) {
        while (true) {
            sonora.mintAsked()
            val ask = sonora.mintWanted() ?: continue
            if (showsPages()) serve(ask) else sonora.mintClosed(true, "the device has no web view")
        }
    }

    private suspend fun serve(first: MintAsk) {
        var web: WebView? = null
        var failure: String? = null
        try {
            val page = page().also { web = it }
            page.loadUrl(first.url)
            var ask: MintAsk? = first
            var patience = PATIENCE
            while (ask != null) {
                failure = answer(page, ask, patience)
                if (failure != null) return
                ask = next() ?: return
                page.evaluateJavascript(ask.call, null)
                patience = ANSWER
            }
        } catch (error: RuntimeException) {
            // The web view is a component of its own, which may be missing or in an update.
            Log.w("Harmonica", "the token page failed", error)
            failure = error.javaClass.simpleName
        } finally {
            web?.destroy()
            sonora.mintClosed(failure != null, failure)
        }
    }

    /** Waits for the page to answer `ask`. Answers why it did not, or null when it did. */
    private suspend fun answer(page: WebView, ask: MintAsk, patience: Long): String? =
        withTimeoutOrNull(patience) {
            while (true) {
                delay(LOOK)
                val cookies = CookieManager.getInstance().getCookie(ORIGIN).orEmpty()
                when (sonora.mintAnswer(ask.binding, cookies)) {
                    MintAnswer.WAITING -> Unit
                    MintAnswer.MINTED -> return@withTimeoutOrNull ""
                    MintAnswer.NOT_READY -> page.evaluateJavascript(ask.again, null)
                    MintAnswer.FAILED -> return@withTimeoutOrNull "the page could not mint"
                }
            }
            @Suppress("UNREACHABLE_CODE") ""
        }.let { if (it == null) "the page did not answer" else it.ifEmpty { null } }

    /** The next token that is wanted while the page is still open. */
    private suspend fun next(): MintAsk? = withTimeoutOrNull(LINGER) {
        var ask: MintAsk? = null
        while (ask == null) {
            sonora.mintAsked()
            ask = sonora.mintWanted()
        }
        ask
    }

    private fun page() = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        val script = sonora.mintScript()
        val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (early) WebViewCompat.addDocumentStartJavaScript(this, script, setOf(ORIGIN))
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.scheme != "https"

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (!early && url.startsWith("$ORIGIN/")) view.evaluateJavascript(script, null)
            }
        }
    }
}
