package com.geeksville.mesh.network // 请确保这是你的正确包名

import com.google.gson.annotations.SerializedName

/**
 * 百炼多模态模型（如 qwen-vl-max）的请求体结构
 */
data class QwenVLRequest(
    val model: String,
    val input: Input,
)

data class Input(
    // 注意：这里也需要更新为 ChatMessage
    val messages: List<ChatMessage>
)

// *** 关键修改：将 Message 重命名为 ChatMessage ***
data class ChatMessage(
    val role: String,
    val content: List<Map<String, String>>
)


/**
 * 百炼多模-态模型的响应体结构
 */
data class QwenVLResponse(
    val output: Output?,
    @SerializedName("request_id")
    val requestId: String,
    val code: String?,
    val message: String?
)

data class Output(
    val choices: List<ChatChoice>?
)

data class ChatChoice(
    // *** 关键修改：这里引用的类型也更新为 ChatMessage ***
    // 这样修改后，红色的波浪线就会消失
    val message: ChatMessage
)