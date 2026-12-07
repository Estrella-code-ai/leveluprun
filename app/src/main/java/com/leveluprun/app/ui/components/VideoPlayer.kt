package com.leveluprun.app.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel

/** Extrae el id de un enlace de YouTube (watch, youtu.be, shorts, embed). */
fun youtubeId(url: String): String? {
    val u = try { Uri.parse(url) } catch (e: Exception) { return null }
    val host = u.host ?: return null
    if (!host.contains("youtu")) return null
    u.getQueryParameter("v")?.let { return it }
    val segs = u.pathSegments
    return when {
        host.contains("youtu.be") -> segs.firstOrNull()
        segs.size >= 2 && (segs[0] == "shorts" || segs[0] == "embed" || segs[0] == "live") -> segs[1]
        else -> null
    }
}

/**
 * Reproductor de vídeo dentro de la app (WebView a pantalla completa).
 * - Enlace de YouTube concreto: se reproduce con el reproductor integrado.
 * - Sin enlace: muestra los resultados de búsqueda de YouTube dentro de la app;
 *   al tocar un vídeo se reproduce aquí mismo, sin abrir otra aplicación.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoPlayerDialog(title: String, url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val holder = remember {
        val root = FrameLayout(context).apply { setBackgroundColor(AColor.BLACK) }
        val web = WebView(context)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root to web
    }
    val (root, web) = holder

    DisposableEffect(url) {
        var fullscreenView: View? = null
        var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        web.setBackgroundColor(AColor.BLACK)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme ?: return true
                // Todo lo que sea web se queda dentro de la app; los enlaces "abrir en la app" se ignoran
                return !(scheme == "http" || scheme == "https")
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                fullscreenView = view
                fullscreenCallback = callback
                root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }

            override fun onHideCustomView() {
                fullscreenView?.let { root.removeView(it) }
                fullscreenView = null
                fullscreenCallback?.onCustomViewHidden()
            }
        }

        val id = youtubeId(url)
        if (id != null) {
            val html = """
                <!DOCTYPE html><html><head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>html,body{margin:0;padding:0;background:#000;height:100%}
                .w{position:relative;width:100%;padding-top:56.25%;top:50%;transform:translateY(-50%)}
                iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style>
                </head><body><div class="w">
                <iframe src="https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&rel=0&modestbranding=1"
                 allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen></iframe>
                </div></body></html>
            """.trimIndent()
            // La URL base da un "origen" válido que exige el reproductor de YouTube
            web.loadDataWithBaseURL("https://www.leveluprun.app/", html, "text/html", "utf-8", null)
        } else {
            // Versión móvil de YouTube para que los resultados y el vídeo se vean dentro
            web.loadUrl(url.replace("https://www.youtube.com", "https://m.youtube.com"))
        }
        onDispose {
            web.stopLoading()
            web.loadUrl("about:blank")
            web.destroy()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler {
            if (web.canGoBack()) web.goBack() else onDismiss()
        }
        Column(
            Modifier
                .fillMaxSize()
                .background(Sys.Bg)
                .statusBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Sys.Panel)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("▶ ${title.uppercase()}", style = SysLabel, color = Sys.Glow, modifier = Modifier.weight(1f), maxLines = 1)
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cerrar", tint = Sys.Text) }
            }
            Box(Modifier.fillMaxSize()) {
                AndroidView(factory = { root }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
