package network

import com.google.gson.annotations.SerializedName

data class EncryptedRequest(
    @SerializedName("encryptedData")
    val encryptedData: String
)