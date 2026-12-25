package com.example.demo.controller

import com.example.demo.entity.InitialScreeningResult
import com.example.demo.service.InitialScreeningResultService
import com.example.demo.util.SimpleAESUtil
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.format.DateTimeFormatter

/**
 * 初筛结果控制器
 * 适配 Jackson 序列化（解决循环引用+时间类型序列化）
 * 核心功能：增删改查 + 加密用户ID查询
 */
@RestController
@RequestMapping("/api/initial-screening")
class InitialScreeningResultController {
    // 日志对象（生产环境规范）
    private val log = LoggerFactory.getLogger(javaClass)

    // 注入Service层
    @Autowired
    private lateinit var initialScreeningResultService: InitialScreeningResultService

    // 初始化Jackson ObjectMapper（兼容所有版本，无编译错误）
    private val objectMapper: ObjectMapper = ObjectMapper().apply {
        // 1. 注册Java 8时间模块（自动处理Instant/LocalDateTime等，官方推荐）
        registerModule(JavaTimeModule())
        // 2. 关闭时间戳序列化（强制输出ISO8601字符串格式，与前端对齐）
        disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        // 3. 空对象序列化不报错
        configure(com.fasterxml.jackson.databind.SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
        // 4. 忽略未知字段（前端传多余字段不报错）
        configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        // 5. 配置全局日期格式化（兜底，兼容所有时间类型）
        setDateFormat(com.fasterxml.jackson.databind.util.StdDateFormat())
        // 移除无效的FormatFeature配置，LocalDateTime格式化由JavaTimeModule自动处理
    }

    // 1. 新增初筛结果
    @PostMapping
    fun createInitialResult(@RequestBody result: InitialScreeningResult): ResponseEntity<InitialScreeningResult> {
        return try {
            val savedResult = initialScreeningResultService.saveResult(result)
            log.info("新增初筛结果成功，ID：{}", savedResult.id)
            ResponseEntity(savedResult, HttpStatus.CREATED)
        } catch (e: IllegalArgumentException) {
            log.error("新增初筛结果参数错误：{}", e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null)
        } catch (e: RuntimeException) {
            log.error("新增初筛结果失败：{}", e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 2. 根据ID查询初筛结果
    @GetMapping("/{id}")
    fun getInitialResultById(@PathVariable id: Int): ResponseEntity<InitialScreeningResult> {
        return try {
            val result = initialScreeningResultService.getResultById(id)
            if (result.isPresent) {
                log.info("查询初筛结果成功，ID：{}", id)
                ResponseEntity(result.get(), HttpStatus.OK)
            } else {
                log.warn("初筛结果不存在，ID：{}", id)
                ResponseEntity(HttpStatus.NOT_FOUND)
            }
        } catch (e: IllegalArgumentException) {
            log.error("查询初筛结果参数错误（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null)
        } catch (e: RuntimeException) {
            log.error("查询初筛结果失败（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 3. 查询所有初筛结果
    @GetMapping("/all")
    fun getAllInitialResults(): ResponseEntity<List<InitialScreeningResult>> {
        return try {
            val results = initialScreeningResultService.getAllResults()
            log.info("查询所有初筛结果成功，共{}条", results.size)
            ResponseEntity(results, HttpStatus.OK)
        } catch (e: RuntimeException) {
            log.error("查询所有初筛结果失败：{}", e.message, e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null)
        }
    }

    // 4. 根据ID删除初筛结果
    @DeleteMapping("/{id}")
    fun deleteInitialResultById(@PathVariable id: Int): ResponseEntity<Void> {
        return try {
            initialScreeningResultService.deleteResultById(id)
            log.info("删除初筛结果成功，ID：{}", id)
            ResponseEntity(HttpStatus.NO_CONTENT)
        } catch (e: IllegalArgumentException) {
            log.error("删除初筛结果参数错误（ID：{}）：{}", id, e.message, e)
            ResponseEntity.status(HttpStatus.BAD_REQUEST).build()
        } catch (e: RuntimeException) {
            log.error("删除初筛结果失败（ID：{}）：{}", id, e.message, e)
            ResponseEntity(HttpStatus.NOT_FOUND)
        }
    }

    // 5. 核心接口：根据加密用户ID查询初筛结果（适配Jackson，保留核心逻辑）
    @GetMapping("/by-pid")
    fun getInitialResultsByPidUserId(
        @RequestParam encryptedPidUserId: String
    ): ResponseEntity<String> {
        return try {
            // 步骤1：打印接收的参数（日志替代println）
            log.info("===== 接口请求调试 =====")
            log.info("接收的加密参数：[{}]", encryptedPidUserId)

            // 步骤2：解密前端传入的加密用户ID（已兼容空格→+号）
            val pidUserId = SimpleAESUtil.decrypt(encryptedPidUserId)
            log.info("解密后的用户ID：[{}]", pidUserId)

            // 步骤3：校验用户ID合法性
            if (pidUserId.isBlank() || pidUserId.length != 18) {
                throw IllegalArgumentException("用户ID（身份证号）格式错误：$pidUserId")
            }

            // 步骤4：调用Service查询数据
            val results = initialScreeningResultService.getResultsByPidUserId(pidUserId)
            log.info("查询到数据条数：{}", results.size)

            // 步骤5：将查询结果转为JSON（核心替换：Jackson替代Gson）
            val resultJson = objectMapper.writeValueAsString(results)
            log.info("序列化后的JSON：[{}]", resultJson)

            // 步骤6：加密JSON结果
            val encryptedResult = SimpleAESUtil.encrypt(resultJson)
            log.info("加密后的返回结果：[{}]", encryptedResult)

            // 步骤7：清理字符串（移除首尾空格/换行）
            val cleanEncryptedResult = encryptedResult.trim()
            log.info("清理后的返回结果：[{}]", cleanEncryptedResult)
            log.info("========================")

            // 步骤8：返回干净的加密字符串
            ResponseEntity.ok(cleanEncryptedResult)
        } catch (e: IllegalArgumentException) {
            // 参数/格式错误
            log.error("===== 接口参数异常 =====", e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "参数格式错误"}").trim()
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorMsg)
        } catch (e: RuntimeException) {
            // 业务逻辑错误（解密/查询/加密失败）
            log.error("===== 接口业务异常 =====", e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：${e.message ?: "业务处理异常"}").trim()
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorMsg)
        } catch (e: Exception) {
            // 未知异常
            log.error("===== 接口未知异常 =====", e)
            val errorMsg = SimpleAESUtil.encrypt("查询失败：未知系统错误").trim()
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorMsg)
        }
    }

    // 可选：如果需要自定义LocalDateTime格式，添加此方法（替代无效的FormatFeature配置）
    private fun getCustomLocalDateTimeFormatter(): DateTimeFormatter {
        return DateTimeFormatter.ISO_LOCAL_DATE_TIME
        // 若需自定义格式，可改为：
        // return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}