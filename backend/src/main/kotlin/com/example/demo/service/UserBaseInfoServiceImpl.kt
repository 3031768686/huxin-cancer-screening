package com.example.demo.service

import com.example.demo.entity.UserBaseInfo
import com.example.demo.repository.UserBaseInfoRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.util.Optional

@Service
class UserBaseInfoServiceImpl : UserBaseInfoService {  // 实现接口

    @Autowired
    private lateinit var userBaseInfoRepository: UserBaseInfoRepository

    override fun saveUser(user: UserBaseInfo): UserBaseInfo {
        if (user.userName.isNullOrBlank()) {
            throw RuntimeException("用户名不能为空！")
        }
        if (user.userPhone.isNullOrBlank()) {
            throw RuntimeException("手机号不能为空！")
        }
        if (user.userId.isNullOrBlank()) {
            throw RuntimeException("用户ID（身份证号）不能为空！")
        }
        return userBaseInfoRepository.save(user)
    }

    override fun getUserById(userId: String): Optional<UserBaseInfo> {
        return userBaseInfoRepository.findById(userId)
    }

    override fun getAllUsers(): List<UserBaseInfo> {
        return userBaseInfoRepository.findAll()
    }

    override fun deleteUserById(userId: String) {
        if (!userBaseInfoRepository.existsById(userId)) {
            throw RuntimeException("要删除的用户不存在，ID：$userId")
        }
        userBaseInfoRepository.deleteById(userId)
    }

    override fun getUserByPhone(phone: String): Optional<UserBaseInfo> {
        return userBaseInfoRepository.findByUserPhone(phone)
    }

    // 新增：实现联合查询方法
    override fun findByUserNameAndUserPhoneAndUserId(
        userName: String,
        userPhone: String,
        idCard: String
    ): Optional<UserBaseInfo> {
        // 调用 Repository 层的联合查询方法（需确保 Repository 中已定义）
        return userBaseInfoRepository.findByUserNameAndUserPhoneAndUserId(userName, userPhone, idCard)
    }
}