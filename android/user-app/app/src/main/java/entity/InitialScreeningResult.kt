package entity

import entity.UserBaseInfo
import com.google.gson.annotations.SerializedName

data class InitialScreeningResult(
    @SerializedName("initial_id") val id: Int,
    @SerializedName("nucleic_acid_result") val nucleicAcidResult: String,
    @SerializedName("protein_result") val proteinResult: String,
    @SerializedName("CTC_result") val ctcResult: String,
    @SerializedName("vaginal_discharge_result") val vaginalDischargeResult: String,
    @SerializedName("colposcopy_result") val colposcopyResult: String,
    @SerializedName("initial_date") val initialDate: String,
    @SerializedName("pid") val userInfo: UserBaseInfo // 关联的用户信息
)