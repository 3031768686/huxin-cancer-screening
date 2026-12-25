package utils

import android.util.Base64
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 前端AES加密工具类（与后端完全对齐）
 * 后端：com.example.demo.util.SimpleAESUtil
 */
object SimpleAESUtil {

    // 🔴 密钥：16位字符（必须和后端完全一致）
    private const val SECRET_KEY = "1234567890abcdef"

    // 🔴 算法配置：ECB模式 + PKCS5Padding（与后端完全一致）
    private const val AES_ALGORITHM = "AES/ECB/PKCS5Padding"

    // 🔴 Base64配置：NO_WRAP（无换行符，与后端的getEncoder()行为一致）
    private const val BASE64_FLAGS = Base64.NO_WRAP

    fun encrypt(plainText: String): String {
        return try {
            val keySpec = SecretKeySpec(
                SECRET_KEY.toByteArray(StandardCharsets.UTF_8),
                "AES"
            )
            val cipher = Cipher.getInstance(AES_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec)
            val encryptBytes = cipher.doFinal(
                plainText.toByteArray(StandardCharsets.UTF_8)
            )
            // 🔴 NO_WRAP确保无换行符
            Base64.encodeToString(encryptBytes, BASE64_FLAGS)
        } catch (e: Exception) {
            e.printStackTrace()
            throw RuntimeException("AES加密失败: ${e.message}", e)
        }
    }

    fun decrypt(cipherText: String): String {
        return try {
            // 🔴 清洗输入数据（移除空白字符）
            val cleanCipherText = cipherText.replace("\\s".toRegex(), "")

            val keySpec = SecretKeySpec(
                SECRET_KEY.toByteArray(StandardCharsets.UTF_8),
                "AES"
            )
            val cipher = Cipher.getInstance(AES_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, keySpec)
            val cipherBytes = Base64.decode(cleanCipherText, BASE64_FLAGS)
            val decryptBytes = cipher.doFinal(cipherBytes)
            String(decryptBytes, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
            throw RuntimeException("AES解密失败: ${e.message}", e)
        }
    }
}