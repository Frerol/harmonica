package app.harmonica

import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.sonorahq.sonora.core.AccountChoice
import org.sonorahq.sonora.core.AccountKind
import org.sonorahq.sonora.core.WebSignIn
import kotlin.coroutines.resume

/** How often the cookies are looked at while a sign-in page is open, in milliseconds. */
private const val COOKIE_LOOK = 500L

/** How many looks the page gets to land once the listener is through, since cookies still come in until then. */
private const val LANDING_LOOKS = 10

/** What a sign-in under way waits for the listener to do. */
sealed interface Question {
    /** To sign in on a page of the service. */
    data class Web(val page: WebSignIn) : Question

    /** To pick one of several accounts, or of the profiles in one. */
    data class Pick(val kind: AccountKind, val choices: List<AccountChoice>) : Question
}

/** Whether pages can be shown inside the app, which takes a component some devices go without. */
fun showsPages() = WebView.getCurrentWebViewPackage() != null

/** Drops what sign-in pages left in the app, so that the next one starts without an account. */
suspend fun forgetPages() = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { done ->
        CookieManager.getInstance().removeAllCookies { if (done.isActive) done.resume(Unit) }
    }
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}

/** Shows what the sign-in under way asks for, over everything else. */
@Composable
fun SignInQuestion(core: Core) {
    val question by core.question.collectAsState()
    when (val asked = question) {
        is Question.Web -> SignInPage(asked.page, core::answerSignIn, core::cancelSignIn)
        is Question.Pick -> PickDialog(asked, core::answerSignIn, core::cancelSignIn)
        null -> Unit
    }
}

/** The cookies of the page, once they say that the listener is through. */
private fun proof(page: WebSignIn): String? {
    val cookies = CookieManager.getInstance().getCookie("https://${page.landing}") ?: return null
    val names = cookies.split(';')
        .filter { it.substringAfter('=', "").isNotBlank() }
        .map { it.substringBefore('=').trim() }
    return cookies.takeIf { page.proof.any(names::contains) }
}

@Composable
private fun SignInPage(page: WebSignIn, answer: (String) -> Unit, cancel: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var host by remember { mutableStateOf(page.url.toUri().host.orEmpty()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(page) {
        while (proof(page) == null) delay(COOKIE_LOOK)
        var looks = 0
        while ((host != page.landing || loading) && looks++ < LANDING_LOOKS) delay(COOKIE_LOOK)
        proof(page)?.let(answer)
    }
    BackHandler { web?.takeIf { it.canGoBack() }?.goBack() ?: cancel() }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(R.drawable.ic_close, "Cancelar o login", onClick = cancel)
                // Says whose page takes the password, since there is no address bar.
                Text(
                    host,
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        // The agent the core names is for the engine of the desktop. A service that
                        // compares it with the engine that asks is better served by Android's own.
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            /** Stays on the web, where links would open the service's own app. */
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                request.url.scheme != "https"

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                host = url.toUri().host.orEmpty()
                                loading = true
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                            }
                        }
                        loadUrl(page.url)
                        web = this
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                onRelease = {
                    web = null
                    it.destroy()
                },
            )
        }
    }
}

@Composable
private fun PickDialog(
    asked: Question.Pick,
    answer: (String) -> Unit,
    cancel: () -> Unit,
) = AlertDialog(
    onDismissRequest = cancel,
    confirmButton = { TextButton(cancel) { Text("Cancelar") } },
    title = { Text(if (asked.kind == AccountKind.PROFILE) "Qual perfil usar?" else "Qual conta usar?") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (choice in asked.choices) {
                SettingRow(
                    choice.name,
                    choice.detail.orEmpty(),
                    Modifier.clickable { answer(choice.id) },
                    inset = 0.dp,
                )
            }
        }
    },
)
