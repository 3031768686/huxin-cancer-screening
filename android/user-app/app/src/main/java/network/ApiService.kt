// network/ApiService.kt
package network

import retrofit2.Call
import retrofit2.http.*

// API接口定义
interface ApiService {

    // 登录接口（加密传输）
    @POST("api/user/login")
    @Headers("Content-Type: application/json")
    fun userLogin(
        @Body request: EncryptedRequest  // 🔴 发送包装对象，不是字符串
    ): Call<String>  // 响应仍然是加密字符串
    // 获取初筛结果（加密传输）
    @GET("api/initial-screening/by-pid")
    @Headers(
        "Content-Type: application/json",
        "Accept: application/json"
    )
    fun getInitialScreeningByUserId(
        @Query("encryptedUserId") encryptedUserId: String
    ): Call<EncryptedResponse>

    // 获取医院结果（加密传输）
    @GET("api/hospital-result/by-pidh")
    @Headers(
        "Content-Type: application/json",
        "Accept: application/json"
    )
    fun getHospitalResultByUserId(
        @Query("encryptedUserId") encryptedUserId: String
    ): Call<EncryptedResponse>

    // 获取综合结果（加密传输）
    @GET("api/comprehensive-result/by-pidc")
    @Headers(
        "Content-Type: application/json",
        "Accept: application/json"
    )
    fun getComprehensiveResultByUserId(
        @Query("encryptedUserId") encryptedUserId: String
    ): Call<EncryptedResponse>
}