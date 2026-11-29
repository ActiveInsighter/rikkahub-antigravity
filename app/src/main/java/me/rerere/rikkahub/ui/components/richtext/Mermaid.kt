package me.rerere.rikkahub.ui.components.richtext

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.LruCache
import android.webkit.JavascriptInterface
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.utils.escapeHtml
import me.rerere.rikkahub.utils.exportImage
import me.rerere.rikkahub.utils.toCssHex
import me.rerere.ui.toast.ToastType
import me.rerere.ui.webview.WEB_VIEW_ASSET_URL
import me.rerere.ui.webview.WEB_VIEW_BASE_URL
import me.rerere.ui.webview.WebView
import me.rerere.ui.webview.WebViewContentCache
import me.rerere.ui.webview.rememberWebViewState

private data class CachedMermaid(
    val svgHtml: String,
    val heightDp: Float,
)

private object MermaidRenderCache {
    private val cache = LruCache<String, CachedMermaid>(64)

    fun key(code: String, colorScheme: ColorScheme): String =
        "$code|${colorScheme.primary.toCssHex()}|${colorScheme.surface.toCssHex()}"

    fun get(key: String): CachedMermaid? = cache.get(key)

    fun put(key: String, value: CachedMermaid) {
        cache.put(key, value)
    }
}

@Composable
fun Mermaid(
    code: String,
    modifier: Modifier = Modifier,
    showActions: Boolean = true,
    onExportReady: ((() -> Unit)?) -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val darkMode = LocalDarkMode.current
    val context = LocalContext.current
    val activity = LocalActivity.current
    val toaster = LocalToaster.current
    val navController = LocalNavController.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val cacheKey = remember(code, colorScheme) {
        MermaidRenderCache.key(code, colorScheme)
    }
    val initialCached = remember(cacheKey) { MermaidRenderCache.get(cacheKey) }

    var isRendered by remember(cacheKey) { mutableStateOf(initialCached != null) }
    var measuredHeightDp by remember(cacheKey) {
        mutableStateOf((initialCached?.heightDp ?: 96f).dp)
    }
    val animatedHeight by animateDpAsState(
        targetValue = measuredHeightDp,
        animationSpec = tween(durationMillis = 180),
        label = "MermaidHeight",
    )
    val webViewAlpha by animateFloatAsState(
        targetValue = if (isRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "MermaidAlpha",
    )

    val jsInterface = remember(cacheKey) {
        MermaidInterface(
            onExportImage = { base64Image ->
                runCatching {
                    activity?.let {
                        val imageBytes = Base64.decode(base64Image, Base64.DEFAULT)
                        val bitmap =
                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                        context.exportImage(
                            it,
                            bitmap,
                            "mermaid_${System.currentTimeMillis()}.png"
                        )
                    }
                    toaster.show(
                        context.getString(R.string.mermaid_export_success),
                        type = ToastType.Success
                    )
                }.onFailure {
                    it.printStackTrace()
                    toaster.show(
                        context.getString(R.string.mermaid_export_failed),
                        type = ToastType.Error
                    )
                }
            },
            onRendered = { svgHtml, heightCssPx ->
                if (heightCssPx > 0f) {
                    val targetDp = heightCssPx.coerceIn(64f, 440f)
                    if (svgHtml.isNotBlank()) {
                        MermaidRenderCache.put(cacheKey, CachedMermaid(svgHtml, targetDp))
                    }
                    mainHandler.post {
                        if (kotlin.math.abs(measuredHeightDp.value - targetDp) > 2f) {
                            measuredHeightDp = targetDp.dp
                        }
                        if (!isRendered) {
                            isRendered = true
                        }
                    }
                }
            },
        )
    }

    val html = remember(cacheKey, darkMode) {
        val cached = MermaidRenderCache.get(cacheKey)
        if (cached != null) {
            buildCachedMermaidHtml(
                svgHtml = cached.svgHtml,
                colorScheme = colorScheme,
                fullscreen = false,
            )
        } else {
            buildMermaidHtml(
                code = code,
                colorScheme = colorScheme,
                fullscreen = false,
            )
        }
    }

    val webViewState = rememberWebViewState(
        data = html,
        baseUrl = WEB_VIEW_BASE_URL,
        mimeType = "text/html",
        encoding = "UTF-8",
        interfaces = mapOf(
            "AndroidInterface" to jsInterface
        ),
        settings = {
            builtInZoomControls = false
            displayZoomControls = false
            useWideViewPort = false
            loadWithOverviewMode = false
        }
    )

    DisposableEffect(webViewState, cacheKey) {
        onExportReady {
            webViewState.webView?.evaluateJavascript("exportSvgToPng();", null)
        }
        onDispose {
            onExportReady(null)
        }
    }

    Column(
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .height(animatedHeight),
            contentAlignment = Alignment.Center,
        ) {
            WebView(
                state = webViewState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = webViewAlpha },
                showLoadingIndicator = false,
                onCreated = { webView ->
                    webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    webView.isVerticalScrollBarEnabled = false
                    webView.isHorizontalScrollBarEnabled = false
                },
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = !isRendered,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                )
            }
        }

        if (showActions && activity != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        val fullscreenHtml = buildMermaidFullscreenHtml(code, colorScheme)
                        val contentId = WebViewContentCache.store(context.cacheDir, fullscreenHtml)
                        navController.navigate(Screen.WebView(contentId = contentId))
                    },
                ) {
                    Icon(
                        HugeIcons.View,
                        contentDescription = "Preview"
                    )
                }
                IconButton(
                    onClick = {
                        webViewState.webView?.evaluateJavascript(
                            "exportSvgToPng();",
                            null
                        )
                    },
                ) {
                    Icon(
                        HugeIcons.Download01,
                        contentDescription = stringResource(R.string.mermaid_export)
                    )
                }
            }
        }
    }
}

