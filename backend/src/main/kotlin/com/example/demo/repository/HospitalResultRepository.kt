package com.example.demo.repository

import com.example.demo.entity.HospitalResult
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface HospitalResultRepository : JpaRepository<HospitalResult, Int> {
    // 修正方法名：通过关联字段 pidh 的 userId 字段查询（匹配 UserBaseInfo 的主键）
    fun findByPidhUserId(pidhUserId: String): List<HospitalResult>
}