package me.rerere.rikkahub.ui.components.richtext

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.imageLoader
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.exportImage
import me.rerere.rikkahub.utils.toCssHex
import me.rerere.ui.toast.ToastType
import me.rerere.ui.webview.WEB_VIEW_ASSET_URL
import me.rerere.ui.webview.WEB_VIEW_BASE_URL
import me.rerere.ui.webview.WebContent
import me.rerere.ui.webview.WebViewState
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import me.rerere.ui.webview.WebView as ComposeWebView

private const val INLINE_MAX_HEIGHT = 680
private const val RENDER_TIMEOUT_MS = 12_000L

private val mermaidRenderCache = object : android.util.LruCache<Pair<String, String>, MermaidDiagram>(4 * 1024 * 1024) {
    override fun sizeOf(key: Pair<String, String>, value: MermaidDiagram): Int =
        2 * (key.first.length + key.second.length + value.svg.length) + value.svgBytes.size
}

internal data class MermaidDiagram(
    val svg: String,
    val svgBytes: ByteArray,
    val width: Float,
    val height: Float,
)

internal class MermaidPreviewState(val code: String, val config: String) {
    private val key = code to config
    val initialDiagram: MermaidDiagram? = mermaidRenderCache.get(key)
    var diagram by mutableStateOf(initialDiagram)
        private set
    var failed by mutableStateOf(false)
        private set

    fun complete(svg: String, width: Float, height: Float) {
        if (svg.isNotEmpty() && width.isFinite() && width > 0f && height.isFinite() && height > 0f) {
            val result = MermaidDiagram(
                svg = svg,
                svgBytes = svg.toByteArray(Charsets.UTF_8),
                width = width,
                height = height,
            )
            mermaidRenderCache.put(key, result)
            diagram = result
            failed = false
        } else {
            fail()
        }
    }

    fun fail() {
        failed = diagram == null
    }
}

@Composable
internal fun rememberMermaidPreviewState(code: String): MermaidPreviewState {
    val colors = MaterialTheme.colorScheme
    val config = remember(colors) { mermaidConfig(colors) }
    return remember(code, config) { MermaidPreviewState(code, config) }
}

@Composable
fun Mermaid(code: String, modifier: Modifier = Modifier) {
    val state = rememberMermaidPreviewState(code)
    var showFullscreen by remember(state) { mutableStateOf(false) }
    var exportPng by remember(state) { mutableStateOf<(() -> Unit)?>(null) }

    Column(modifier) {
        MermaidPreview(state, onExportReady = { exportPng = it })
        Row(
            modifier = Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = { showFullscreen = true }, enabled = state.diagram != null) {
                Icon(HugeIcons.View, contentDescription = stringResource(R.string.code_block_preview))
            }
            IconButton(onClick = { exportPng?.invoke() }, enabled = exportPng != null) {
                Icon(HugeIcons.Download01, contentDescription = stringResource(R.string.mermaid_export))
            }
        }
    }
    if (showFullscreen) {
        MermaidPreviewDialog(state, onDismiss = { showFullscreen = false })
    }
}

@Composable
internal fun MermaidPreview(
    state: MermaidPreviewState,
    visible: Boolean = true,
    onExportReady: ((() -> Unit)?) -> Unit,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val toaster = LocalToaster.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val latestOnExportReady by rememberUpdatedState(onExportReady)

    LaunchedEffect(state, visible) {
        if (visible && state.diagram == null && !state.failed) {
            val result = MermaidSvgCompiler.render(context, state.code, state.config)
            if (result != null) {
                state.complete(result.svg, result.width, result.height)
            } else {
                state.fail()
            }
        }
    }

    var showLoader by remember { mutableStateOf(false) }
    LaunchedEffect(state.diagram, state.failed, visible) {
        showLoader = false
        if (visible && state.diagram == null && !state.failed) {
            delay(180)
            showLoader = true
        }
    }

    val diagram = state.diagram
    DisposableEffect(diagram, activity, colors) {
        if (diagram != null && activity != null) {
            val surfaceColor = colors.surface.toArgb()
            val watermarkColor = colors.onSurfaceVariant.toArgb()
            latestOnExportReady {
                scope.launch {
                    val exported = exportMermaidDiagramToPng(
                        context = context,
                        activity = activity,
                        diagram = diagram,
                        surfaceColor = surfaceColor,
                        watermarkColor = watermarkColor,
                    )
                    toaster.show(
                        context.getString(
                            if (exported) R.string.mermaid_export_success else R.string.mermaid_export_failed
                        ),
                        type = if (exported) ToastType.Success else ToastType.Error,
                    )
                }
            }
        } else {
            latestOnExportReady(null)
        }
        onDispose { latestOnExportReady(null) }
    }

    if (!visible) return

    var showFullscreen by remember(state) { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val targetHeight = if (diagram == null) {
            88.dp
        } else {
            val unclampedHeight = minOf(diagram.height, maxWidth.value / diagram.width * diagram.height)
            val needsVerticalCap = unclampedHeight > INLINE_MAX_HEIGHT
            minOf(unclampedHeight, INLINE_MAX_HEIGHT.toFloat())
                .coerceAtLeast(1f)
                .let { if (!needsVerticalCap) ceil(it.toDouble()).toFloat() + 1f else it }
                .dp
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(targetHeight)
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            if (diagram != null) {
                SvgArtwork(
                    model = diagram.svgBytes,
                    description = null,
                    renderToBitmap = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onClick?.invoke() ?: run { showFullscreen = true } },
                )
            }
            AnimatedVisibility(
                visible = showLoader && diagram == null && !state.failed,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120)),
            ) {
                LoadingIndicator()
            }
            if (state.failed) {
                Text(
                    text = stringResource(R.string.mermaid_preview_error),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showFullscreen && diagram != null) {
        MermaidPreviewDialog(state, onDismiss = { showFullscreen = false })
    }
}

