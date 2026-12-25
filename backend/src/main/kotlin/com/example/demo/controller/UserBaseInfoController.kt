package com.example.demo.controller

import com.example.demo.entity.UserBaseInfo
import com.example.demo.service.UserBaseInfoService
import com.example.demo.util.SimpleAESUtil
import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/user")
class UserBaseInfoController {

    @Autowired
    private lateinit var userBaseInfoService: UserBaseInfoService

    // 🔴 修复：配置支持 Java 8 时间类型的 ObjectMapper
    private val jacksonMapper: ObjectMapper = jacksonObjectMapper().apply {
        // 注册 JavaTimeModule 支持 Java 8 时间类型
        registerModule(JavaTimeModule())
        // 禁用将日期写为时间戳
        disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        // 忽略 null 值
        setSerializationInclusion(JsonInclude.Include.NON_NULL)
        // 允许空对象
        disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
    }

    // 登录接口
    @PostMapping("/login")
    fun login(@RequestBody encryptedLoginRequest: EncryptedLoginRequest): ResponseEntity<String> {
        return try {
            println("=== 登录请求开始 ===")

            // 1. 解密
            println("接收到的加密数据: ${encryptedLoginRequest.encryptedData}")
            val loginRequestJson = SimpleAESUtil.decrypt(encryptedLoginRequest.encryptedData)
            println("解密后的JSON: $loginRequestJson")

            // 2. 解析
            val loginRequest = jacksonMapper.readValue<LoginRequest>(loginRequestJson)
            println("解析后的对象: idCard=${loginRequest.idCard}, userName=${loginRequest.userName}, userPhone=${loginRequest.userPhone}")

            // 3. 参数验证
            if (loginRequest.idCard.isBlank() || loginRequest.userName.isBlank() || loginRequest.userPhone.isBlank()) {
                throw IllegalArgumentException("请求参数不能为空")
            }

            // 4. 查询用户
            println("开始查询数据库...")
            val userOptional = userBaseInfoService.findByUserNameAndUserPhoneAndUserId(
                loginRequest.userName,
                loginRequest.userPhone,
                loginRequest.idCard
            )
            println("查询完成，结果是否存在: ${userOptional.isPresent}")

            // 5. 构建响应
            val responseMap = if (userOptional.isPresent) {
                println("用户存在，准备序列化...")
                mapOf(
                    "code" to 200,
                    "message" to "登录成功",
                    "data" to userOptional.get()
                )
            } else {
                println("用户不存在")
                mapOf(
                    "code" to 401,
                    "message" to "登录失败：姓名、手机号或身份证号不匹配",
                    "data" to null
                )
            }

            // 6. 序列化响应
            val responseJson = jacksonMapper.writeValueAsString(responseMap)
            println("响应JSON长度: ${responseJson.length}")

            // 7. 加密响应
            val encryptedResponse = SimpleAESUtil.encrypt(responseJson)

            if (userOptional.isPresent) {
                ResponseEntity.ok(encryptedResponse)
            } else {
                ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(encryptedResponse)
            }
        } catch (e: Exception) {
            println("=== 错误发生 ===")
            println("错误类型: ${e.javaClass.simpleName}")
            println("错误消息: ${e.message}")
            e.printStackTrace()

            val errorMap = mapOf(
                "code" to 500,
                "message" to "服务器错误：${e.message}",
                "data" to null
            )
            val errorJson = jacksonMapper.writeValueAsString(errorMap)
            val encryptedError = SimpleAESUtil.encrypt(errorJson)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(encryptedError)
        }
    }

    // 接收加密的登录请求参数
    data class EncryptedLoginRequest(
        @JsonProperty("encryptedData")
        val encryptedData: String = ""
    )

    // 根据实际接收的JSON字段名，使用驼峰命名映射
    data class LoginRequest(
        @JsonProperty("idCard")
        val idCard: String = "",
        @JsonProperty("userName")
        val userName: String = "",
        @JsonProperty("userPhone")
        val userPhone: String = ""
    )

    // 新增用户
    @PostMapping
    fun createUser(@RequestBody user: UserBaseInfo): ResponseEntity<UserBaseInfo> {
        return try {
            val savedUser = userBaseInfoService.saveUser(user)
            ResponseEntity(savedUser, HttpStatus.CREATED)
        } catch (e: RuntimeException) {
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null)
        }
    }

    // 根据ID查询用户
    @GetMapping("/{encryptedUserId}")
    fun getUserById(@PathVariable encryptedUserId: String): ResponseEntity<String> {
        return try {
            val userId = SimpleAESUtil.decrypt(encryptedUserId)
            println("解密后的用户ID：$userId")

            val userOptional = userBaseInfoService.getUserById(userId)

            val resultJson = if (userOptional.isPresent) {
                jacksonMapper.writeValueAsString(userOptional.get())
            } else {
                "null"
            }

            val encryptedResult = SimpleAESUtil.encrypt(resultJson)

            if (userOptional.isPresent) {
                ResponseEntity.ok(encryptedResult)
            } else {
                ResponseEntity.status(HttpStatus.NOT_FOUND).body(encryptedResult)
            }
        } catch (e: Exception) {
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "未知错误"}")
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorMsg)
        }
    }

    // 查询所有用户
    @GetMapping("/all")
    fun getAllUsers(): ResponseEntity<List<UserBaseInfo>> {
        return try {
            val userList = userBaseInfoService.getAllUsers()
            ResponseEntity(userList, HttpStatus.OK)
        } catch (e: RuntimeException) {
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 根据ID删除用户
    @DeleteMapping("/{userId}")
    fun deleteUserById(@PathVariable userId: String): ResponseEntity<Void> {
        return try {
            userBaseInfoService.deleteUserById(userId)
            ResponseEntity(HttpStatus.NO_CONTENT)
        } catch (e: RuntimeException) {
            ResponseEntity(HttpStatus.NOT_FOUND)
        }
    }

    // 根据手机号查询用户
    @GetMapping("/by-phone")
    fun getUserByPhone(@RequestParam encryptedPhone: String): ResponseEntity<String> {
        return try {
            val phone = SimpleAESUtil.decrypt(encryptedPhone)
            println("解密后的手机号：$phone")

            val userOptional = userBaseInfoService.getUserByPhone(phone)

            val resultJson = if (userOptional.isPresent) {
                jacksonMapper.writeValueAsString(userOptional.get())
            } else {
                "null"
            }

            val encryptedResult = SimpleAESUtil.encrypt(resultJson)

            if (userOptional.isPresent) {
                ResponseEntity.ok(encryptedResult)
            } else {
                ResponseEntity.status(HttpStatus.NOT_FOUND).body(encryptedResult)
            }
        } catch (e: Exception) {
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "未知错误"}")
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorMsg)
        }
    }
}