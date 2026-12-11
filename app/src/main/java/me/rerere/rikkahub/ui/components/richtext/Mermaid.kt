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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.exportImage
import me.rerere.ui.toast.ToastType
import me.rerere.ui.webview.WEB_VIEW_ASSET_URL
import me.rerere.ui.webview.WEB_VIEW_BASE_URL
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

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
        val maxWidthDp = maxWidth.value.coerceAtLeast(1f)
        val isWideDiagram = diagram != null && diagram.width > maxWidthDp * 1.75f
        val (displayWidthDp, displayHeightDp) = if (diagram == null) {
            maxWidthDp to 88f
        } else if (isWideDiagram) {
            val wideScale = 0.72f
            val targetW = maxOf(maxWidthDp, diagram.width * wideScale)
            val targetH = minOf(diagram.height * wideScale, INLINE_MAX_HEIGHT.toFloat())
                .coerceAtLeast(56f)
            targetW to targetH
        } else {
            val maxScale = if (diagram.width < maxWidthDp) 1.2f else 1f
            val fitScale = minOf(maxScale, maxWidthDp / diagram.width)
            val unclampedHeight = diagram.height * fitScale
            val needsVerticalCap = unclampedHeight > INLINE_MAX_HEIGHT
            val targetH = minOf(unclampedHeight, INLINE_MAX_HEIGHT.toFloat())
                .coerceAtLeast(1f)
                .let { if (!needsVerticalCap) ceil(it.toDouble()).toFloat() + 1f else it }
            maxWidthDp to targetH
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(displayHeightDp.dp)
                .then(
                    if (isWideDiagram) {
                        Modifier.horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.clipToBounds()
                    }
                ),
            contentAlignment = if (isWideDiagram) Alignment.CenterStart else Alignment.Center,
        ) {
            if (diagram != null) {
                SvgArtwork(
                    model = diagram.svgBytes,
                    description = null,
                    modifier = if (isWideDiagram) {
                        Modifier
                            .width(displayWidthDp.dp)
                            .height(displayHeightDp.dp)
                            .clickable { onClick?.invoke() ?: run { showFullscreen = true } }
                    } else {
                        Modifier
                            .fillMaxSize()
                            .clickable { onClick?.invoke() ?: run { showFullscreen = true } }
                    },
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
        SvgPreviewDialog(
            model = diagram.svgBytes,
            onDismiss = onDismiss,
            framed = true,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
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
                function polishSvg(svg, diagramType) {
                    svg.querySelectorAll('.node rect.basic, .node rect.label-container, .classGroup rect, .entityBox').forEach(r => {
                        const rx = r.getAttribute('rx');
                        if (!rx || rx === '0') {
                            r.setAttribute('rx', '8');
                            r.setAttribute('ry', '8');
                        }
                    });
                    svg.querySelectorAll('.cluster rect').forEach(r => {
                        r.setAttribute('rx', '12');
                        r.setAttribute('ry', '12');
                    });
                    svg.querySelectorAll('.actor').forEach(r => {
                        r.setAttribute('rx', '8');
                        r.setAttribute('ry', '8');
                    });
                    svg.querySelectorAll('.note, .edgeLabel rect, .labelBkg').forEach(r => {
                        r.setAttribute('rx', '6');
                        r.setAttribute('ry', '6');
                    });
                    svg.querySelectorAll('.packetBlock').forEach(r => {
                        r.setAttribute('rx', '6');
                        r.setAttribute('ry', '6');
                    });
                    svg.querySelectorAll('.task').forEach(r => {
                        r.setAttribute('rx', '4');
                        r.setAttribute('ry', '4');
                    });
                    if (diagramType === 'block') {
                        svg.querySelectorAll('marker.block').forEach(m => {
                            m.setAttribute('markerWidth', '7.5');
                            m.setAttribute('markerHeight', '7.5');
                            if (m.id.endsWith('pointEnd')) m.setAttribute('refX', '8');
                            if (m.id.endsWith('pointStart')) m.setAttribute('refX', '2');
                        });
                    }
                    if (diagramType === 'packet') {
                        const bbox = svg.getBBox();
                        if (bbox && bbox.width > 0 && bbox.height > 0) {
                            const pad = 10;
                            const vx = bbox.x - pad;
                            const vy = bbox.y - pad;
                            const vw = bbox.width + pad * 2;
                            const vh = bbox.height + pad * 2;
                            svg.setAttribute('viewBox', vx + ' ' + vy + ' ' + vw + ' ' + vh);
                        }
                    }
                }

                window.renderMermaid = async function(id, configJson, code) {
                    const container = document.querySelector('#diagram');
                    try {
                        const config = JSON.parse(configJson);
                        mermaid.initialize(config);
                        const result = await mermaid.render('mermaid-svg-' + id, code.trim());
                        container.innerHTML = result.svg;
                        const svg = container.querySelector(':scope > svg');
                        polishSvg(svg, result.diagramType);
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
    val isDark = colorScheme.background.luminance() < 0.5f
    val primaryColor = colorScheme.primaryContainer.toMermaidCssColor()
    val primaryBorder = colorScheme.primary.copy(alpha = 0.55f).toMermaidCssColor()
    val secondaryColor = colorScheme.secondaryContainer.toMermaidCssColor()
    val secondaryBorder = colorScheme.secondary.copy(alpha = 0.5f).toMermaidCssColor()
    val tertiaryColor = colorScheme.tertiaryContainer.toMermaidCssColor()
    val tertiaryBorder = colorScheme.tertiary.copy(alpha = 0.5f).toMermaidCssColor()
    val background = colorScheme.background.toMermaidCssColor()
    val surfaceContainerLow = colorScheme.surfaceContainerLow.toMermaidCssColor()
    val surfaceContainer = colorScheme.surfaceContainer.toMermaidCssColor()
    val surfaceContainerHigh = colorScheme.surfaceContainerHigh.toMermaidCssColor()
    val outlineVariant = colorScheme.outlineVariant.toMermaidCssColor()
    val onPrimary = colorScheme.onPrimaryContainer.toMermaidCssColor()
    val onSecondary = colorScheme.onSecondaryContainer.toMermaidCssColor()
    val onTertiary = colorScheme.onTertiaryContainer.toMermaidCssColor()
    val onSurface = colorScheme.onSurface.toMermaidCssColor()
    val onSurfaceVariant = colorScheme.onSurfaceVariant.toMermaidCssColor()
    val errorColor = colorScheme.error.toMermaidCssColor()
    val onErrorColor = colorScheme.onError.toMermaidCssColor()
    val primaryAccent = colorScheme.primary.toMermaidCssColor()
    val secondaryAccent = colorScheme.secondary.toMermaidCssColor()
    val tertiaryAccent = colorScheme.tertiary.toMermaidCssColor()

    val pie1 = primaryAccent
    val pie2 = secondaryAccent
    val pie3 = tertiaryAccent
    val pie4 = if (isDark) "#7FCFB6" else "#2E7D6B"
    val pie5 = if (isDark) "#F6B882" else "#C26D2D"
    val pie6 = if (isDark) "#9ECAFF" else "#3B78B8"
    val pie7 = if (isDark) "#E4B7F3" else "#8B51A3"
    val pie8 = if (isDark) "#F2B8B5" else "#B84A4A"

    val themeCss = buildString {
        append(".node rect, .node circle, .node ellipse, .node polygon, .node path { stroke-width: 1.5px !important; } ")
        append(".cluster rect { stroke-width: 1.2px !important; } ")
        append(".edgePath .path, .flowchart-link { stroke-width: 1.6px !important; stroke-linecap: round; stroke-linejoin: round; } ")
        append(".marker, .arrowheadPath { stroke-width: 1px !important; } ")
        append(".packetBlock { fill: $primaryColor !important; stroke: $primaryBorder !important; stroke-width: 1.5px !important; } ")
        append(".packetLabel { fill: $onPrimary !important; font-size: 13px !important; font-weight: 600 !important; } ")
        append(".packetByte { fill: $onSurfaceVariant !important; font-size: 11px !important; font-weight: 500 !important; } ")
        append(".packetTitle { fill: $onSurface !important; font-size: 15px !important; font-weight: 600 !important; } ")
        append(".actor { stroke-width: 1.5px !important; } ")
        append(".actor-line { stroke-dasharray: 4 3; stroke-width: 1.2px !important; } ")
        append(".messageLine0, .messageLine1 { stroke-width: 1.5px !important; } ")
        append(".note { stroke-width: 1.2px !important; } ")
        append(".divider line, .classGroup line { stroke: $outlineVariant !important; }")
    }

    return """
        {
            "startOnLoad": false,
            "theme": "base",
            "htmlLabels": false,
            "themeCSS": ${JSONObject.quote(themeCss)},
            "flowchart": {
                "htmlLabels": false,
                "curve": "basis",
                "padding": 14,
                "nodeSpacing": 32,
                "rankSpacing": 40,
                "useMaxWidth": false
            },
            "block": {
                "padding": 16,
                "useMaxWidth": false
            },
            "packet": {
                "bitWidth": 36,
                "rowHeight": 44,
                "paddingX": 6,
                "paddingY": 10,
                "showBits": true,
                "useMaxWidth": false
            },
            "sequence": {
                "useMaxWidth": false,
                "actorMargin": 40,
                "messageMargin": 32,
                "boxMargin": 12,
                "noteMargin": 12,
                "mirrorActors": true
            },
            "gantt": {
                "useMaxWidth": false,
                "barHeight": 24,
                "barGap": 6,
                "topPadding": 44,
                "leftPadding": 75,
                "fontSize": 12,
                "sectionFontSize": 13
            },
            "class": {
                "htmlLabels": false,
                "useMaxWidth": false,
                "padding": 14
            },
            "state": {
                "useMaxWidth": false,
                "dividerMargin": 12,
                "sizeUnit": 6,
                "padding": 10
            },
            "er": {
                "useMaxWidth": false,
                "layoutDirection": "TB",
                "entityPadding": 14,
                "fontSize": 13
            },
            "pie": {
                "useMaxWidth": false,
                "textPosition": 0.7
            },
            "mindmap": {
                "useMaxWidth": false,
                "padding": 14
            },
            "timeline": {
                "useMaxWidth": false,
                "padding": 14
            },
            "gitGraph": {
                "useMaxWidth": false,
                "mainBranchName": "main",
                "showBranches": true,
                "showCommitLabel": true
            },
            "journey": {
                "useMaxWidth": false
            },
            "quadrantChart": {
                "useMaxWidth": false
            },
            "xyChart": {
                "useMaxWidth": false
            },
            "kanban": {
                "useMaxWidth": false
            },
            "architecture": {
                "useMaxWidth": false
            },
            "themeVariables": {
                "darkMode": $isDark,
                "fontFamily": "sans-serif",
                "fontSize": "15px",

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
                "titleColor": "$onSurface",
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
                "activationBkgColor": "$secondaryColor",
                "activationBorderColor": "$secondaryBorder",
                "noteBkgColor": "$tertiaryColor",
                "noteBorderColor": "$tertiaryBorder",
                "noteTextColor": "$onTertiary",
                "labelBoxBkgColor": "$surfaceContainerHigh",
                "labelBoxBorderColor": "$outlineVariant",
                "labelTextColor": "$onSurface",
                "loopTextColor": "$onSurface",

                "classText": "$onSurface",
                "attributeBackgroundColorOdd": "$surfaceContainerLow",
                "attributeBackgroundColorEven": "$surfaceContainer",

                "taskBorderColor": "$primaryBorder",
                "taskBkgColor": "$primaryColor",
                "taskTextLightColor": "$onPrimary",
                "taskTextDarkColor": "$onSurface",
                "activeTaskBkgColor": "$secondaryColor",
                "activeTaskBorderColor": "$secondaryBorder",
                "doneTaskBkgColor": "$surfaceContainerHigh",
                "doneTaskBorderColor": "$outlineVariant",
                "critBkgColor": "$errorColor",
                "critBorderColor": "$errorColor",
                "sectionBkgColor": "$surfaceContainerLow",
                "altSectionBkgColor": "$surfaceContainer",
                "gridColor": "$outlineVariant",
                "todayLineColor": "$errorColor",

                "pie1": "$pie1",
                "pie2": "$pie2",
                "pie3": "$pie3",
                "pie4": "$pie4",
                "pie5": "$pie5",
                "pie6": "$pie6",
                "pie7": "$pie7",
                "pie8": "$pie8",
                "pieStrokeColor": "$background",
                "pieStrokeWidth": "2px",
                "pieTitleTextColor": "$onSurface",
                "pieSectionTextColor": "$background",
                "pieLegendTextColor": "$onSurface",
                "pieOuterStrokeColor": "transparent",

                "cScale0": "$primaryColor",
                "cScale1": "$secondaryColor",
                "cScale2": "$tertiaryColor",
                "cScale3": "$surfaceContainerHigh",
                "cScale4": "$primaryColor",
                "cScale5": "$secondaryColor",
                "cScale6": "$tertiaryColor",
                "cScale7": "$surfaceContainerHigh",
                "cScaleLabel0": "$onPrimary",
                "cScaleLabel1": "$onSecondary",
                "cScaleLabel2": "$onTertiary",
                "cScaleLabel3": "$onSurface",
                "cScaleLabel4": "$onPrimary",
                "cScaleLabel5": "$onSecondary",
                "cScaleLabel6": "$onTertiary",
                "cScaleLabel7": "$onSurface",

                "git0": "$pie1",
                "git1": "$pie2",
                "git2": "$pie3",
                "git3": "$pie4",
                "git4": "$pie5",
                "git5": "$pie6",
                "git6": "$pie7",
                "git7": "$pie8",
                "commitLabelColor": "$onSurface",
                "commitLabelBackground": "$surfaceContainerHigh",
                "tagLabelColor": "$onPrimary",
                "tagLabelBackground": "$primaryColor",
                "tagLabelBorder": "$primaryBorder",

                "labelColor": "$onSurface",
                "errorBkgColor": "$errorColor",
                "errorTextColor": "$onErrorColor"
            }
        }
    """.trimIndent()
}
