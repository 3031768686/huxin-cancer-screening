package com.example.demo.repository

import com.example.demo.entity.UserBaseInfo
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.Optional

@Repository
// 主键类型从 Int 改为 String（与 UserBaseInfo 的 userId 类型一致）
interface UserBaseInfoRepository : JpaRepository<UserBaseInfo, String> {
    // 根据手机号查询（已正确匹配实体的 userPhone 字段）
    fun findByUserPhone(phone: String): Optional<UserBaseInfo>
    fun findByUserNameAndUserPhoneAndUserId(userName: String, userPhone: String, idCard: String): Optional<UserBaseInfo>

}