private class MermaidInterface(
    private val onExportImage: (String) -> Unit,
    private val onRendered: (String, Float) -> Unit,
) {
    @JavascriptInterface
    fun exportImage(base64Image: String) {
        onExportImage(base64Image)
    }

    @JavascriptInterface
    fun onRendered(svgHtml: String, heightCssPx: Float) {
        onRendered.invoke(svgHtml, heightCssPx)
    }
}

internal fun buildMermaidFullscreenHtml(
    code: String,
    colorScheme: ColorScheme,
): String {
    val cached = MermaidRenderCache.get(MermaidRenderCache.key(code, colorScheme))
    return if (cached != null) {
        buildCachedMermaidHtml(
            svgHtml = cached.svgHtml,
            colorScheme = colorScheme,
            fullscreen = true,
        )
    } else {
        buildMermaidHtml(
            code = code,
            colorScheme = colorScheme,
            fullscreen = true,
        )
    }
}

private fun sharedMermaidCss(
    fullscreen: Boolean,
    surface: String,
): String {
    val bodyBgCss = if (fullscreen) surface else "transparent"
    val bodyLayoutCss = if (fullscreen) {
        """
        min-height: 100vh;
        display: flex;
        justify-content: center;
        align-items: center;
        overflow: auto;
        """.trimIndent()
    } else {
        """
        overflow: hidden;
        """.trimIndent()
    }
    val svgRules = if (fullscreen) {
        """
        width: auto !important;
        height: auto !important;
        max-width: none !important;
        """.trimIndent()
    } else {
        """
        display: block;
        margin: 0 auto;
        """.trimIndent()
    }
    return """
        html, body {
            margin: 0;
            padding: 0;
            width: 100%;
            background-color: ${bodyBgCss};
            ${bodyLayoutCss}
            font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
        }
        .mermaid-wrapper {
            width: 100%;
            display: flex;
            justify-content: center;
            align-items: center;
            padding: ${if (fullscreen) "16px" else "8px 4px"};
            box-sizing: border-box;
        }
        .mermaid {
            display: flex;
            justify-content: center;
            width: 100%;
            margin: 0;
        }
        .mermaid svg {
            ${svgRules}
            background: transparent !important;
            font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif !important;
        }
        .mermaid .node rect,
        .mermaid .node polygon {
            rx: 8px;
            ry: 8px;
        }
        .mermaid .cluster rect {
            rx: 10px;
            ry: 10px;
        }
        .mermaid .edgePath .path {
            stroke-width: 1.5px !important;
        }
    """.trimIndent()
}

