package com.example.demo.util

import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 后端AES加密工具类（与前端完全对齐）
 * 🔴 必须与前端的 SimpleAESUtil 完全一致
 */
object SimpleAESUtil {
    // 密钥：16位字符（必须和前端一致）
    private const val SECRET_KEY = "1234567890abcdef"

    // 🔴 ECB 模式 + PKCS5Padding，与前端保持完全一致
    private const val AES_ALGORITHM = "AES/ECB/PKCS5Padding"

    /**
     * 加密：明文 → AES加密 → Base64编码
     * @param plainText 待加密的明文字符串
     * @return Base64编码的加密字符串
     */
    fun encrypt(plainText: String): String {
        return try {
            // 1. 创建AES密钥规范（UTF-8编码）
            val keySpec = SecretKeySpec(SECRET_KEY.toByteArray(StandardCharsets.UTF_8), "AES")
            // 2. 初始化加密器（ECB模式）
            val cipher = Cipher.getInstance(AES_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec)
            // 3. 执行加密并转为Base64（无换行符）
            val encryptBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            Base64.getEncoder().encodeToString(encryptBytes)
        } catch (e: Exception) {
            throw RuntimeException("AES加密失败：${e.message}", e)
        }
    }

    /**
     * 解密：Base64解码 → AES解密 → 明文
     * 🔴 核心修复：兼容URL传输中+号转空格、URL安全Base64编码等场景
     * @param cipherText Base64编码的加密字符串
     * @return 解密后的明文字符串
     */
    fun decrypt(cipherText: String): String {
        return try {
            // 1. 密文预处理：还原URL转义字符 + 清理空白
            val processedText = cipherText
                .replace(" ", "+")          // 关键：将URL传输中变成空格的+号还原
                .replace("\\s".toRegex(), "")// 清理所有空白字符（空格/换行/制表符）
                .replace("-", "+")          // 兼容URL安全Base64的+号（可选）
                .replace("_", "/")          // 兼容URL安全Base64的/号（可选）

            // 调试日志：打印处理前后的密文（方便定位问题）
            println("【解密调试】原始密文：[$cipherText]")
            println("【解密调试】处理后密文：[$processedText]")

            // 2. 创建AES密钥规范
            val keySpec = SecretKeySpec(SECRET_KEY.toByteArray(StandardCharsets.UTF_8), "AES")
            // 3. 初始化解密器
            val cipher = Cipher.getInstance(AES_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, keySpec)
            // 4. Base64解码后执行解密
            val cipherBytes = Base64.getDecoder().decode(processedText)
            val decryptBytes = cipher.doFinal(cipherBytes)
            // 5. 转为UTF-8明文
            val plainText = String(decryptBytes, StandardCharsets.UTF_8)

            // 调试日志：打印解密结果
            println("【解密调试】解密结果：[$plainText]")
            return plainText
        } catch (e: Exception) {
            // 增强异常信息，方便定位问题
            val errorMsg = "AES解密失败：密文[$cipherText]，原因：${e.message}"
            println("【解密错误】$errorMsg")
            throw RuntimeException(errorMsg, e)
        }
    }

    /**
     * 测试工具类：生成加密登录请求/身份证号密文，验证加解密一致性
     * 新增：测试带空格的密文解密（模拟前端URL传输场景）
     */
    @JvmStatic
    fun main(args: Array<String>) {
        // ========== 场景1：生成完整登录JSON的加密密文 ==========
        val loginJson = "{\"idCard\":\"411326200604044426\",\"userName\":\"张三\",\"userPhone\":\"13800138000\"}"
        println("===== 完整登录JSON加密测试 =====")
        println("原始JSON: $loginJson")

        val encryptedLoginData = encrypt(loginJson)
        println("加密后密文: \n$encryptedLoginData")

        val decryptedLoginData = decrypt(encryptedLoginData)
        println("解密验证: $decryptedLoginData")
        println("加密解密一致性: ${loginJson == decryptedLoginData}\n")

        // ========== 场景2：单独生成身份证号的加密密文 ==========
        val targetIdCard = "411326200604044426"
        println("===== 身份证号单独加密测试 =====")
        println("原始身份证号: $targetIdCard")

        val encryptedIdCard = encrypt(targetIdCard)
        println("身份证号密文: \n$encryptedIdCard")

        val decryptedIdCard = decrypt(encryptedIdCard)
        println("解密验证: $decryptedIdCard")
        println("加密解密一致性: ${targetIdCard == decryptedIdCard}\n")

        // ========== 场景3：测试带空格的密文解密（模拟前端URL传输问题） ==========
        println("===== 模拟URL传输空格问题测试 =====")
        val faultyCipherText = encryptedIdCard.replace("+", " ") // 将+号替换为空格
        println("带空格的密文: \n$faultyCipherText")

        val fixedDecryptedIdCard = decrypt(faultyCipherText)
        println("修复后解密结果: $fixedDecryptedIdCard")
        println("修复后一致性: ${targetIdCard == fixedDecryptedIdCard}")
    }
}