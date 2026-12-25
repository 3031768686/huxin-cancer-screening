package com.example.myapplication.utils

import android.content.Context
import android.content.SharedPreferences

object LoginStatusUtil {
    // SP文件名
    private const val PREF_NAME = "LoginStatusPrefs"
    // SP存储键
    private const val KEY_IS_LOGGED_IN = "isLoggedIn"
    private const val KEY_USER_NAME = "userName"
    private const val KEY_USER_ID_CARD = "userIdCard"

    // 初始化SP
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 保存登录状态与用户信息
     */
    fun saveLoginStatus(context: Context, userName: String, userIdCard: String) {
        getPrefs(context).edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_USER_ID_CARD, userIdCard)
            .apply() // 异步提交，主线程安全
    }

    /**
     * 获取是否已登录
     */
    fun isLoggedIn(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_IS_LOGGED_IN, false)
    }

    /**
     * 获取登录用户姓名
     */
    fun getUserName(context: Context): String {
        return getPrefs(context).getString(KEY_USER_NAME, "") ?: ""
    }

    /**
     * 获取登录用户身份证（脱敏处理）
     */
    fun getUserIdCardDesensitized(context: Context): String {
        val idCard = getPrefs(context).getString(KEY_USER_ID_CARD, "") ?: ""
        // 脱敏：显示前14位，后4位用*代替（18位身份证）
        return if (idCard.length == 18) {
            idCard.substring(0, 14) + "****"
        } else {
            idCard
        }
    }

    /**
     * 清除登录状态（退出登录）
     */
    fun clearLoginStatus(context: Context) {
        getPrefs(context).edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .remove(KEY_USER_NAME)
            .remove(KEY_USER_ID_CARD)
            .apply()
    }
}