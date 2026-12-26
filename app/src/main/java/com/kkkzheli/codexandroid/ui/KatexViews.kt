// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

private const val KATEX_BASE_URL = "file:///android_asset/katex/"

// Renders KaTeX output from the bundled katex.min.js + fonts (same engine the desktop webview uses).
// The page reports its rendered height back through KatexBridge so the Compose row can size itself.
private val KATEX_HTML = """
<!doctype html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
<link rel="stylesheet" href="katex.min.css">
<style>
html,body{margin:0;padding:0;background:transparent;color:#ECECEC;font-family:sans-serif;font-size:17px;line-height:1.45;overflow-x:auto;overflow-y:hidden;}
#root{display:block;}
.katex{color:#ECECEC;}
.katex-display{margin:2px 0;}
</style>
<script src="katex.min.js"></script>
</head><body><div id="root"></div>
<script>
var reporting = false;
function report(){
  if (reporting) return;
  reporting = true;
  requestAnimationFrame(function(){
    var root = document.getElementById('root');
    var r = root.getBoundingClientRect();
    var h = Math.ceil(Math.max(r.height, document.body.scrollHeight));
    var w = Math.ceil(Math.max(r.width, document.body.scrollWidth));
    if (window.KatexBridge) window.KatexBridge.onRendered(h, w);
    reporting = false;
  });
}
function afterFonts(){ report(); if (document.fonts && document.fonts.ready) { document.fonts.ready.then(report); } setTimeout(report, 350); }
window.renderKatex = function(expr, display){
  var root = document.getElementById('root');
  root.innerHTML = '';
  try { katex.render(expr, root, {displayMode: !!display, throwOnError: false, strict: 'ignore'}); }
  catch (e) { root.textContent = expr; }
  afterFonts();
};
window.renderParagraph = function(segmentsJson){
  var segs = JSON.parse(segmentsJson);
  var root = document.getElementById('root');
  root.innerHTML = '';
  for (var i = 0; i < segs.length; i++) {
    var s = segs[i];
    if (s.t === 'm') {
      var span = document.createElement('span');
      root.appendChild(span);
      try { katex.render(s.v, span, {displayMode: false, throwOnError: false, strict: 'ignore'}); }
      catch (e) { span.textContent = s.v; }
    } else if (s.t === 'b') {
      var b = document.createElement('strong');
      b.textContent = s.v;
      root.appendChild(b);
    } else if (s.t === 'c') {
      var c = document.createElement('code');
      c.textContent = s.v;
      c.style.background = 'rgba(255,255,255,0.08)';
      c.style.padding = '1px 4px';
      c.style.borderRadius = '4px';
      c.style.fontFamily = 'monospace';
      c.style.fontSize = '0.88em';
      root.appendChild(c);
    } else {
      root.appendChild(document.createTextNode(s.v));
    }
  }
  afterFonts();
};
</script></body></html>
""".trimIndent()

private class KatexBridge(private val onHeight: (Int) -> Unit) {
    @JavascriptInterface
    fun onRendered(height: Float, width: Float) {
        onHeight(height.toInt())
    }
}

@SuppressLint("SetJavaScriptEnabled")
private class KatexWebView(context: Context, private val onHeight: (Int) -> Unit) : WebView(context) {
    private var ready = false
    private var renderedKey: String? = null
    private var latestMode: Int = 0
    private var latestPayload: String = ""

    init {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = true
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val handler = Handler(Looper.getMainLooper())
        addJavascriptInterface(KatexBridge { height -> handler.post { if (height > 0) onHeight(height) } }, "KatexBridge")
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                ready = true
                renderedKey = null
                flush()
            }
        }
        loadDataWithBaseURL(KATEX_BASE_URL, KATEX_HTML, "text/html", "utf-8", null)
    }

    fun submit(expr: String, displayMode: Boolean) {
        submitInternal("e|" + expr + "|" + displayMode, 0, expr, displayMode)
    }

    fun submitParagraph(segmentsJson: String) {
        submitInternal("p|" + segmentsJson, 1, segmentsJson, false)
    }

    private fun submitInternal(key: String, mode: Int, payload: String, displayMode: Boolean) {
        latestMode = mode
        latestPayload = payload
        latestDisplay = displayMode
        if (ready && renderedKey != key) flush()
    }

    private var latestDisplay: Boolean = false

    private fun flush() {
        val key = if (latestMode == 0) "e|" + latestPayload + "|" + latestDisplay else "p|" + latestPayload
        if (renderedKey == key) return
        renderedKey = key
        val js = if (latestMode == 0) {
            "window.renderKatex(${JSONObject.quote(latestPayload)}, $latestDisplay);"
        } else {
            "window.renderParagraph(${JSONObject.quote(latestPayload)});"
        }
        evaluateJavascript(js, null)
    }
}

/** Display-mode (or standalone inline) KaTeX formula. Falls back to plain text if KaTeX fails. */
@Composable
fun KatexBlock(expr: String, displayMode: Boolean, modifier: Modifier = Modifier, minHeightDp: Int? = null) {
    var heightPx by remember(expr) { mutableIntStateOf(minHeightDp ?: if (displayMode) 48 else 26) }
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height((heightPx + 2).coerceAtLeast(8).dp),
        factory = { ctx -> KatexWebView(ctx) { measured -> heightPx = measured } },
        update = { view -> (view as KatexWebView).submit(expr, displayMode) },
    )
}

/** Paragraph containing inline math: text + KaTeX snippets flow/wrap inside one WebView. */
@Composable
fun KatexParagraph(segmentsJson: String, modifier: Modifier = Modifier, minHeightDp: Int = 26) {
    var heightPx by remember(segmentsJson) { mutableIntStateOf(minHeightDp) }
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height((heightPx + 2).coerceAtLeast(8).dp),
        factory = { ctx -> KatexWebView(ctx) { measured -> heightPx = measured } },
        update = { view -> (view as KatexWebView).submitParagraph(segmentsJson) },
    )
}