@Composable
internal fun MermaidPreviewDialog(state: MermaidPreviewState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(state) {
        if (state.diagram == null && !state.failed) {
            val result = MermaidSvgCompiler.render(context, state.code, state.config)
            if (result != null) {
                state.complete(result.svg, result.width, result.height)
            } else {
                state.fail()
            }
        }
    }

    val diagram = state.diagram
    if (diagram != null) {
        Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Box(Modifier.fillMaxSize()) {
                    ZoomableMermaidSvg(diagram, Modifier.fillMaxSize())
                    IconButton(
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                        onClick = onDismiss,
                    ) {
                        Icon(HugeIcons.Cancel01, contentDescription = stringResource(R.string.update_card_close))
                    }
                }
            }
        }
    } else {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.failed) {
                    Text(
                        text = stringResource(R.string.mermaid_preview_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LoadingIndicator()
                }
            }
        }
    }
}

@Composable
internal fun ZoomableMermaidSvg(diagram: MermaidDiagram, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.surface
    val state = remember(diagram, background) {
        // Display the cached SVG directly so pinch zoom can redraw it at any scale.
        val html = """
            <!doctype html>
            <html>
            <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:">
                <style>
                    html, body { height: 100%; margin: 0; }
                    body { display: grid; place-items: center; background: ${background.toCssHex()}; }
                    svg { max-width: 100%; max-height: 100%; width: auto; height: auto; pointer-events: none; }
                </style>
            </head>
            <body>${diagram.svg}</body>
            </html>
        """.trimIndent()
        WebViewState(initialContent = WebContent.Data(data = html, mimeType = "text/html")) {
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
        }.apply {
            javaScriptEnabled = false
        }
    }
    ComposeWebView(
        state = state,
        modifier = modifier,
        onCreated = { it.setBackgroundColor(background.toArgb()) },
        showLoadingIndicator = false,
        reuseView = false,
    )
}

private suspend fun exportMermaidDiagramToPng(
    context: Context,
    activity: android.app.Activity,
    diagram: MermaidDiagram,
    surfaceColor: Int,
    watermarkColor: Int,
): Boolean = withContext(Dispatchers.Default) {
    runCatching {
        val density = context.resources.displayMetrics.density
        val maxDim = max(diagram.width, diagram.height).coerceAtLeast(1f)
        val scale = minOf(density * 2f, 4096f / maxDim).coerceAtLeast(1f)
        val outWidth = (diagram.width * scale).roundToInt().coerceAtLeast(1)
        val outHeight = (diagram.height * scale).roundToInt().coerceAtLeast(1)

        val request = buildSvgImageRequest(
            context = context,
            model = diagram.svgBytes,
            maxSizePx = max(outWidth, outHeight),
        )
        val result = context.imageLoader.execute(request)
        val svgBitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@runCatching false

        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(surfaceColor)
        canvas.drawBitmap(
            svgBitmap,
            null,
            android.graphics.Rect(0, 0, outWidth, outHeight),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = watermarkColor
            textSize = 14f * scale.coerceAtMost(2f)
        }
        canvas.drawText("rikka-ai.com", 20f, outHeight - 10f, watermarkPaint)

        withContext(Dispatchers.Main) {
            context.exportImage(activity, output, "mermaid_${System.currentTimeMillis()}.png")
        }
        true
    }.getOrDefault(false)
}

