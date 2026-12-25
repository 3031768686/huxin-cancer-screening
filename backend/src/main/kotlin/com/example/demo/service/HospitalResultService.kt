package com.example.demo.service

import com.example.demo.entity.HospitalResult
import com.example.demo.repository.HospitalResultRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.util.Optional

@Service
class HospitalResultService {

    @Autowired
    private lateinit var hospitalResultRepository: HospitalResultRepository

    // 1. 新增或修改医院检查结果（补充关联用户ID的非空校验）
    fun saveHospitalResult(result: HospitalResult): HospitalResult {
        if (result.pidh == null || result.pidh?.userId.isNullOrBlank()) {
            throw RuntimeException("医院检查结果必须关联用户，且用户ID（userId）不能为空！")
        }
        return hospitalResultRepository.save(result)
    }

    // 2. 根据 ID 查询医院检查结果（保持不变）
    fun getHospitalResultById(id: Int?): Optional<HospitalResult> {
        if (id == null || id < 0) {
            return Optional.empty()
        }
        return hospitalResultRepository.findById(id)
    }

    // 3. 查询所有医院检查结果（保持不变）
    fun getAllHospitalResults(): List<HospitalResult> {
        return hospitalResultRepository.findAll()
    }

    // 4. 根据 ID 删除医院检查结果（保持不变）
    fun deleteHospitalResultById(id: Int?) {
        if (id == null || !hospitalResultRepository.existsById(id)) {
            throw RuntimeException("要删除的医院检查结果不存在，ID：$id")
        }
        hospitalResultRepository.deleteById(id)
    }

    // 5. 根据用户ID（userId）查询医院检查结果（修正参数类型、方法名）
    fun getResultsByPidhUserId(pidhUserId: String): List<HospitalResult> {
        if (pidhUserId.isBlank()) {
            throw RuntimeException("用户ID（userId）不能为空！")
        }
        return hospitalResultRepository.findByPidhUserId(pidhUserId)
    }
}