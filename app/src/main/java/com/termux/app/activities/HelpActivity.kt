package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.app.ui.TermuxTheme
import com.termux.shared.termux.TermuxConstants

/** Basic embedded browser for viewing help pages. */
class HelpActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private var loading by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            TermuxTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                clearCache(true)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        val url = request.url.toString()
                                        if (url == TermuxConstants.TERMUX_WIKI_URL ||
                                            url.startsWith(TermuxConstants.TERMUX_WIKI_URL + "/")
                                        ) {
                                            return false
                                        }

                                        return try {
                                            this@HelpActivity.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                            true
                                        } catch (e: ActivityNotFoundException) {
                                            false
                                        }
                                    }

                                    override fun onPageFinished(view: WebView, url: String) {
                                        loading = false
                                    }
                                }
                                loadUrl(TermuxConstants.TERMUX_WIKI_URL)
                                webView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                }

                BackHandler {
                    val current = webView
                    if (current != null && current.canGoBack()) {
                        current.goBack()
                    } else {
                        finish()
                    }
                }
            }
        }
    }
}
