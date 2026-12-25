package com.example.demo.service

import com.example.demo.entity.InitialScreeningResult
import com.example.demo.repository.InitialScreeningResultRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.util.Optional

@Service
class InitialScreeningResultService {

    @Autowired
    private lateinit var initialScreeningResultRepository: InitialScreeningResultRepository

    // 1. 新增/修改初筛结果
    fun saveResult(result: InitialScreeningResult): InitialScreeningResult {
        // 校验核心字段非空
        if (result.nucleicAcidResult.isNullOrBlank()) {
            throw RuntimeException("核酸检测结果不能为空！")
        }
        if (result.pid == null || result.pid?.userId.isNullOrBlank()) {
            throw RuntimeException("关联的用户ID不能为空！")
        }
        return initialScreeningResultRepository.save(result)
    }

    // 2. 根据 ID 查询初筛结果
    fun getResultById(id: Int?): Optional<InitialScreeningResult> {
        if (id == null || id < 0) {
            return Optional.empty()
        }
        return initialScreeningResultRepository.findById(id)
    }

    // 3. 查询所有初筛结果
    fun getAllResults(): List<InitialScreeningResult> {
        return initialScreeningResultRepository.findAll()
    }

    // 4. 根据 ID 删除初筛结果
    fun deleteResultById(id: Int?) {
        if (id == null || !initialScreeningResultRepository.existsById(id)) {
            throw RuntimeException("要删除的初筛结果不存在，ID：$id")
        }
        initialScreeningResultRepository.deleteById(id)
    }

    // 5. 根据用户ID（userId）查询初筛结果
    fun getResultsByPidUserId(pidUserId: String): List<InitialScreeningResult> {
        // 校验用户ID非空
        if (pidUserId.isBlank()) {
            throw RuntimeException("用户ID不能为空！")
        }
        return initialScreeningResultRepository.findByPidUserId(pidUserId)
    }
}