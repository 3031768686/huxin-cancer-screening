package UI

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.example.myapplication.R

class UserInfoActivity : ComponentActivity() {
    private lateinit var tvUserName: TextView    // 姓名显示文本
    private lateinit var tvIdCard: TextView      // 身份证号显示文本（脱敏）
    private lateinit var btnLogout: Button       // 退出登录按钮
    private lateinit var btnBackToHome: Button   // 返回首页按钮

    private var userName = ""      // 接收的姓名
    private var idCardNumber = ""  // 接收的身份证号

    // 日志标签
    companion object {
        private const val TAG = "UserInfoActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_user_info)

        // 1. 获取从首页传递的用户信息
        getIntentData()
        // 2. 初始化控件并设置点击事件
        initViews()
        // 3. 显示用户信息（身份证号脱敏处理）
        updateUserInfoDisplay()
    }

    /**
     * 获取首页传递的姓名和身份证号
     */
    private fun getIntentData() {
        userName = intent.getStringExtra("USER_NAME") ?: "未获取"
        idCardNumber = intent.getStringExtra("ID_CARD") ?: "未获取"
        Log.d(TAG, "接收到的用户信息 - 姓名: $userName, 身份证: $idCardNumber")
    }

    /**
     * 初始化所有控件及点击事件
     */
    private fun initViews() {
        // 绑定布局控件
        tvUserName = findViewById(R.id.tvUserName)
        tvIdCard = findViewById(R.id.tvIdCard)
        btnLogout = findViewById(R.id.btnLogout)
        btnBackToHome = findViewById(R.id.btnBackToHome)

        // 1. 退出登录按钮：返回"退出成功"结果给首页
        btnLogout.setOnClickListener {
            Log.d(TAG, "退出登录按钮点击")
            val resultIntent = Intent()
            resultIntent.putExtra("LOGOUT", true) // 携带退出登录标记
            setResult(RESULT_OK, resultIntent)    // 设置返回结果为"成功"
            Toast.makeText(this, "已退出登录", Toast.LENGTH_SHORT).show()
            finish() // 关闭当前页面，返回首页
        }

        // 2. 返回首页按钮：仅关闭当前页面，不改变登录状态
        btnBackToHome.setOnClickListener {
            Log.d(TAG, "返回首页按钮点击")
            finish()
        }
    }

    /**
     * 显示用户信息（身份证号脱敏：中间8位用*代替，保护隐私）
     */
    private fun updateUserInfoDisplay() {
        tvUserName.text = "姓名: $userName"
        // 18位身份证号脱敏（非18位直接显示原内容，避免异常）
        val maskedIdCard = if (idCardNumber.length == 18) {
            idCardNumber.substring(0, 6) + "********" + idCardNumber.substring(14)
        } else {
            idCardNumber
        }
        tvIdCard.text = "身份证号: $maskedIdCard"

        Log.d(TAG, "显示用户信息 - 姓名: $userName, 脱敏身份证: $maskedIdCard")
    }
}