package cl.tiendavalo.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            CookieManager.getInstance().setAcceptCookie(true)
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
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
                        if (check(url)) view.stopLoading()
                    }
                }
                loadUrl(RiotClient.LOGIN_URL)
            }
        },
    )
}

/** Borra la sesión del WebView (al cerrar sesión). */
fun clearWebSession() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
}