private fun exportSvgJs(surface: String, onSurfaceVariant: String): String = """
    window.exportSvgToPng = function() {
      try {
          const svgElement = document.querySelector('.mermaid svg');
          if (!svgElement) {
              AndroidInterface.exportImage('');
              return;
          }
          const canvas = document.createElement('canvas');
          const ctx = canvas.getContext('2d');
          const svgRect = svgElement.getBoundingClientRect();
          const width = svgRect.width;
          const height = svgRect.height;
          const scaleFactor = (window.devicePixelRatio || 2) * 2;
          canvas.width = width * scaleFactor;
          canvas.height = height * scaleFactor;
          const svgXml = new XMLSerializer().serializeToString(svgElement);
          const svgBase64 = btoa(unescape(encodeURIComponent(svgXml)));
          const img = new Image();
          img.onload = function() {
              ctx.fillStyle = '${surface}';
              ctx.fillRect(0, 0, canvas.width, canvas.height);
              ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
              ctx.font = '14px sans-serif';
              ctx.fillStyle = '${onSurfaceVariant}';
              ctx.fillText('rikka-ai.com', 20, canvas.height - 10);
              const pngBase64 = canvas.toDataURL('image/png').split(',')[1];
              AndroidInterface.exportImage(pngBase64);
          };
          img.onerror = function() {
              AndroidInterface.exportImage('');
          };
          img.src = 'data:image/svg+xml;base64,' + svgBase64;
      } catch (e) {
          AndroidInterface.exportImage('');
      }
    };
""".trimIndent()

