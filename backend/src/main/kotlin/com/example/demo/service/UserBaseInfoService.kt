package com.example.demo.service

import com.example.demo.entity.UserBaseInfo
import java.util.Optional

interface UserBaseInfoService {
    // 已有方法
    fun saveUser(user: UserBaseInfo): UserBaseInfo
    fun getUserById(userId: String): Optional<UserBaseInfo>
    fun getAllUsers(): List<UserBaseInfo>
    fun deleteUserById(userId: String)
    fun getUserByPhone(phone: String): Optional<UserBaseInfo>

    // 新增：根据姓名、手机号、身份证号联合查询用户
    fun findByUserNameAndUserPhoneAndUserId(
        userName: String,
        userPhone: String,
        idCard: String
    ): Optional<UserBaseInfo>
}