package com.geeksville.mesh.network

import com.google.gson.annotations.SerializedName

// --- Request Models ---

data class ChatRequest(
    val model: String,
    val messages: List<Message>
)

data class Message(
    val role: String,
    val content: List<ContentPart>
)

sealed class ContentPart {
    data class TextPart(
        val type: String = "text",
        val text: String
    ) : ContentPart()

    data class ImageUrlPart(
        val type: String = "image_url",
        @SerializedName("image_url")
        val imageUrl: ImageUrl
    ) : ContentPart()
}

data class ImageUrl(
    val url: String // This will be the Base64 encoded image string
)


// --- Response Models ---

data class ChatResponse(
    val id: String,
    val model: String,
    val choices: List<Choice>
)

data class Choice(
    val message: ResponseMessage
)

data class ResponseMessage(
    val role: String,
    val content: String
)