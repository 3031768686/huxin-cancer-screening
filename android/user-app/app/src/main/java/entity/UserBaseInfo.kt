package entity

import com.google.gson.annotations.SerializedName
import kotlinx.parcelize.Parcelize
import android.os.Parcelable

@Parcelize
data class UserBaseInfo(
    @SerializedName("userId") val idCard: String? = null,
    @SerializedName("userName") val userName: String? = null,
    @SerializedName("userPhone") val userPhone: String? = null,
) : Parcelable