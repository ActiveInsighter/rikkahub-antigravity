package me.rerere.rikkahub.ui.pages.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.agent.AgentUsageRecordEntity
import me.rerere.rikkahub.data.agent.AgentUsageTotals

/**
 * Agent 用量统计页只订阅本地 Room 的聚合结果，不在进入页面时做网络同步或全表解析，
 * 保证从 Agent 页面打开统计页时立即显示内容。
 */
class AgentStatsVM(
    private val repository: AgentRepository,
) : ViewModel() {
    val totals: StateFlow<AgentUsageTotals?> = repository.observeUsageTotals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val recent: StateFlow<List<AgentUsageRecordEntity>> = repository.observeRecentUsage(limit = 30)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
