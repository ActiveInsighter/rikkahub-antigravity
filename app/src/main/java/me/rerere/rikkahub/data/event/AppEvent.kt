package me.rerere.rikkahub.data.event

import me.rerere.ai.ui.UIMessage
import kotlin.uuid.Uuid

sealed class AppEvent {
    data class Speak(val text: String) : AppEvent()
    data object OpenUsageAccessSettings : AppEvent()

    /** 聊天生成过程中的流式更新，由 ChatNotificationManager 消费用于 Live Update 通知。 */
    data class ChatGenerationUpdate(
        val conversationId: Uuid,
        val lastMessage: UIMessage,
        val senderName: String,
    ) : AppEvent()

    /**
     * 聊天生成结束（完成、失败或取消）。
     * [contentPreview] 为 null 时仅取消 Live Update 通知，不发送完成通知。
     */
    data class ChatGenerationEnded(
        val conversationId: Uuid,
        val senderName: String,
        val contentPreview: String?,
    ) : AppEvent()

    /** Agent 云端任务结束（完成或失败），用于 APP 内与后台通知。 */
    data class AgentJobFinished(
        val conversationId: Uuid,
        val title: String,
        val success: Boolean,
        val preview: String,
        val viewing: Boolean = false,
    ) : AppEvent()

    /** 用户打开了指定的 Agent 对话，用于清理该对话的未读完成通知。 */
    data class AgentConversationOpened(
        val conversationId: Uuid,
    ) : AppEvent()
}
