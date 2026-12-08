package cl.tiendavalo.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cl.tiendavalo.riot.RiotClient
import cl.tiendavalo.ui.theme.Gris

private const val REDIRECT_PREFIX = "https://playvalorant.com/opt_in"

@Composable
fun LoginScreen(onLoggedIn: (cookies: String) -> Unit) {
    var showWeb by rememberSaveable { mutableStateOf(false) }
    if (!showWeb) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Tienda Valo", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            Text(
                "Inicia sesión en la página oficial de Riot. La app no ve ni guarda tu contraseña, " +
                    "solo la sesión, cifrada en este teléfono.",
                textAlign = TextAlign.Center,
                color = Gris,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { showWeb = true }) { Text("Iniciar sesión con Riot") }
            Spacer(Modifier.height(24.dp))
            Text(
                "App no oficial. Riot Games no la respalda ni patrocina.",
                style = MaterialTheme.typography.bodySmall,
                color = Gris,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        RiotWebLogin(onLoggedIn)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RiotWebLogin(onLoggedIn: (String) -> Unit) {
    var done by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var lastError by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (loading) "Cargando login de Riot…" else "Login de Riot",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                lastError = null
                webView?.loadUrl(RiotClient.LOGIN_URL)
            }) { Text("Recargar") }
        }
        lastError?.let {
            Text(
                it,
                color = Gris,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView.setWebContentsDebuggingEnabled(true)
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    webView = this
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    // La página de Riot (y su captcha) no muestra el formulario si detecta un WebView
                    // por la marca "; wv" del user agent: nos presentamos como Chrome normal.
                    settings.userAgentString = settings.userAgentString
                        .replace("; wv", "")
                        .replace(Regex("Version/\\d+\\.\\d+ "), "")
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                            Log.d("TiendaValoLogin", "${message.messageLevel()}: ${message.message()}")
                            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                lastError = "Error en la página: " + message.message().take(160)
                            }
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        fun check(url: String?): Boolean {
                            if (done || url == null || !url.startsWith(REDIRECT_PREFIX)) return false
                            val cookies = CookieManager.getInstance().getCookie("https://auth.riotgames.com")
                            if (cookies.isNullOrBlank()) return false
                            CookieManager.getInstance().flush()
                            done = true
                            onLoggedIn(cookies)
                            return true
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            check(request.url.toString())

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loading = true
                            if (check(url)) view.stopLoading()
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) lastError = "No se pudo cargar: ${error.description}"
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            errorResponse: WebResourceResponse,
                        ) {
                            if (request.isForMainFrame) lastError = "Riot respondió HTTP ${errorResponse.statusCode}"
                        }
                    }
                    loadUrl(RiotClient.LOGIN_URL)
                }
            },
        )
    }
}

/** Borra la sesión del WebView (al cerrar sesión). */
fun clearWebSession() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
}
