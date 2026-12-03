package com.anki.stepbystep.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileInputStream
import java.net.URLConnection

/**
 * Renders locally imported card HTML and serves deck media directly from app-private storage.
 * Direct interception avoids vendor WebView differences around file:// images while keeping
 * network navigation blocked.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CardWebView(
    html: String,
    modifier: Modifier = Modifier,
    onLinkTapped: (String) -> Unit = {}
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val allowedRoot = context.filesDir.canonicalFile
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = false
                overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = true
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = true
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    allowContentAccess = false
                    domStorageEnabled = true
                    loadsImagesAutomatically = true
                    blockNetworkImage = false
                    mediaPlaybackRequiresUserGesture = true
                    defaultTextEncodingName = "utf-8"
                    loadWithOverviewMode = false
                    useWideViewPort = false
                    textZoom = 100
                    builtInZoomControls = false
                    displayZoomControls = false
                    setSupportZoom(false)
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        if (uri.scheme != "file") return null
                        val requested = runCatching { File(Uri.decode(uri.path.orEmpty())).canonicalFile }.getOrNull()
                            ?: return null
                        // Only serve media from this app's private files tree.
                        if (!requested.path.startsWith(allowedRoot.path + File.separator) || !requested.isFile) {
                            return null
                        }
                        return runCatching {
                            val extension = requested.extension.lowercase()
                            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                                ?: URLConnection.guessContentTypeFromName(requested.name)
                                ?: "application/octet-stream"
                            WebResourceResponse(mime, null, FileInputStream(requested))
                        }.getOrNull()
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        request?.url?.toString()?.let(onLinkTapped)
                        return true
                    }
                }
            }
        },
        update = { view ->
            view.loadDataWithBaseURL("file:///", html, "text/html", "utf-8", null)
        },
        onRelease = { it.destroy() }
    )
}
