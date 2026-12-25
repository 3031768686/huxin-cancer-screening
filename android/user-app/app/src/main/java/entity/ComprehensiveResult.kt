package entity

import com.google.gson.annotations.SerializedName

data class ComprehensiveResult(
    @SerializedName("comprehensive_result_id") val id: Int,
    @SerializedName("Breast_index") val breastIndex: Int,
    @SerializedName("Cervical_index") val cervicalIndex: Int,
    @SerializedName("Breast_screening_result") val breastScreeningResult: String,
    @SerializedName("Cervical_screening_result") val cervicalScreeningResult: String,
    @SerializedName("comprehensive_date") val comprehensiveDate: String,
    @SerializedName("pidc") val userInfo: UserBaseInfo // 关联的用户信息
)