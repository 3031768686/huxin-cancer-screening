package UI

import utils.SimpleAESUtil
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication.R
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import map.LoginRequest
import network.EncryptionHelper
import network.RetrofitClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class LoginRegisterActivity : AppCompatActivity() {

    private val TAG = "LoginRegisterActivity"

    // UI控件
    private val tilName: TextInputLayout by lazy { findViewById(R.id.tilName) }
    private val tilIdCard: TextInputLayout by lazy { findViewById(R.id.tilIdCard) }
    private val tilPhone: TextInputLayout by lazy { findViewById(R.id.tilPhone) }
    private val etName: TextInputEditText by lazy { findViewById(R.id.etName) }
    private val etIdCard: TextInputEditText by lazy { findViewById(R.id.etIdCard) }
    private val etPhone: TextInputEditText by lazy { findViewById(R.id.etPhone) }
    private val btnSubmit: Button by lazy { findViewById(R.id.btnSubmit) }
    private val btnBack: Button by lazy { findViewById(R.id.btnBack) }

    // Retrofit服务
    private val apiService by lazy { RetrofitClient.apiService }
    private val gson by lazy { Gson() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login_register)
        setButtonListeners()
    }

    /**
     * 设置按钮点击事件
     */
    private fun setButtonListeners() {
        // 返回按钮
        btnBack.setOnClickListener {
            finish()
        }

        // 提交按钮
        btnSubmit.setOnClickListener {
            // 1. 检查网络
            if (!isNetworkAvailable()) {
                showToast("网络不可用，请检查网络连接后重试")
                return@setOnClickListener
            }

            // 2. 获取输入内容
            val name = etName.text.toString().trim()
            val idCard = etIdCard.text.toString().trim()
            val phone = etPhone.text.toString().trim()

            Log.d(TAG, "用户输入 - 姓名: $name, 身份证: $idCard, 手机号: $phone")

            // 3. 验证输入
            if (!validateInput(name, idCard, phone)) {
                return@setOnClickListener
            }

            // 4. 构建请求对象
            val loginRequest = LoginRequest(
                userName = name,
                idCard = idCard,
                userPhone = phone
            )

            // 5. 发送加密请求
            sendEncryptedLoginRequest(loginRequest, name, idCard)
        }
    }

    /**
     * 发送加密登录请求
     */
    private fun sendEncryptedLoginRequest(loginRequest: LoginRequest, userName: String, idCard: String) {
        try {
            // 1. 加密请求参数（使用封装的加密工具）
            val encryptedRequest = EncryptionHelper.encryptLoginRequest(loginRequest)

            // 检查加密数据是否为空
            if (encryptedRequest.encryptedData.isBlank()) {
                showToast("加密数据为空，请检查加密密钥是否正确")
                return
            }

            Log.d(TAG, "📤 加密后的请求参数（前50位）: ${encryptedRequest.encryptedData.take(50)}...")

            // 2. 发送网络请求
            apiService.userLogin(encryptedRequest).enqueue(object : Callback<String> {
                /**
                 * 响应成功（无论状态码是否200）
                 */
                override fun onResponse(call: Call<String>, response: Response<String>) {
                    Log.d(TAG, "📥 响应码: ${response.code()}")

                    if (response.isSuccessful) {
                        // 响应体非空处理
                        val encryptedResponse = response.body()
                        if (encryptedResponse != null && encryptedResponse.isNotBlank()) {
                            handleSuccessfulResponse(encryptedResponse, userName, idCard)
                        } else {
                            Log.e(TAG, "服务器返回空响应体")
                            showToast("服务器返回空数据")
                        }
                    } else {
                        // 处理错误响应（4xx/5xx）
                        val errorBody = response.errorBody()?.string()
                        Log.e(TAG, "错误响应码: ${response.code()}, 错误体: $errorBody")
                        handleErrorResponse(response.code(), errorBody)
                    }
                }

                /**
                 * 请求失败（真正的网络问题）
                 */
                override fun onFailure(call: Call<String>, t: Throwable) {
                    Log.e(TAG, "❌ 网络请求失败", t)
                    // 区分不同网络异常类型，精准提示
                    val errorMsg = when (t) {
                        is java.net.ConnectException -> "无法连接到服务器，请检查后端服务是否启动"
                        is java.net.SocketTimeoutException -> "请求超时，请稍后重试"
                        is java.net.UnknownHostException -> "无法解析服务器地址，请检查网络或地址配置"
                        else -> "网络连接失败：${t.message ?: "未知错误"}"
                    }
                    showToast(errorMsg)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "❌ 加密请求过程失败", e)
            showToast("数据加密失败: ${e.message ?: "密钥或算法不匹配"}")
        }
    }

    /**
     * 处理成功响应（200 OK）
     */
    private fun handleSuccessfulResponse(encryptedResponse: String, userName: String, idCard: String) {
        try {
            Log.d(TAG, "📥 收到加密响应（前50位）: ${encryptedResponse.take(50)}...")

            // 1. 优先尝试解密为Map（主方法）
            var responseMap = EncryptionHelper.decryptToMap(encryptedResponse)

            // 2. 主方法失败则尝试备用方法
            if (responseMap == null) {
                Log.w(TAG, "主解密方法失败，尝试备用方法")
                responseMap = EncryptionHelper.decryptToMapAlternative(encryptedResponse)
            }

            // 3. 解密仍失败则提示
            if (responseMap == null) {
                showToast("响应解密失败，请检查密钥/算法是否与后端一致")
                return
            }

            // 4. 解析响应字段
            val code = (responseMap["code"] as? Number)?.toInt() ?: 500
            val message = responseMap["message"] as? String ?: "未知错误"

            Log.d(TAG, "📊 响应解析 - code: $code, message: $message")

            // 5. 根据状态码处理业务逻辑
            when (code) {
                200 -> {
                    showToast("登录成功！欢迎你，$userName")
                    // 返回结果到上一个页面
                    val resultIntent = Intent().apply {
                        putExtra("USER_NAME", userName)
                        putExtra("ID_CARD", idCard)
                        // 可选：提取更多用户数据
                        val dataMap = responseMap["data"] as? Map<String, Any>
                        dataMap?.let {
                            putExtra("USER_PHONE", it["userPhone"] as? String)
                            putExtra("USER_ID", it["userId"] as? String)
                        }
                    }
                    setResult(RESULT_OK, resultIntent)
                    finish()
                }
                401 -> {
                    showToast("登录失败：$message")
                }
                500 -> {
                    showToast("服务器错误：$message")
                }
                else -> {
                    showToast("请求失败：$message")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 响应处理失败", e)
            // 精准提示异常类型
            val errorMsg = when (e) {
                is RuntimeException -> if (e.message?.contains("AES解密") == true) {
                    "解密失败：密钥/算法与后端不一致"
                } else {
                    "响应解析失败：${e.message}"
                }
                else -> "响应处理失败：${e.message}"
            }
            showToast(errorMsg)
        }
    }

    /**
     * 处理错误响应（非200状态码）
     */
    private fun handleErrorResponse(errorCode: Int, errorBody: String?) {
        // 默认错误提示
        val defaultMessage = when (errorCode) {
            400 -> "请求参数错误，请检查输入格式"
            401 -> "登录失败：姓名、手机号或身份证号不匹配"
            404 -> "接口不存在，请检查后端地址配置"
            500 -> "服务器内部错误，请联系管理员"
            else -> "请求失败，错误码：$errorCode"
        }

        // 尝试解密错误响应（后端可能加密了错误信息）
        if (errorBody != null && errorBody.isNotBlank()) {
            try {
                val decryptedError = SimpleAESUtil.decrypt(errorBody)
                Log.e(TAG, "🔓 解密后的错误信息: $decryptedError")
                showToast(decryptedError)
                return
            } catch (e: Exception) {
                Log.e(TAG, "❌ 错误响应解密失败（非加密格式）", e)
            }
        }

        // 解密失败则显示默认提示
        showToast(defaultMessage)
    }

    /**
     * 检查网络是否可用
     */
    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            // 支持WIFI/蜂窝网络/以太网
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo
            networkInfo != null && networkInfo.isConnected
        }
    }

    /**
     * 验证输入参数
     */
    private fun validateInput(name: String, idCard: String, phone: String): Boolean {
        var isValid = true

        // 姓名验证
        when {
            name.isEmpty() -> {
                tilName.error = "姓名不能为空"
                isValid = false
            }
            name.length < 2 -> {
                tilName.error = "姓名至少2个字符"
                isValid = false
            }
            else -> tilName.error = null
        }

        // 身份证验证
        when {
            idCard.isEmpty() -> {
                tilIdCard.error = "身份证号不能为空"
                isValid = false
            }
            idCard.length != 18 -> {
                tilIdCard.error = "请输入18位有效身份证号"
                isValid = false
            }
            else -> tilIdCard.error = null
        }

        // 手机号验证（增加正则）
        when {
            phone.isEmpty() -> {
                tilPhone.error = "手机号不能为空"
                isValid = false
            }
            phone.length != 11 -> {
                tilPhone.error = "请输入11位有效手机号"
                isValid = false
            }
            !phone.matches(Regex("^1[3-9]\\d{9}$")) -> {
                tilPhone.error = "手机号格式不正确"
                isValid = false
            }
            else -> tilPhone.error = null
        }

        return isValid
    }

    /**
     * 显示Toast（确保在主线程）
     */
    private fun showToast(message: String) {
        runOnUiThread {
            Toast.makeText(this@LoginRegisterActivity, message, Toast.LENGTH_SHORT).show()
        }
    }
}