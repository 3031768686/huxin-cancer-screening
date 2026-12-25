package com.example.demo.repository

import com.example.demo.entity.ComprehensiveResult
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ComprehensiveResultRepository : JpaRepository<ComprehensiveResult, Int> {
    // 修正方法名：通过关联字段 pidc 的 userId 字段查询（匹配 UserBaseInfo 的主键）
    fun findByPidcUserId(pidcUserId: String): List<ComprehensiveResult>
}