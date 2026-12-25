package network

import com.google.gson.annotations.SerializedName

data class EncryptedResponse(
    @SerializedName("code")
    val code: Int,

    @SerializedName("message")
    val message: String,

    @SerializedName("data")
    val data: String?
)