private fun buildCachedMermaidHtml(
    svgHtml: String,
    colorScheme: ColorScheme,
    fullscreen: Boolean,
): String {
    val surface = colorScheme.surface.toCssHex()
    val onSurfaceVariant = colorScheme.onSurfaceVariant.toCssHex()
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=4.0, user-scalable=yes">
            <style>
                ${sharedMermaidCss(fullscreen, surface)}
            </style>
        </head>
        <body>
            <div class="mermaid-wrapper">
                <div class="mermaid">${svgHtml}</div>
            </div>
            <script>
                ${exportSvgJs(surface, onSurfaceVariant)}
                (function() {
                    var svg = document.querySelector('.mermaid svg');
                    var wrapper = document.querySelector('.mermaid-wrapper');
                    if (svg && wrapper && window.AndroidInterface && AndroidInterface.onRendered) {
                        var h = Math.ceil(wrapper.getBoundingClientRect().height);
                        if (h > 0) {
                            AndroidInterface.onRendered('', h);
                        }
                    }
                })();
            </script>
        </body>
        </html>
    """.trimIndent()
}

private fun buildMermaidHtml(
    code: String,
    colorScheme: ColorScheme,
    fullscreen: Boolean = false,
): String {
    val primaryColor = colorScheme.primaryContainer.toCssHex()
    val primaryBorder = colorScheme.primary.copy(alpha = 0.45f).toCssHex()
    val secondaryColor = colorScheme.secondaryContainer.toCssHex()
    val secondaryBorder = colorScheme.secondary.copy(alpha = 0.4f).toCssHex()
    val tertiaryColor = colorScheme.tertiaryContainer.toCssHex()
    val tertiaryBorder = colorScheme.tertiary.copy(alpha = 0.4f).toCssHex()
    val background = colorScheme.background.toCssHex()
    val surface = colorScheme.surface.toCssHex()
    val surfaceContainerLow = colorScheme.surfaceContainerLow.toCssHex()
    val surfaceContainerHigh = colorScheme.surfaceContainerHigh.toCssHex()
    val outlineVariant = colorScheme.outlineVariant.toCssHex()
    val onPrimary = colorScheme.onPrimaryContainer.toCssHex()
    val onSecondary = colorScheme.onSecondaryContainer.toCssHex()
    val onTertiary = colorScheme.onTertiaryContainer.toCssHex()
    val onSurface = colorScheme.onSurface.toCssHex()
    val onSurfaceVariant = colorScheme.onSurfaceVariant.toCssHex()
    val errorColor = colorScheme.error.toCssHex()
    val onErrorColor = colorScheme.onError.toCssHex()

    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=4.0, user-scalable=yes">
            <script src="${WEB_VIEW_ASSET_URL}/html/mermaid.min.js"></script>
            <style>
                ${sharedMermaidCss(fullscreen, surface)}
            </style>
        </head>
        <body>
            <div class="mermaid-wrapper">
                <pre class="mermaid">
${code.escapeHtml()}
                </pre>
            </div>
            <script>
              mermaid.initialize({
                    startOnLoad: true,
                    theme: 'base',
                    flowchart: {
                        curve: 'basis',
                        padding: 10,
                        nodeSpacing: 28,
                        rankSpacing: 34,
                        htmlLabels: true,
                        useMaxWidth: false
                    },
                    sequence: {
                        useMaxWidth: false,
                        actorMargin: 32,
                        messageMargin: 28
                    },
                    themeVariables: {
                        fontFamily: 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
                        fontSize: '13px',

                        primaryColor: '${primaryColor}',
                        primaryTextColor: '${onPrimary}',
                        primaryBorderColor: '${primaryBorder}',

                        secondaryColor: '${secondaryColor}',
                        secondaryTextColor: '${onSecondary}',
                        secondaryBorderColor: '${secondaryBorder}',

                        tertiaryColor: '${tertiaryColor}',
                        tertiaryTextColor: '${onTertiary}',
                        tertiaryBorderColor: '${tertiaryBorder}',

                        background: '${background}',
                        mainBkg: '${primaryColor}',
                        secondBkg: '${secondaryColor}',

                        lineColor: '${onSurfaceVariant}',
                        textColor: '${onSurface}',
                        edgeLabelBackground: '${surfaceContainerHigh}',

                        nodeBkg: '${primaryColor}',
                        nodeBorder: '${primaryBorder}',
                        clusterBkg: '${surfaceContainerLow}',
                        clusterBorder: '${outlineVariant}',

                        actorBorder: '${primaryBorder}',
                        actorBkg: '${surfaceContainerLow}',
                        actorTextColor: '${onSurface}',
                        actorLineColor: '${outlineVariant}',
                        signalColor: '${onSurfaceVariant}',
                        signalTextColor: '${onSurface}',

                        taskBorderColor: '${primaryBorder}',
                        taskBkgColor: '${primaryColor}',
                        taskTextLightColor: '${onPrimary}',
                        taskTextDarkColor: '${onSurface}',

                        labelColor: '${onSurface}',
                        errorBkgColor: '${errorColor}',
                        errorTextColor: '${onErrorColor}'
                    }
              });

              (function observeMermaidRender() {
                  var wrapper = document.querySelector('.mermaid-wrapper');
                  if (!wrapper) return;
                  var reported = false;

                  function fitAndReport() {
                      var svg = document.querySelector('.mermaid svg');
                      if (!svg) return;
                      var vb = svg.viewBox && svg.viewBox.baseVal;
                      var natW = (vb && vb.width > 0) ? vb.width : svg.getBoundingClientRect().width;
                      var natH = (vb && vb.height > 0) ? vb.height : svg.getBoundingClientRect().height;
                      if (natW <= 0 || natH <= 0) return;

                      if (!${fullscreen}) {
                          var availW = Math.max(wrapper.clientWidth - 16, 160);
                          var scale = Math.min(1.0, availW / natW);
                          if (natH * scale > 380) {
                              scale = Math.max(Math.min(scale, 380 / natH), Math.min(scale, 0.68));
                          }
                          var targetW = Math.round(natW * scale);
                          var targetH = Math.round(natH * scale);
                          svg.removeAttribute('width');
                          svg.removeAttribute('height');
                          svg.style.width = targetW + 'px';
                          svg.style.height = targetH + 'px';
                          svg.style.maxWidth = '100%';
                          if (!reported && window.AndroidInterface && AndroidInterface.onRendered) {
                              reported = true;
                              AndroidInterface.onRendered(svg.outerHTML, Math.ceil(targetH + 16));
                          }
                      } else if (!reported && window.AndroidInterface && AndroidInterface.onRendered) {
                          reported = true;
                          AndroidInterface.onRendered('', Math.ceil(natH + 32));
                      }
                  }

                  if (typeof MutationObserver !== 'undefined') {
                      var mo = new MutationObserver(function() {
                          if (document.querySelector('.mermaid svg')) {
                              fitAndReport();
                          }
                      });
                      mo.observe(wrapper, { childList: true, subtree: true });
                  }
                  window.addEventListener('load', function() {
                      setTimeout(fitAndReport, 50);
                      setTimeout(fitAndReport, 200);
                  });
              })();

              ${exportSvgJs(surface, onSurfaceVariant)}
            </script>
        </body>
        </html>
    """.trimIndent()
}
