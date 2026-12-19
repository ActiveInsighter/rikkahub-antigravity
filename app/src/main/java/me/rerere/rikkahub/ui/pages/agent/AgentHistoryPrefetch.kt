@file:Suppress("DEPRECATION")
@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package me.rerere.rikkahub.ui.pages.agent

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutPrefetchState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import kotlin.uuid.Uuid

@Composable
internal fun rememberAgentListState(id: Uuid, messageCount: Int): LazyListState {
    // Data arrives asynchronously. Start at the trailing spacer on the first
    // populated measure. Appending messages must not reset a reader's position.
    return key(id, messageCount > 0) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = messageCount,
            prefetchStrategy = remember { AgentHistoryPrefetch() },
        )
    }
}

// Compose 1.13's cache window starts by prefetching towards higher indices,
// i.e. past the end of a chat. Use the strategy API until cache windows can
// precompose older messages *before* the first drag. Let Compose schedule the
// work in idle frame time. Two neighbours cover a user prompt and its reply.
private class AgentHistoryPrefetch : LazyListPrefetchStrategy {
    private val pending = mutableMapOf<Int, LazyLayoutPrefetchState.PrefetchHandle>()
    private var first = -1
    private var last = -1
    private var count = 0

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        val items = layoutInfo.visibleItemsInfo
        val start = items.firstOrNull()?.index ?: -1
        val end = items.lastOrNull()?.index ?: -1
        if (start == first && end == last && count == layoutInfo.totalItemsCount) return
        first = start
        last = end
        count = layoutInfo.totalItemsCount
        val iterator = pending.iterator()
        while (iterator.hasNext()) {
            val (index, handle) = iterator.next()
            if (first < 0 || index !in 0 until count || index in first..last ||
                index < first - 2 || index > last + 2
            ) {
                handle.cancel()
                iterator.remove()
            }
        }
        if (first < 0) return
        for (distance in 1..2) {
            val older = first - distance
            val newer = last + distance
            if (older >= 0 && older !in pending) pending[older] = schedulePrefetch(older)
            if (newer < count && newer !in pending) pending[newer] = schedulePrefetch(newer)
        }
    }

    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) = Unit

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
}
