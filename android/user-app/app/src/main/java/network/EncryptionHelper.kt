package network

import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.google.gson.JsonObject
import map.LoginRequest
import utils.SimpleAESUtil

/**
 * 加密辅助类 - 修复：返回包装对象匹配后端期望
 */
object EncryptionHelper {

    @PublishedApi
    internal val gson = GsonBuilder()
        .disableHtmlEscaping()
        .create()

    /**
     * 🔴 加密登录请求 - 返回包装对象（匹配后端期望）
     * @param request 原始的登录请求对象
     * @return 包装后的加密请求对象
     */
    fun encryptLoginRequest(request: LoginRequest): EncryptedRequest {
        return try {
            // 1. 将登录请求对象转换为JSON字符串
            val jsonString = gson.toJson(request)
            Log.d("EncryptionHelper", "📤 原始JSON: $jsonString")

            if (jsonString.isBlank()) {
                throw Exception("请求对象转换为JSON后为空")
            }

            // 2. 使用AES加密JSON字符串
            val encryptedData = SimpleAESUtil.encrypt(jsonString)
            Log.d("EncryptionHelper", "📤 加密后长度: ${encryptedData.length}")
            Log.d("EncryptionHelper", "📤 加密结果: $encryptedData")

            // 3. 🔴 返回包装对象（后端期望的格式）
            EncryptedRequest(encryptedData)
        } catch (e: Exception) {
            Log.e("EncryptionHelper", "❌ 加密失败: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }

    /**
     * 解密响应数据 - 使用 reified 泛型
     * @param encryptedResponse 后端返回的加密字符串
     * @return 解密后的对象
     */
    inline fun <reified T> decryptResponse(encryptedResponse: String): T? {
        return try {
            val decryptedJson = SimpleAESUtil.decrypt(encryptedResponse)
            Log.d("EncryptionHelper", "📥 解密后JSON: $decryptedJson")
            gson.fromJson(decryptedJson, T::class.java)
        } catch (e: Exception) {
            Log.e("EncryptionHelper", "❌ 解密失败: ${e.message}")
            e.printStackTrace()
            null
        }
    }

    /**
     * 解密响应为Map
     * @param encryptedResponse 后端返回的加密字符串
     * @return 解密后的Map对象
     */
    fun decryptToMap(encryptedResponse: String): Map<String, Any>? {
        return try {
            val decryptedJson = SimpleAESUtil.decrypt(encryptedResponse)

            // 使用 TypeToken 获取参数化类型
            val type = object : TypeToken<Map<String, Any>>() {}.type
            val result: Map<String, Any>? = gson.fromJson(decryptedJson, type)

            Log.d("EncryptionHelper", "📥 解密为Map: $result")
            result
        } catch (e: Exception) {
            Log.e("EncryptionHelper", "❌ 解密失败", e)
            null
        }
    }

    /**
     * 备用方法：通过 JsonObject 转换
     */
    fun decryptToMapAlternative(encryptedResponse: String): Map<String, Any>? {
        return try {
            val decryptedJson = SimpleAESUtil.decrypt(encryptedResponse)

            // 先解析为 JsonObject，再转换
            val jsonObject = gson.fromJson(decryptedJson, JsonObject::class.java)
            jsonObject.entrySet().associate {
                it.key to (it.value as Any)
            }
        } catch (e: Exception) {
            Log.e("EncryptionHelper", "❌ 解密失败", e)
            null
        }
    }

    /**
     * 获取响应码的快捷方法
     */
    fun getResponseCode(encryptedResponse: String): Int {
        return try {
            val map = decryptToMap(encryptedResponse)
            (map?.get("code") as? Number)?.toInt() ?: 500
        } catch (e: Exception) {
            500
        }
    }

    /**
     * 获取响应消息的快捷方法
     */
    fun getResponseMessage(encryptedResponse: String): String {
        return try {
            val map = decryptToMap(encryptedResponse)
            map?.get("message") as? String ?: "未知错误"
        } catch (e: Exception) {
            "未知错误"
        }
    }
}