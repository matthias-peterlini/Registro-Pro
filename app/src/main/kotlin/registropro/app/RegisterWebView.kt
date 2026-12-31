package registropro.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import registropro.scanner.Navigator

/** La pagina ufficiale del registro. Solo https, nessun accesso ai file del telefono. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class RegisterWebView(context: Context, private val scan: Scan) : WebView(context) {
    private var page = ""

    init {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) // alcuni login passano da un altro dominio
        webViewClient = Client()
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            // Il registro può usare domini che non conosciamo prima: si filtra per sito quando arriva il messaggio.
            WebViewCompat.addWebMessageListener(this, "registroProBridge", setOf("*")) { _, message, origin, _, _ ->
                val from = Navigator.siteOf(origin.toString())
                if (from != null && from == Navigator.siteOf(page)) message.data?.let { scan.onMessage(it, page) }
            }
            WebViewCompat.addDocumentStartJavaScript(this, context.assets.open("cattura.js").bufferedReader().readText(), setOf("*"))
        } else scan.onNotice("Aggiorna “Android System WebView” dal Play Store: questa versione è troppo vecchia.")
    }

    /** Comandi della guida: [command] è "pick('TEXT')", "send()" o "stop()". */
    fun guide(command: String) = evaluateJavascript("window.__registroProGuida && window.__registroProGuida.$command", null)

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            if (url.scheme == "https" || !request.isForMainFrame) return false
            if (url.scheme == "http") view.loadUrl(url.buildUpon().scheme("https").build().toString())
            else scan.onNotice("Questo link apre un'altra app, qui non si può.")
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { page = url; scan.onPage(url) }
        override fun onPageFinished(view: WebView, url: String) = scan.onPageDone()
        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { page = url }

        /** Senza questo, se Android chiude la pagina per liberare memoria si porta dietro tutta l'app. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            scan.onClosed()
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) scan.onNotice("La pagina non si apre: controlla il link e la connessione.")
        }
    }
}