/**
 * Single shared offscreen WebView compiler that loads `mermaid.min.js` once per session
 * and compiles Mermaid DSL into pure SVG strings sequentially.
 */
private object MermaidSvgCompiler {
    data class RenderResult(val svg: String, val width: Float, val height: Float)

    private val renderMutex = Mutex()
    private val nextId = AtomicLong(1L)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<RenderResult?>>()

    private var webView: WebView? = null
    private var pageReady: CompletableDeferred<Boolean>? = null

    suspend fun render(context: Context, code: String, config: String): RenderResult? {
        val appContext = context.applicationContext
        return renderMutex.withLock {
            val ready = ensureWebViewReady(appContext)
            if (!ready) return@withLock null

            val id = nextId.getAndIncrement().toString()
            val deferred = CompletableDeferred<RenderResult?>()
            pending[id] = deferred

            withContext(Dispatchers.Main.immediate) {
                val view = webView
                if (view == null) {
                    pending.remove(id)
                    deferred.complete(null)
                    return@withContext
                }
                val js = "window.renderMermaid(${JSONObject.quote(id)}, ${JSONObject.quote(config)}, ${JSONObject.quote(code)});"
                view.evaluateJavascript(js, null)
            }

            try {
                withTimeoutOrNull(RENDER_TIMEOUT_MS) { deferred.await() }
            } finally {
                pending.remove(id)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun ensureWebViewReady(appContext: Context): Boolean {
        val existingReady = pageReady
        if (webView != null && existingReady != null) {
            return withTimeoutOrNull(RENDER_TIMEOUT_MS) { existingReady.await() } == true
        }

        val ready = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main.immediate) {
            if (webView != null && pageReady != null) {
                return@withContext
            }
            pageReady = ready
            val created = WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = false
                settings.textZoom = 100
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)

                val widthSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
                val heightSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
                measure(widthSpec, heightSpec)
                layout(0, 0, 1080, 1080)

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onRendered(id: String, svg: String, width: Float, height: Float) {
                            val result = if (svg.isNotEmpty() && width.isFinite() && width > 0f && height.isFinite() && height > 0f) {
                                RenderResult(svg, width, height)
                            } else {
                                null
                            }
                            pending.remove(id)?.complete(result)
                        }
                    },
                    "AndroidInterface",
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        val uri = request.url
                        if (uri.host.equals("rikkahub.local", ignoreCase = true) &&
                            uri.path?.startsWith("/assets/") == true
                        ) {
                            val assetPath = uri.path!!.removePrefix("/assets/")
                            if (assetPath.isNotEmpty() && !assetPath.contains("..")) {
                                val mime = if (assetPath.endsWith(".js", ignoreCase = true)) {
                                    "text/javascript"
                                } else {
                                    "application/octet-stream"
                                }
                                return runCatching {
                                    WebResourceResponse(mime, "UTF-8", appContext.assets.open(assetPath))
                                }.getOrNull()
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        ready.complete(true)
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        resetInternal()
                        return true
                    }
                }

                loadDataWithBaseURL(
                    WEB_VIEW_BASE_URL,
                    SHELL_HTML,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
            webView = created
        }

        val target = pageReady ?: ready
        val ok = withTimeoutOrNull(RENDER_TIMEOUT_MS) { target.await() } == true
        if (!ok) {
            withContext(Dispatchers.Main.immediate) { resetInternal() }
        }
        return ok
    }

    private fun resetInternal() {
        pageReady?.complete(false)
        pageReady = null
        webView?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.removeJavascriptInterface("AndroidInterface")
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
        webView = null
        pending.values.forEach { it.complete(null) }
        pending.clear()
    }

    private val SHELL_HTML = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <script src="$WEB_VIEW_ASSET_URL/html/mermaid.min.js"></script>
        </head>
        <body>
            <div id="diagram"></div>
            <script>
                window.renderMermaid = async function(id, configJson, code) {
                    const container = document.querySelector('#diagram');
                    try {
                        const config = JSON.parse(configJson);
                        mermaid.initialize(config);
                        const result = await mermaid.render('mermaid-svg-' + id, code.trim());
                        container.innerHTML = result.svg;
                        const svg = container.querySelector(':scope > svg');
                        const box = svg.viewBox.baseVal;
                        const bounds = svg.getBoundingClientRect();
                        const width = box.width || bounds.width;
                        const height = box.height || bounds.height;
                        if (!width || !height) throw new Error('Empty Mermaid diagram');
                        if (!svg.getAttribute('viewBox')) {
                            svg.setAttribute('viewBox', '0 0 ' + width + ' ' + height);
                        }
                        svg.setAttribute('width', width);
                        svg.setAttribute('height', height);
                        svg.style.removeProperty('max-width');
                        const html = svg.outerHTML;
                        container.innerHTML = '';
                        AndroidInterface.onRendered(id, html, width, height);
                    } catch (error) {
                        container.innerHTML = '';
                        AndroidInterface.onRendered(id, '', 0, 0);
                    }
                };
            </script>
        </body>
        </html>
    """.trimIndent()
}

private fun Color.toMermaidCssColor(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return if (alpha >= 0.999f) {
        String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    } else {
        String.format(Locale.US, "rgba(%d,%d,%d,%.3f)", r, g, b, alpha)
    }
}

private fun mermaidConfig(colorScheme: ColorScheme): String {
    val primaryColor = colorScheme.primaryContainer.toMermaidCssColor()
    val primaryBorder = colorScheme.primary.copy(alpha = 0.45f).toMermaidCssColor()
    val secondaryColor = colorScheme.secondaryContainer.toMermaidCssColor()
    val secondaryBorder = colorScheme.secondary.copy(alpha = 0.4f).toMermaidCssColor()
    val tertiaryColor = colorScheme.tertiaryContainer.toMermaidCssColor()
    val tertiaryBorder = colorScheme.tertiary.copy(alpha = 0.4f).toMermaidCssColor()
    val background = colorScheme.background.toMermaidCssColor()
    val surfaceContainerLow = colorScheme.surfaceContainerLow.toMermaidCssColor()
    val surfaceContainerHigh = colorScheme.surfaceContainerHigh.toMermaidCssColor()
    val outlineVariant = colorScheme.outlineVariant.toMermaidCssColor()
    val onPrimary = colorScheme.onPrimaryContainer.toMermaidCssColor()
    val onSecondary = colorScheme.onSecondaryContainer.toMermaidCssColor()
    val onTertiary = colorScheme.onTertiaryContainer.toMermaidCssColor()
    val onSurface = colorScheme.onSurface.toMermaidCssColor()
    val onSurfaceVariant = colorScheme.onSurfaceVariant.toMermaidCssColor()
    val errorColor = colorScheme.error.toMermaidCssColor()
    val onErrorColor = colorScheme.onError.toMermaidCssColor()

    return """
        {
            "startOnLoad": false,
            "theme": "base",
            "securityLevel": "strict",
            "suppressErrorRendering": true,
            "htmlLabels": false,
            "themeCSS": ".node rect { rx: 8px; ry: 8px; } .cluster rect { rx: 10px; ry: 10px; } .edgePath .path { stroke-width: 1.5px !important; }",
            "flowchart": {
                "htmlLabels": false,
                "curve": "basis",
                "padding": 10,
                "nodeSpacing": 28,
                "rankSpacing": 34,
                "useMaxWidth": false
            },
            "sequence": {
                "useMaxWidth": false,
                "actorMargin": 32,
                "messageMargin": 28
            },
            "themeVariables": {
                "fontFamily": "sans-serif",
                "fontSize": "16px",

                "primaryColor": "$primaryColor",
                "primaryTextColor": "$onPrimary",
                "primaryBorderColor": "$primaryBorder",

                "secondaryColor": "$secondaryColor",
                "secondaryTextColor": "$onSecondary",
                "secondaryBorderColor": "$secondaryBorder",

                "tertiaryColor": "$tertiaryColor",
                "tertiaryTextColor": "$onTertiary",
                "tertiaryBorderColor": "$tertiaryBorder",

                "background": "$background",
                "mainBkg": "$primaryColor",
                "secondBkg": "$secondaryColor",

                "lineColor": "$onSurfaceVariant",
                "textColor": "$onSurface",
                "edgeLabelBackground": "$surfaceContainerHigh",

                "nodeBkg": "$primaryColor",
                "nodeBorder": "$primaryBorder",
                "clusterBkg": "$surfaceContainerLow",
                "clusterBorder": "$outlineVariant",

                "actorBorder": "$primaryBorder",
                "actorBkg": "$surfaceContainerLow",
                "actorTextColor": "$onSurface",
                "actorLineColor": "$outlineVariant",
                "signalColor": "$onSurfaceVariant",
                "signalTextColor": "$onSurface",

                "taskBorderColor": "$primaryBorder",
                "taskBkgColor": "$primaryColor",
                "taskTextLightColor": "$onPrimary",
                "taskTextDarkColor": "$onSurface",

                "labelColor": "$onSurface",
                "errorBkgColor": "$errorColor",
                "errorTextColor": "$onErrorColor"
            }
        }
    """.trimIndent()
}
