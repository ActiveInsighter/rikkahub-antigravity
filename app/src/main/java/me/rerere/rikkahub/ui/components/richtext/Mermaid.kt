package me.rerere.rikkahub.ui.components.richtext

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.JavascriptInterface
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
    var measuredHeightDp by remember(code) { mutableStateOf(120.dp) }
    val animatedHeight by animateDpAsState(
        targetValue = measuredHeightDp,
        animationSpec = tween(durationMillis = 150),
        label = "MermaidHeight",
    )

    val jsInterface = remember(code) {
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
            onContentHeight = { heightCssPx ->
                if (heightCssPx > 0f) {
                    val target = heightCssPx.dp.coerceIn(72.dp, 560.dp)
                    mainHandler.post {
                        if (kotlin.math.abs(measuredHeightDp.value - target.value) > 2f) {
                            measuredHeightDp = target
                        }
                    }
                }
            },
        )
    }

    val html = remember(code, colorScheme, darkMode) {
        buildMermaidHtml(
            code = code,
            colorScheme = colorScheme,
            fullscreen = false,
        )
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

    DisposableEffect(webViewState, code) {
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
        WebView(
            state = webViewState,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .height(animatedHeight),
            onCreated = { webView ->
                webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webView.isVerticalScrollBarEnabled = false
                webView.isHorizontalScrollBarEnabled = false
            },
        )

        if (showActions && activity != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        val fullscreenHtml = buildMermaidHtml(
                            code = code,
                            colorScheme = colorScheme,
                            fullscreen = true,
                        )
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
    private val onContentHeight: (Float) -> Unit,
) {
    @JavascriptInterface
    fun exportImage(base64Image: String) {
        onExportImage(base64Image)
    }

    @JavascriptInterface
    fun onContentHeight(heightCssPx: Float) {
        onContentHeight.invoke(heightCssPx)
    }
}

internal fun buildMermaidHtml(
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
    val svgMaxWidthCss = if (fullscreen) "none" else "100%"

    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=4.0, user-scalable=yes">
            <script src="${WEB_VIEW_ASSET_URL}/html/mermaid.min.js"></script>
            <style>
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
                    padding: ${if (fullscreen) "16px" else "6px 2px"};
                    box-sizing: border-box;
                }
                .mermaid {
                    display: flex;
                    justify-content: center;
                    width: 100%;
                    margin: 0;
                }
                .mermaid svg {
                    max-width: ${svgMaxWidthCss} !important;
                    height: auto !important;
                    display: block;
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
                        padding: 12,
                        nodeSpacing: 32,
                        rankSpacing: 40,
                        htmlLabels: true,
                        useMaxWidth: ${!fullscreen}
                    },
                    sequence: {
                        useMaxWidth: ${!fullscreen},
                        actorMargin: 36,
                        messageMargin: 30
                    },
                    themeVariables: {
                        fontFamily: 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
                        fontSize: '14px',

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

              (function observeMermaidSize() {
                  var wrapper = document.querySelector('.mermaid-wrapper');
                  if (!wrapper) return;
                  function reportHeight() {
                      var svg = document.querySelector('.mermaid svg');
                      if (svg && window.AndroidInterface && AndroidInterface.onContentHeight) {
                          var h = Math.ceil(wrapper.getBoundingClientRect().height);
                          if (h > 0) {
                              AndroidInterface.onContentHeight(h);
                          }
                      }
                  }
                  if (typeof ResizeObserver !== 'undefined') {
                      var ro = new ResizeObserver(function() { reportHeight(); });
                      ro.observe(wrapper);
                  }
                  if (typeof MutationObserver !== 'undefined') {
                      var mo = new MutationObserver(function() { reportHeight(); });
                      mo.observe(wrapper, { childList: true, subtree: true });
                  }
                  window.addEventListener('load', function() {
                      setTimeout(reportHeight, 50);
                      setTimeout(reportHeight, 250);
                  });
              })();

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
                    img.onerror = function(e) {
                        AndroidInterface.exportImage('');
                    }
                    img.src = 'data:image/svg+xml;base64,' + svgBase64;
                } catch (e) {
                    AndroidInterface.exportImage('');
                }
              };
            </script>
        </body>
        </html>
    """.trimIndent()
}
