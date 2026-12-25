package com.geeksville.mesh.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface QwenApiService {

    // API的端点 (Endpoint)
    @POST("api/v1/services/aigc/multimodal-generation/generation")
    suspend fun getMultiModalAnalysis(
        @Header("Authorization") apiKey: String,
        @Body request: QwenVLRequest // 使用新的请求模型
    ): Response<QwenVLResponse> // 使用新的响应模型

}