package com.example.demo.controller

import com.example.demo.entity.ComprehensiveResult
import com.example.demo.service.ComprehensiveResultService
import com.example.demo.util.SimpleAESUtil
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * 综合筛查结果控制器
 * 仅使用 Jackson 序列化（移除 Gson），支持加密传输
 */
@RestController
@RequestMapping("/api/comprehensive-result")
class ComprehensiveResultController {
    // 日志对象（替换 println，生产环境规范）
    private val log = LoggerFactory.getLogger(javaClass)

    @Autowired
    private lateinit var comprehensiveResultService: ComprehensiveResultService

    // 初始化 Jackson ObjectMapper（全局复用，支持时间类型+循环引用）
    private val objectMapper: ObjectMapper = ObjectMapper().apply {
        // 注册 Java 8 时间模块（处理 Instant/LocalDateTime 等）
        registerModule(JavaTimeModule())
        // 关闭时间戳序列化，强制输出 ISO8601 字符串（与实体类注解对齐）
        disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        // 空对象序列化不报错（避免无数据时序列化失败）
        configure(com.fasterxml.jackson.databind.SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
        // 忽略未知字段（前端传多余字段不报错）
        configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    }

    // 1. 新增综合筛查结果
    @PostMapping
    fun createComprehensiveResult(@RequestBody result: ComprehensiveResult): ResponseEntity<ComprehensiveResult> {
        return try {
            val savedResult = comprehensiveResultService.saveComprehensiveResult(result)
            log.info("新增综合筛查结果成功，ID：{}", savedResult.id)
            ResponseEntity(savedResult, HttpStatus.CREATED)
        } catch (e: IllegalArgumentException) {
            log.error("新增综合筛查结果参数错误：{}", e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null)
        } catch (e: RuntimeException) {
            log.error("新增综合筛查结果失败：{}", e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 2. 根据ID查询综合筛查结果
    @GetMapping("/{id}")
    fun getComprehensiveResultById(@PathVariable id: Int): ResponseEntity<ComprehensiveResult> {
        return try {
            val result = comprehensiveResultService.getComprehensiveResultById(id)
            if (result.isPresent) {
                log.info("查询综合筛查结果成功，ID：{}", id)
                ResponseEntity(result.get(), HttpStatus.OK)
            } else {
                log.warn("综合筛查结果不存在，ID：{}", id)
                ResponseEntity(HttpStatus.NOT_FOUND)
            }
        } catch (e: IllegalArgumentException) {
            log.error("查询综合筛查结果参数错误（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null)
        } catch (e: RuntimeException) {
            log.error("查询综合筛查结果失败（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 3. 查询所有综合筛查结果
    @GetMapping("/all")
    fun getAllComprehensiveResults(): ResponseEntity<List<ComprehensiveResult>> {
        return try {
            val resultList = comprehensiveResultService.getAllComprehensiveResults()
            log.info("查询所有综合筛查结果成功，共{}条", resultList.size)
            ResponseEntity(resultList, HttpStatus.OK)
        } catch (e: RuntimeException) {
            log.error("查询所有综合筛查结果失败：{}", e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 4. 根据ID删除综合筛查结果
    @DeleteMapping("/{id}")
    fun deleteComprehensiveResultById(@PathVariable id: Int): ResponseEntity<Void> {
        return try {
            comprehensiveResultService.deleteComprehensiveResultById(id)
            log.info("删除综合筛查结果成功，ID：{}", id)
            ResponseEntity(HttpStatus.NO_CONTENT)
        } catch (e: IllegalArgumentException) {
            log.error("删除综合筛查结果参数错误（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).build()
        } catch (e: RuntimeException) {
            log.error("删除综合筛查结果失败（ID：{}）：{}", id, e.message, e)
            ResponseEntity(HttpStatus.NOT_FOUND)
        }
    }

    // 5. 核心接口：加密用户ID查询综合筛查结果（仅用 Jackson）
    @GetMapping("/by-pidc")
    fun getComprehensiveResultsByPidcUserId(
        @RequestParam encryptedPidcUserId: String
    ): ResponseEntity<String> {
        return try {
            // 步骤1：解密前端传入的加密身份证号
            val pidcUserId = SimpleAESUtil.decrypt(encryptedPidcUserId)
            log.info("【解密调试】解密后的身份证号：{}", pidcUserId)

            // 步骤2：校验身份证号合法性（增强健壮性）
            if (pidcUserId.isBlank() || pidcUserId.length != 18) {
                throw IllegalArgumentException("身份证号格式错误：$pidcUserId（必须为18位）")
            }

            // 步骤3：调用Service查询数据
            val resultList = comprehensiveResultService.getResultsByPidcUserId(pidcUserId)
            log.info("【查询调试】查询到综合筛查结果条数：{}", resultList.size)

            // 步骤4：Jackson 序列化（替代 Gson）
            val resultJson = objectMapper.writeValueAsString(resultList)
            log.info("【序列化调试】Jackson 序列化后的JSON：{}", resultJson)

            // 步骤5：加密JSON结果（清理多余空格/换行）
            val encryptedResult = SimpleAESUtil.encrypt(resultJson).trim()

            // 步骤6：返回加密结果（无数据也正常返回加密空数组）
            ResponseEntity.ok(encryptedResult)
        } catch (e: IllegalArgumentException) {
            // 参数/格式错误（如身份证号非18位）
            log.error("【接口异常】参数错误：{}", e.message, e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "参数格式错误"}").trim()
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorMsg)
        } catch (e: RuntimeException) {
            // 业务逻辑错误（解密/查询/加密失败）
            log.error("【接口异常】业务处理失败：{}", e.message, e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "业务处理异常"}").trim()
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorMsg)
        } catch (e: Exception) {
            // 未知异常（兜底）
            log.error("【接口异常】未知错误", e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：未知系统错误").trim()
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorMsg)
        }
    }
}