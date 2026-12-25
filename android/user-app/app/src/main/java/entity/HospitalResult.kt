package entity

import entity.UserBaseInfo
import com.google.gson.annotations.SerializedName

data class HospitalResult(
    @SerializedName("hospital_result_id") val id: Int,
    @SerializedName("Breast_US") val breastUs: String,
    @SerializedName("Breast_MMG") val breastMmg: String,
    @SerializedName("Breast_MRI") val breastMri: String,
    @SerializedName("Cervical_US") val cervicalUs: String,
    @SerializedName("hospital_date") val hospitalDate: String,
    @SerializedName("pidh") val userInfo: UserBaseInfo // 关联的用户信息
)