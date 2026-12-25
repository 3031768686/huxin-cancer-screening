package com.geeksville.mesh.network // 请确保这是你的正确包名

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit // 确保导入这个类

object ApiClient {

    private const val BASE_URL = "https://dashscope.aliyuncs.com/"

    // 创建一个日志拦截器，用于调试时查看网络请求和响应
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY // 设置日志级别
    }

    // --- 关键修改在这里 ---
    // 我们需要重新配置 OkHttpClient 来增加超时时间
    private val httpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor) // 添加日志拦截器

        // --- 新增的关键代码：设置超时时间 ---
        // 大幅延长连接、读取和写入的超时时间，以适应大模型较长的处理耗时
        .connectTimeout(90, TimeUnit.SECONDS) // 连接超时
        .readTimeout(90, TimeUnit.SECONDS)    // 读取超时 (最重要)
        .writeTimeout(90, TimeUnit.SECONDS)   // 写入超时

        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(httpClient) // 使用我们上面配置好的 httpClient
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val qwenApiService: QwenApiService by lazy {
        retrofit.create(QwenApiService::class.java)
    }
}