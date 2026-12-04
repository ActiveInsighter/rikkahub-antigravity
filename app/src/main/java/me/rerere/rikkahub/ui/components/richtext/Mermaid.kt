package me.rerere.rikkahub.ui.components.richtext

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.escapeHtml
import me.rerere.rikkahub.utils.exportImage
import me.rerere.rikkahub.utils.toCssHex
import me.rerere.ui.toast.ToastType
import me.rerere.ui.webview.WEB_VIEW_ASSET_URL
import me.rerere.ui.webview.WEB_VIEW_BASE_URL
import me.rerere.ui.webview.WebView
import me.rerere.ui.webview.rememberWebViewState
import kotlin.math.abs
import kotlin.math.ceil

private const val INLINE_MAX_HEIGHT = 680
private val mermaidRenderCache = object : LruCache<Pair<String, String>, MermaidDiagram>(4 * 1024 * 1024) {
    override fun sizeOf(key: Pair<String, String>, value: MermaidDiagram): Int =
        2 * (key.first.length + key.second.length + value.svg.length)
}

internal data class MermaidDiagram(val svg: String, val width: Float, val height: Float)

internal class MermaidPreviewState(val code: String, val config: String) {
    private val key = code to config
    val initialDiagram: MermaidDiagram? = mermaidRenderCache.get(key)
    var diagram by mutableStateOf(initialDiagram)
        private set
    var failed by mutableStateOf(false)
        private set

    fun complete(svg: String, width: Float, height: Float) {
        if (svg.isNotEmpty()) {
            val result = MermaidDiagram(svg, width, height)
            mermaidRenderCache.put(key, result)
            diagram = result
        }
        failed = false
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
            IconButton(onClick = { showFullscreen = true }) {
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
) {
    key(state) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().layout { measurable, constraints ->
                // Keep the WebView mounted while source is displayed, without placing it.
                val placeable = measurable.measure(constraints)
                val height = if (visible) placeable.height else constraints.constrainHeight(0)
                layout(placeable.width, height) {
                    if (visible) placeable.placeRelative(0, 0)
                }
            },
        ) {
            val diagram = state.diagram
            val unclampedHeight = if (diagram == null) {
                88f
            } else {
                minOf(diagram.height, maxWidth.value / diagram.width * diagram.height)
            }
            val needsVerticalScroll = diagram != null && unclampedHeight > INLINE_MAX_HEIGHT
            val targetHeight = if (diagram == null) {
                88.dp
            } else {
                minOf(unclampedHeight, INLINE_MAX_HEIGHT.toFloat())
                    .coerceAtLeast(1f)
                    .let { if (!needsVerticalScroll) ceil(it.toDouble()).toFloat() + 1f else it }
                    .dp
            }
            val height by animateDpAsState(targetHeight, tween(180), label = "Mermaid height")
            MermaidCanvas(
                state = state,
                fullscreen = false,
                visible = visible,
                needsVerticalScroll = needsVerticalScroll,
                modifier = Modifier.fillMaxWidth().height(height).clipToBounds(),
                onExportReady = onExportReady,
            )
        }
    }
}

