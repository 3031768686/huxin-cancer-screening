package com.example.demo.service

import com.example.demo.entity.ComprehensiveResult
import com.example.demo.repository.ComprehensiveResultRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.util.Optional

@Service
class ComprehensiveResultService {

    @Autowired
    private lateinit var comprehensiveResultRepository: ComprehensiveResultRepository

    // 1. 新增/修改综合筛查结果（补充关联用户ID的非空校验）
    fun saveComprehensiveResult(result: ComprehensiveResult): ComprehensiveResult {
        if (result.breastIndex == null) {
            throw RuntimeException("乳腺指数不能为空！")
        }
        if (result.cervicalIndex == null) {
            throw RuntimeException("宫颈指数不能为空！")
        }
        if (result.breastScreeningResult.isNullOrBlank()) {
            throw RuntimeException("乳腺筛查结果不能为空！")
        }
        if (result.cervicalScreeningResult.isNullOrBlank()) {
            throw RuntimeException("宫颈筛查结果不能为空！")
        }
        if (result.pidc == null || result.pidc?.userId.isNullOrBlank()) {
            throw RuntimeException("综合筛查结果必须关联用户，且用户ID（userId）不能为空！")
        }
        return comprehensiveResultRepository.save(result)
    }

    // 2. 根据 ID 查询综合筛查结果（保持不变）
    fun getComprehensiveResultById(id: Int?): Optional<ComprehensiveResult> {
        if (id == null || id < 0) {
            return Optional.empty()
        }
        return comprehensiveResultRepository.findById(id)
    }

    // 3. 查询所有综合筛查结果（保持不变）
    fun getAllComprehensiveResults(): List<ComprehensiveResult> {
        return comprehensiveResultRepository.findAll()
    }

    // 4. 根据 ID 删除综合筛查结果（保持不变）
    fun deleteComprehensiveResultById(id: Int?) {
        if (id == null || !comprehensiveResultRepository.existsById(id)) {
            throw RuntimeException("要删除的综合筛查结果不存在，ID：$id")
        }
        comprehensiveResultRepository.deleteById(id)
    }

    // 5. 根据用户ID（userId）查询综合筛查结果（修正参数类型、方法名）
    fun getResultsByPidcUserId(pidcUserId: String): List<ComprehensiveResult> {
        if (pidcUserId.isBlank()) {
            throw RuntimeException("用户ID（userId）不能为空！")
        }
        return comprehensiveResultRepository.findByPidcUserId(pidcUserId)
    }
}