package com.example.myapplication

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import timber.log.Timber

class MyApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 安全初始化Timber日志
        initTimberLogging()

        // 设置全局异常处理器
        setupGlobalExceptionHandler()
    }

    private fun initTimberLogging() {
        try {
            // 使用完全限定的BuildConfig类名
            val buildConfigClass = Class.forName("${applicationContext.packageName}.BuildConfig")
            val debugField = buildConfigClass.getField("DEBUG")
            val isDebug = debugField.getBoolean(null)

            if (isDebug) {
                Timber.plant(Timber.DebugTree())
            }
        } catch (e: Exception) {
            // 如果无法获取BuildConfig，默认不初始化Timber
            Timber.e("Failed to initialize Timber: ${e.message}")
        }
    }

    private fun setupGlobalExceptionHandler() {
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try {
                logCrash(throwable)
                showUserFriendlyMessage()

                // 延迟退出以确保Toast能显示
                Handler(Looper.getMainLooper()).postDelayed({
                    exitProcess()
                }, 2000)
            } catch (e: Exception) {
                // 防止异常处理器自身崩溃
                android.util.Log.e("MyApplication", "Error in exception handler", e)
                exitProcess()
            }
        }
    }

    private fun logCrash(throwable: Throwable) {
        try {
            Timber.e("""
                ======== CRASH REPORT ========
                ${throwable.stackTraceToString()}
                ==============================
            """.trimIndent())
        } catch (e: Exception) {
            // 备用日志方式
            android.util.Log.e("MyApplication", "CRASH: ${throwable.stackTraceToString()}")
        }
    }

    private fun showUserFriendlyMessage() {
        try {
            Toast.makeText(
                applicationContext,  // 使用applicationContext避免内存泄漏
                "抱歉，应用遇到问题即将关闭",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            android.util.Log.e("MyApplication", "Failed to show error toast", e)
        }
    }

    private fun exitProcess() {
        try {
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(1)
        } catch (e: Exception) {
            // 最终保底退出方式
            Runtime.getRuntime().exit(1)
        }
    }
}
