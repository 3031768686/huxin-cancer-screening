package com.example.demo.repository

import com.example.demo.entity.InitialScreeningResult
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface InitialScreeningResultRepository : JpaRepository<InitialScreeningResult, Int> {
    // 修正方法名：通过关联字段 pid 的 userId 字段查询（匹配 UserBaseInfo 的主键）
    fun findByPidUserId(pidUserId: String): List<InitialScreeningResult>
}