@Composable
internal fun MermaidPreviewDialog(state: MermaidPreviewState, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize()) {
                MermaidCanvas(
                    state = state,
                    fullscreen = true,
                    visible = true,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .zIndex(1f),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(HugeIcons.Cancel01, contentDescription = stringResource(R.string.update_card_close))
                    }
                }
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun MermaidCanvas(
    state: MermaidPreviewState,
    fullscreen: Boolean,
    visible: Boolean,
    modifier: Modifier,
    needsVerticalScroll: Boolean = false,
    onExportReady: ((() -> Unit)?) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val activity = LocalActivity.current
    val toaster = LocalToaster.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val diagram = if (fullscreen) state.diagram else state.initialDiagram
    val html = remember(state, colors, diagram, fullscreen) {
        if (fullscreen && diagram == null) null else buildMermaidHtml(state, diagram, colors, fullscreen)
    }
    var rendered by remember(html) { mutableStateOf(false) }
    var failed by remember(html) { mutableStateOf(false) }
    var showLoader by remember { mutableStateOf(false) }
    val showError = failed || (html == null && state.failed)
    LaunchedEffect(html, showError, rendered, visible) {
        showLoader = false
        if (!showError && !rendered && visible) {
            delay(180)
            showLoader = true
        }
    }
    LaunchedEffect(html, rendered, failed) {
        if (html != null && !rendered && !failed) {
            delay(12_000)
            failed = true
            if (!fullscreen) state.fail()
        }
    }
    val alpha by animateFloatAsState(if (rendered) 1f else 0f, tween(180), label = "Mermaid reveal")

    Box(modifier, contentAlignment = Alignment.Center) {
        if (html != null) {
            val latestOnExportReady by rememberUpdatedState(onExportReady)
            val bridge = remember(html, activity, context, toaster) {
                MermaidInterface(
                    onRendered = { svg, width, height ->
                        handler.post {
                            if (width.isFinite() && width > 0f && height.isFinite() && height > 0f) {
                                if (!fullscreen) state.complete(svg, width, height)
                                failed = false
                                rendered = true
                            } else {
                                failed = true
                                if (!fullscreen) state.fail()
                            }
                        }
                    },
                    onExport = { image ->
                        handler.post {
                            runCatching {
                                val bytes = Base64.decode(image, Base64.DEFAULT)
                                val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                                context.exportImage(
                                    checkNotNull(activity), bitmap, "mermaid_${System.currentTimeMillis()}.png",
                                )
                            }.onSuccess {
                                toaster.show(context.getString(R.string.mermaid_export_success), type = ToastType.Success)
                            }.onFailure {
                                toaster.show(context.getString(R.string.mermaid_export_failed), type = ToastType.Error)
                            }
                        }
                    },
                )
            }
            val viewState = rememberWebViewState(
                data = html,
                baseUrl = WEB_VIEW_BASE_URL,
                mimeType = "text/html",
                interfaces = mapOf("AndroidInterface" to bridge),
                settings = {
                    setSupportZoom(fullscreen)
                    builtInZoomControls = fullscreen
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = false
                    textZoom = 100
                },
            )
            if (!fullscreen) {
                DisposableEffect(viewState, rendered, activity) {
                    if (rendered && activity != null) {
                        latestOnExportReady {
                            viewState.webView?.evaluateJavascript("exportSvgToPng();", null)
                        }
                    }
                    onDispose { latestOnExportReady(null) }
                }
            }
            key(viewState) {
                val showScrollbar = !fullscreen && needsVerticalScroll
                WebView(
                    state = viewState,
                    modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
                    showLoadingIndicator = false,
                    reuseView = false,
                    onCreated = { webView ->
                        webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        webView.isVerticalScrollBarEnabled = showScrollbar
                        webView.isHorizontalScrollBarEnabled = false
                        webView.overScrollMode = if (showScrollbar) View.OVER_SCROLL_IF_CONTENT_SCROLLS else View.OVER_SCROLL_NEVER
                        webView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
                        if (!fullscreen) {
                            var startX = 0f
                            var startY = 0f
                            webView.setOnTouchListener { v, event ->
                                val canScrollUp = v.canScrollVertically(-1)
                                val canScrollDown = v.canScrollVertically(1)
                                val canScrollHoriz = v.canScrollHorizontally(-1) || v.canScrollHorizontally(1)
                                if (!canScrollUp && !canScrollDown && !canScrollHoriz) {
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                    return@setOnTouchListener false
                                }
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        startX = event.x
                                        startY = event.y
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        val dx = event.x - startX
                                        val dy = event.y - startY
                                        if (abs(dy) >= abs(dx)) {
                                            if (abs(dy) > 4f) {
                                                val shouldDisallow = (dy > 0 && canScrollUp) || (dy < 0 && canScrollDown)
                                                v.parent?.requestDisallowInterceptTouchEvent(shouldDisallow)
                                            }
                                        } else if (abs(dx) > 4f) {
                                            val shouldDisallow = (dx > 0 && v.canScrollHorizontally(-1)) || (dx < 0 && v.canScrollHorizontally(1))
                                            v.parent?.requestDisallowInterceptTouchEvent(shouldDisallow)
                                        }
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                    }
                                }
                                false
                            }
                        }
                    },
                    onUpdated = { webView ->
                        webView.isVerticalScrollBarEnabled = showScrollbar
                        webView.overScrollMode = if (showScrollbar) View.OVER_SCROLL_IF_CONTENT_SCROLLS else View.OVER_SCROLL_NEVER
                    },
                )
            }
        }
        AnimatedVisibility(
            visible = showLoader && !showError && !rendered,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
        ) {
            LoadingIndicator()
        }
        if (showError) {
            Text(
                text = stringResource(R.string.mermaid_preview_error),
                modifier = Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private class MermaidInterface(
    private val onRendered: (String, Float, Float) -> Unit,
    private val onExport: (String) -> Unit,
) {
    @JavascriptInterface
    fun rendered(svg: String, width: Float, height: Float) = onRendered(svg, width, height)

    @JavascriptInterface
    fun exportImage(image: String) = onExport(image)
}

private fun buildMermaidHtml(
    state: MermaidPreviewState,
    diagram: MermaidDiagram?,
    colors: ColorScheme,
    fullscreen: Boolean,
): String {
    val zoom = if (fullscreen) "maximum-scale=5, user-scalable=yes" else "maximum-scale=1, user-scalable=no"
    val surface = if (fullscreen) colors.surface.toCssHex() else "transparent"
    val script = if (diagram == null) """<script src="${WEB_VIEW_ASSET_URL}/html/mermaid.min.js"></script>""" else ""
    val content = if (diagram == null) """<pre id="source" hidden>${state.code.escapeHtml()}</pre>""" else diagram.svg
    val layout = if (fullscreen) "width: 100vw; min-height: 100vh; padding: 12px;" else ""
    val svgWidth = if (fullscreen) {
        "'min(calc(100vw - 24px), calc((100vh - 24px) * ' + aspect + '))'"
    } else {
        "'min(' + width + 'px, 100%)'"
    }
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, ${zoom}">
            ${script}
            <style>
                html, body { margin: 0; background: ${surface}; }
                #diagram {
                    box-sizing: border-box;
                    display: flex;
                    justify-content: center;
                    align-items: center;
                    ${layout}
                }
                #diagram > svg { display: block; flex: none; background: transparent !important; }
                #diagram .node rect { rx: 8px; ry: 8px; }
                #diagram .cluster rect { rx: 10px; ry: 10px; }
                #diagram .edgePath .path { stroke-width: 1.5px !important; }
            </style>
        </head>
        <body>
            <div id="diagram">${content}</div>
            <script>
                (() => {
                    const container = document.querySelector('#diagram');
                    async function render() {
                        const source = document.querySelector('#source');
                        if (source) {
                            mermaid.initialize(${state.config});
                            const result = await mermaid.render('mermaid-svg', source.textContent.trim());
                            container.innerHTML = result.svg;
                            result.bindFunctions?.(container);
                        }

                        const svg = container.querySelector(':scope > svg');
                        const box = svg.viewBox.baseVal;
                        const bounds = svg.getBoundingClientRect();
                        const width = box.width || bounds.width;
                        const height = box.height || bounds.height;
                        if (!width || !height) throw new Error('Empty Mermaid diagram');

                        const originalSvg = source ? svg.outerHTML : '';
                        const aspect = width / height;
                        svg.style.setProperty('width', ${svgWidth}, 'important');
                        svg.style.setProperty('max-width', '100%', 'important');
                        svg.style.setProperty('height', 'auto', 'important');
                        svg.style.aspectRatio = width + ' / ' + height;

                        ${exportSvgJs(colors.surface.toCssHex(), colors.onSurfaceVariant.toCssHex())}
                        AndroidInterface.rendered(originalSvg, width, height);
                    }

                    render().catch(error => {
                        console.error(error);
                        AndroidInterface.rendered('', 0, 0);
                    });
                })();
            </script>
        </body>
        </html>
    """.trimIndent()
}

private fun exportSvgJs(surface: String, onSurfaceVariant: String): String = """
    window.exportSvgToPng = async function() {
        try {
            const scale = Math.min((window.devicePixelRatio || 1) * 2, 4096 / Math.max(width, height));
            const canvas = document.createElement('canvas');
            canvas.width = Math.max(1, Math.round(width * scale));
            canvas.height = Math.max(1, Math.round(height * scale));
            const ctx = canvas.getContext('2d');
            const copy = svg.cloneNode(true);
            copy.setAttribute('width', width);
            copy.setAttribute('height', height);
            copy.style.setProperty('width', width + 'px', 'important');
            copy.style.setProperty('height', height + 'px', 'important');
            copy.style.removeProperty('max-width');
            const xml = new XMLSerializer().serializeToString(copy);
            const img = new Image();
            img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(xml);
            await img.decode();
            ctx.fillStyle = '${surface}';
            ctx.fillRect(0, 0, canvas.width, canvas.height);
            ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
            ctx.font = '14px sans-serif';
            ctx.fillStyle = '${onSurfaceVariant}';
            ctx.fillText('rikka-ai.com', 20, canvas.height - 10);
            AndroidInterface.exportImage(canvas.toDataURL('image/png').split(',')[1]);
        } catch (error) {
            AndroidInterface.exportImage('');
        }
    };
""".trimIndent()

private fun mermaidConfig(colorScheme: ColorScheme): String {
    val primaryColor = colorScheme.primaryContainer.toCssHex()
    val primaryBorder = colorScheme.primary.copy(alpha = 0.45f).toCssHex()
    val secondaryColor = colorScheme.secondaryContainer.toCssHex()
    val secondaryBorder = colorScheme.secondary.copy(alpha = 0.4f).toCssHex()
    val tertiaryColor = colorScheme.tertiaryContainer.toCssHex()
    val tertiaryBorder = colorScheme.tertiary.copy(alpha = 0.4f).toCssHex()
    val background = colorScheme.background.toCssHex()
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
        {
            startOnLoad: false,
            theme: 'base',
            flowchart: {
                curve: 'basis',
                padding: 10,
                nodeSpacing: 28,
                rankSpacing: 34,
                useMaxWidth: false
            },
            sequence: {
                useMaxWidth: false,
                actorMargin: 32,
                messageMargin: 28
            },
            themeVariables: {
                fontFamily: 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
                fontSize: '16px',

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
        }
    """.trimIndent()
}
