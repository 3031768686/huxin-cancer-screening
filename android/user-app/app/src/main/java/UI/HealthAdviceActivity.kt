package UI

import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication.R
import utils.SimpleAESUtil // 导入正确路径的AES加密工具
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class HealthAdviceActivity : AppCompatActivity() {
    // 布局控件（与XML id完全匹配）
    private lateinit var btnBackthree: Button
    private lateinit var tvBreastStatus: TextView // 乳腺癌筛查结果
    private lateinit var tvCervicalStatus: TextView // 宫颈癌筛查结果

    // 网络相关配置
    private val client = OkHttpClient()
    // 综合筛查结果接口（获取诊断结果，与后端Controller路径一致）
    private val COMPREHENSIVE_BASE_URL = "http://10.193.192.176:8080/api/comprehensive-result"
    private val TAG = "HealthAdviceActivity"

    // 登录用户信息
    private var idCardNumber = "" // 身份证号（关联后端pidcUserId参数）

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_health_advice)

        // 1. 初始化控件
        initViews()
        // 2. 获取登录用户身份证号（Intent传递/本地存储兜底）
        getLoggedInUserInfo()
        // 3. 加密请求综合筛查接口，获取诊断结果
        fetchComprehensiveResultEncrypt() // 替换为加密请求方法
        // 4. 设置返回按钮事件
        setBackButtonListener()
    }

    /**
     * 初始化所有布局控件
     */
    private fun initViews() {
        btnBackthree = findViewById(R.id.btnBackthree)
        tvBreastStatus = findViewById(R.id.tvBreastStatus) // 乳腺癌结果显示控件
        tvCervicalStatus = findViewById(R.id.tvCervicalStatus) // 宫颈癌结果显示控件
    }

    /**
     * 获取登录用户身份证号（与综合结果页逻辑一致，保证统一性）
     */
    private fun getLoggedInUserInfo() {
        // 1. 从Intent获取（从综合结果页/登录页传递）
        intent?.let {
            idCardNumber = it.getStringExtra("ID_CARD") ?: ""
        }

        // 2. 本地存储兜底（防止Intent未传递）
        if (idCardNumber.isEmpty()) {
            val prefs: SharedPreferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
            idCardNumber = prefs.getString("id_card", "") ?: ""
        }

        Log.d(TAG, "当前用户身份证号：$idCardNumber")
    }

    /**
     * 核心：加密请求综合筛查接口，获取诊断结果（替换原有明文请求）
     * 接口：/api/comprehensive-result/by-pidc
     * 参数：encryptedPidcUserId = 加密后的身份证号
     * 响应：加密后的JSON字符串 → 解密后解析结果
     */
    private fun fetchComprehensiveResultEncrypt() {
        if (idCardNumber.isEmpty()) {
            Log.e(TAG, "身份证号为空，无法查询诊断结果")
            Toast.makeText(this, "用户信息异常，无法获取诊断结果", Toast.LENGTH_SHORT).show()
            setDefaultResult() // 显示默认结果
            return
        }

        // 步骤1：加密身份证号（明文 → 加密字符串）
        val encryptedIdCard = try {
            SimpleAESUtil.encrypt(idCardNumber)
        } catch (e: Exception) {
            Log.e(TAG, "身份证号加密失败：${e.message}")
            runOnUiThread {
                Toast.makeText(this, "加密失败：${e.message}", Toast.LENGTH_SHORT).show()
                setDefaultResult()
            }
            return
        }
        Log.d(TAG, "加密后的身份证号：$encryptedIdCard")

        // 步骤2：构建加密请求URL（参数名改为encryptedPidcUserId）
        val requestUrl = "$COMPREHENSIVE_BASE_URL/by-pidc?encryptedPidcUserId=$encryptedIdCard"
        Log.d(TAG, "加密诊断结果接口请求URL：$requestUrl")

        // 构建GET请求
        val request = Request.Builder()
            .url(requestUrl)
            .build()

        // 异步请求（避免阻塞UI）
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // 请求失败（网络异常、服务器不可达等）
                Log.e(TAG, "诊断结果接口请求失败：${e.message}")
                runOnUiThread {
                    Toast.makeText(this@HealthAdviceActivity, "诊断结果加载失败", Toast.LENGTH_SHORT).show()
                    setDefaultResult() // 显示默认结果
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val encryptedResponse = response.body?.string()
                Log.d(TAG, "诊断结果接口加密响应：状态码=${response.code}，加密数据=$encryptedResponse")

                if (response.isSuccessful && encryptedResponse != null) {
                    try {
                        // 步骤3：解密响应字符串（加密JSON → 明文JSON）
                        val resultJsonStr = SimpleAESUtil.decrypt(encryptedResponse)
                        Log.d(TAG, "解密后的诊断结果JSON：$resultJsonStr")

                        // 步骤4：解析接口返回的JSON数组
                        val jsonArray = JSONArray(resultJsonStr)
                        if (jsonArray.length() > 0) {
                            val resultJson = jsonArray.getJSONObject(0) // 取第一个结果（最新诊断）
                            parseResult(resultJson) // 解析并更新UI
                        } else {
                            // 无诊断数据
                            runOnUiThread {
                                Toast.makeText(this@HealthAdviceActivity, "暂无相关诊断结果", Toast.LENGTH_SHORT).show()
                                setDefaultResult()
                            }
                        }
                    } catch (e: Exception) {
                        // 解密/解析失败
                        Log.e(TAG, "诊断结果解密/解析失败：${e.message}")
                        runOnUiThread {
                            Toast.makeText(this@HealthAdviceActivity, "结果解析失败：${e.message}", Toast.LENGTH_SHORT).show()
                            setDefaultResult()
                        }
                    }
                } else {
                    // 接口请求失败（404/500等）
                    runOnUiThread {
                        Toast.makeText(this@HealthAdviceActivity, "诊断结果查询失败，状态码：${response.code}", Toast.LENGTH_SHORT).show()
                        setDefaultResult()
                    }
                }
            }
        })
    }

    /**
     * 解析接口返回的诊断结果，更新UI（逻辑完全保留）
     */
    private fun parseResult(resultJson: JSONObject) {
        runOnUiThread {
            // 解析后端字段（与ComprehensiveResult实体类@JsonProperty完全一致）
            val breastResult = resultJson.optString("Breast_screening_result", "低风险")
            val cervicalResult = resultJson.optString("Cervical_screening_result", "未见异常")

            // 更新诊断结果显示
            tvBreastStatus.text = breastResult
            tvCervicalStatus.text = cervicalResult

            // 根据结果动态设置文字颜色（优化用户体验）
            setResultTextColor(breastResult, tvBreastStatus)
            setResultTextColor(cervicalResult, tvCervicalStatus)
        }
    }

    /**
     * 根据诊断结果动态设置文字颜色（逻辑完全保留）
     * 风险/异常结果：红色；正常结果：绿色
     */
    private fun setResultTextColor(result: String, textView: TextView) {
        val highRiskKeywords = listOf("高风险", "异常", "阳性", "可疑")
        val mediumRiskKeywords = listOf("中风险", "不确定", "待复查")

        when {
            highRiskKeywords.any { result.contains(it, ignoreCase = true) } -> {
                textView.setTextColor(resources.getColor(R.color.red, theme)) // 高风险→红色
            }
            mediumRiskKeywords.any { result.contains(it, ignoreCase = true) } -> {
                textView.setTextColor(resources.getColor(R.color.orange, theme)) // 中风险→橙色
            }
            else -> {
                textView.setTextColor(resources.getColor(R.color.green, theme)) // 正常→绿色
            }
        }
    }

    /**
     * 设置默认诊断结果（接口请求失败/无数据时）
     */
    private fun setDefaultResult() {
        tvBreastStatus.text = "低风险"
        tvCervicalStatus.text = "未见异常"
        tvBreastStatus.setTextColor(resources.getColor(R.color.green, theme))
        tvCervicalStatus.setTextColor(resources.getColor(R.color.green, theme))
    }

    /**
     * 返回按钮事件（保持与其他页面一致的逻辑）
     */
    private fun setBackButtonListener() {
        btnBackthree.setOnClickListener {
            onBackPressed()
        }
    }

    /**
     * 系统返回键动画（统一页面切换效果）
     */
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }
}