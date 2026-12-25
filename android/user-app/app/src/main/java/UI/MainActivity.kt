package UI

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Button
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.myapplication.R

class MainActivity : ComponentActivity() {
    private lateinit var loginRegisterButton: Button
    private var isLoggedIn = false
    private var userName = ""
    private var idCardNumber = ""

    // 用于存储登录状态的 SharedPreferences
    private lateinit var sharedPrefs: SharedPreferences

    // 日志标签
    companion object {
        private const val TAG = "MainActivity"
    }

    // 1. 注册一个用于接收【登录结果】的 Contract
    private val loginResultLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Log.d(TAG, "收到登录结果，resultCode: ${result.resultCode}")

        if (result.resultCode == RESULT_OK) {
            val data: Intent? = result.data
            data?.let {
                userName = it.getStringExtra("USER_NAME") ?: ""
                idCardNumber = it.getStringExtra("ID_CARD") ?: ""

                Log.d(TAG, "登录成功 - 姓名: $userName, 身份证: $idCardNumber")

                isLoggedIn = true
                saveLoginStatus() // 保存登录状态
                updateLoginButtonState() // 更新UI

                // 显示登录成功提示
                if (userName.isNotEmpty()) {
                    android.widget.Toast.makeText(this, "欢迎回来，$userName！", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Log.d(TAG, "登录取消或失败")
        }
    }

    // 2. 注册一个用于接收【用户信息页结果】的 Contract (例如：退出登录)
    private val userInfoResultLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Log.d(TAG, "收到用户信息页结果，resultCode: ${result.resultCode}")

        if (result.resultCode == RESULT_OK) {
            val data: Intent? = result.data
            data?.let {
                val isLogout = it.getBooleanExtra("LOGOUT", false)
                if (isLogout) {
                    // 执行退出登录操作
                    Log.d(TAG, "执行退出登录操作")
                    isLoggedIn = false
                    userName = ""
                    idCardNumber = ""
                    saveLoginStatus() // 保存退出状态
                    updateLoginButtonState() // 更新UI

                    android.widget.Toast.makeText(this, "已退出登录", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        sharedPrefs = getSharedPreferences("app_prefs", MODE_PRIVATE)

        initButtons()
        loadLoginStatus() // 初始化时加载本地保存的登录状态
    }

    /**
     * 初始化所有功能按钮及点击事件
     */
    private fun initButtons() {
        // 初筛结果按钮
        findViewById<Button>(R.id.btnInitialScreening)?.setOnClickListener {
            if (checkLoginAndProceed()) {
                startInitialScreeningActivity()
            }
        }

        findViewById<Button>(R.id.btnComprehensiveResult)?.setOnClickListener {
            if (checkLoginAndProceed()) {
                val intent = Intent(this, ComprehensiveResultActivity::class.java)
                putUserInfoToIntent(intent)
                startActivity(intent)
            }
        }

        findViewById<Button>(R.id.btnHealthAdvice)?.setOnClickListener {
            if (checkLoginAndProceed()) {
                val intent = Intent(this, HealthAdviceActivity::class.java)
                putUserInfoToIntent(intent)
                startActivity(intent)
            }
        }

        // 登录/已登录按钮
        loginRegisterButton = findViewById(R.id.btnLoginRegister)
        loginRegisterButton.setOnClickListener {
            if (!isLoggedIn) {
                // 未登录：跳登录页
                Log.d(TAG, "跳转到登录页面")
                val intent = Intent(this, LoginRegisterActivity::class.java)
                loginResultLauncher.launch(intent) // 使用新的 Launcher
            } else {
                // 已登录：跳用户信息页
                Log.d(TAG, "跳转到用户信息页面，当前用户: $userName")
                val intent = Intent(this, UserInfoActivity::class.java).apply {
                    putExtra("USER_NAME", userName)
                    putExtra("ID_CARD", idCardNumber)
                }
                userInfoResultLauncher.launch(intent) // 使用新的 Launcher
            }
        }

        // 初始化按钮状态
        updateLoginButtonState()
    }

    /**
     * 启动初筛结果页面
     */
    private fun startInitialScreeningActivity() {
        Log.d(TAG, "启动初筛页面，当前身份证号: $idCardNumber")

        val intent = Intent(this, InitialScreeningActivity::class.java)

        // 传递身份证号（明文，由目标页面自行加密传输）
        intent.putExtra("ID_CARD", idCardNumber)
        intent.putExtra("USER_NAME", userName)

        // 调试：打印传递的参数
        Log.d(TAG, "传递给初筛页面的参数: ID_CARD=$idCardNumber, USER_NAME=$userName")

        startActivity(intent)
    }

    /**
     * 检查是否登录，如果未登录则给出提示。
     * @return true if logged in, false otherwise.
     */
    private fun checkLoginAndProceed(): Boolean {
        if (!isLoggedIn) {
            android.widget.Toast.makeText(this, "请先登录", android.widget.Toast.LENGTH_SHORT).show()
            val intent = Intent(this, LoginRegisterActivity::class.java)
            loginResultLauncher.launch(intent)
            return false
        }
        return true
    }

    /**
     * 向 Intent 中添加用户信息
     */
    private fun putUserInfoToIntent(intent: Intent) {
        intent.putExtra("USER_NAME", userName)
        intent.putExtra("ID_CARD", idCardNumber) // 本地传递明文，目标页面加密传输
    }

    /**
     * 更新登录按钮文本状态
     */
    private fun updateLoginButtonState() {
        val buttonText = if (isLoggedIn && userName.isNotEmpty()) {
            "已登录"
        } else if (isLoggedIn) {
            "已登录"
        } else {
            "登录"
        }
        loginRegisterButton.text = buttonText
        Log.d(TAG, "更新按钮状态: $buttonText, 登录状态: $isLoggedIn")
    }

    /**
     * 保存登录状态到本地
     */
    private fun saveLoginStatus() {
        sharedPrefs.edit()
            .putBoolean("is_logged_in", isLoggedIn)
            .putString("user_name", userName)
            .putString("id_card", idCardNumber) // 本地存储明文（仅网络传输加密）
            .apply()
        Log.d(TAG, "保存登录状态: isLoggedIn=$isLoggedIn, userName=$userName, idCard=$idCardNumber")
    }

    /**
     * 从本地加载登录状态
     */
    private fun loadLoginStatus() {
        isLoggedIn = sharedPrefs.getBoolean("is_logged_in", false)
        userName = sharedPrefs.getString("user_name", "") ?: ""
        idCardNumber = sharedPrefs.getString("id_card", "") ?: ""
        Log.d(TAG, "加载登录状态: isLoggedIn=$isLoggedIn, userName=$userName, idCard=$idCardNumber")
        updateLoginButtonState()
    }
}