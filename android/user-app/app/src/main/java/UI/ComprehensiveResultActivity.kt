package UI

import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication.R
import utils.SimpleAESUtil // 导入AES加密工具类
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.google.gson.Gson
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import java.util.Locale

class ComprehensiveResultActivity : AppCompatActivity() {
    // 布局控件
    private lateinit var tvPatientInfo: TextView // 患者信息
    private lateinit var btnBacktwo: Button      // 返回按钮
    private lateinit var healthChart: BarChart   // 指标图表
    private lateinit var tvBreastScore: TextView // 乳腺得分（诊断概览）
    private lateinit var tvCervicalScore: TextView // 宫颈得分（诊断概览）

    // 详细诊断结果控件
    private lateinit var tvMammoResult: TextView     // 乳腺钼靶
    private lateinit var tvUltrasoundResult: TextView // 乳腺超声
    private lateinit var tvMRIResult: TextView        // 乳腺MRI
    private lateinit var tvGynoUltrasoundResult: TextView // 宫颈超声

    // 网络相关（双接口配置）
    private val client = OkHttpClient()
    private val gson = Gson() // 新增Gson用于JSON解析
    // 综合筛查结果接口（获取得分）
    private val COMPREHENSIVE_BASE_URL = "http://10.193.192.176:8080/api/comprehensive-result"
    // 医院检查结果接口（获取详细诊断+检查日期）
    private val HOSPITAL_BASE_URL = "http://10.193.192.176:8080/api/hospital-result"

    private val TAG = "ComprehensiveResultActivity"

    // 登录用户信息
    private var userName = ""      // 姓名
    private var idCardNumber = ""  // 身份证号（关联pidcUserId和pidhUserId）
    // 存储从医院接口读取的检查日期（UTC转本地格式）
    private var checkDateFromApi = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_comprehensive_result)

        // 1. 初始化控件
        initViews()
        // 2. 获取登录用户信息
        getLoggedInUserInfo()
        // 3. 初始化患者信息（默认日期）
        updatePatientInfo()
        // 4. 双接口并行请求（加密传参+解密响应）
        fetchComprehensiveScoreEncrypt() // 加密请求诊断概览得分
        fetchHospitalDetailEncrypt()     // 加密请求详细诊断+检查日期
        // 5. 设置返回按钮事件
        setBackButtonListener()
    }

    /**
     * 初始化所有布局控件（与XML id完全匹配）
     */
    private fun initViews() {
        // 基础控件
        tvPatientInfo = findViewById(R.id.tvPatientInfo)
        btnBacktwo = findViewById(R.id.btnBacktwo)
        healthChart = findViewById(R.id.healthChart)
        tvBreastScore = findViewById(R.id.tvBreastScore)
        tvCervicalScore = findViewById(R.id.tvCervicalScore)

        // 详细诊断结果控件
        tvMammoResult = findViewById(R.id.tvMammoResult)
        tvUltrasoundResult = findViewById(R.id.tvUltrasoundResult)
        tvMRIResult = findViewById(R.id.tvMRIResult)
        tvGynoUltrasoundResult = findViewById(R.id.tvGynoUltrasoundResult)
    }

    /**
     * 获取登录用户信息（Intent传递/本地存储兜底）
     */
    private fun getLoggedInUserInfo() {
        // 从Intent获取（登录页/首页传递）
        intent?.let {
            userName = it.getStringExtra("USER_NAME") ?: ""
            idCardNumber = it.getStringExtra("ID_CARD") ?: ""
        }

        // 本地存储兜底（若Intent未传递）
        if (userName.isEmpty() || idCardNumber.isEmpty()) {
            val prefs: SharedPreferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
            userName = prefs.getString("user_name", "未知用户") ?: "未知用户"
            idCardNumber = prefs.getString("id_card", "") ?: ""
        }

        Log.d(TAG, "用户信息：姓名=$userName，身份证号=$idCardNumber")
    }

    /**
     * 动态更新患者信息（姓名、性别、年龄、检查日期）
     * 检查日期优先级：接口获取日期 > 当前日期
     */
    private fun updatePatientInfo() {
        // 1. 提取性别（身份证号第17位：奇数男，偶数女）
        val gender = if (idCardNumber.length == 18) {
            val genderCode = idCardNumber.substring(16, 17).toIntOrNull() ?: 0
            if (genderCode % 2 == 1) "男" else "女"
        } else {
            "女" // 身份证号无效时默认
        }

        // 2. 提取年龄（身份证号第7-10位为出生年份）
        val age = if (idCardNumber.length == 18) {
            val birthYear = idCardNumber.substring(6, 10).toIntOrNull() ?: 2000
            Calendar.getInstance().get(Calendar.YEAR) - birthYear
        } else {
            30 // 身份证号无效时默认
        }

        // 3. 确定检查日期
        val finalCheckDate = if (checkDateFromApi.isNotEmpty()) {
            checkDateFromApi
        } else {
            SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        }

        // 4. 格式化显示
        val patientInfoText = String.format(
            Locale.CHINA,
            "患者信息：%s  %s  %d岁 \n检查日期：%s",
            userName, gender, age, finalCheckDate
        )
        tvPatientInfo.text = patientInfoText
    }

    /**
     * 核心1：加密请求综合筛查结果接口（获取诊断概览得分）
     * 接口：/api/comprehensive-result/by-pidc
     * 参数：encryptedPidcUserId = 加密后的身份证号
     * 响应：加密后的JSON字符串 → 解密后解析得分
     */
    private fun fetchComprehensiveScoreEncrypt() {
        if (idCardNumber.isEmpty()) {
            Log.e(TAG, "身份证号为空，无法查询得分")
            setDefaultScore()
            return
        }

        // 步骤1：加密身份证号（明文 → 加密字符串）
        val encryptedIdCard = try {
            SimpleAESUtil.encrypt(idCardNumber)
        } catch (e: Exception) {
            Log.e(TAG, "身份证号加密失败：${e.message}")
            runOnUiThread {
                Toast.makeText(this, "加密失败：${e.message}", Toast.LENGTH_SHORT).show()
                setDefaultScore()
            }
            return
        }
        Log.d(TAG, "加密后的身份证号（综合接口）：$encryptedIdCard")

        // 步骤2：构建加密请求URL
        val requestUrl = "$COMPREHENSIVE_BASE_URL/by-pidc?encryptedPidcUserId=$encryptedIdCard"
        Log.d(TAG, "加密得分接口请求URL：$requestUrl")

        val request = Request.Builder()
            .url(requestUrl)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "得分接口请求失败：${e.message}")
                runOnUiThread {
                    Toast.makeText(this@ComprehensiveResultActivity, "诊断概览得分加载失败", Toast.LENGTH_SHORT).show()
                    setDefaultScore()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val encryptedResponse = response.body?.string()
                Log.d(TAG, "得分接口加密响应：状态码=${response.code}，加密数据=$encryptedResponse")

                if (response.isSuccessful && encryptedResponse != null) {
                    try {
                        // 步骤3：解密响应字符串（加密JSON → 明文JSON）
                        val resultJson = SimpleAESUtil.decrypt(encryptedResponse)
                        Log.d(TAG, "解密后的得分JSON：$resultJson")

                        // 步骤4：解析JSON获取得分
                        val jsonArray = JSONArray(resultJson)
                        if (jsonArray.length() > 0) {
                            val resultObj = jsonArray.getJSONObject(0) // 取第一个结果（最新）
                            parseScore(resultObj)
                        } else {
                            // 无得分数据
                            runOnUiThread {
                                Toast.makeText(this@ComprehensiveResultActivity, "暂无综合筛查得分", Toast.LENGTH_SHORT).show()
                                setDefaultScore()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "得分解密/解析失败：${e.message}")
                        runOnUiThread {
                            Toast.makeText(this@ComprehensiveResultActivity, "得分解析失败：${e.message}", Toast.LENGTH_SHORT).show()
                            setDefaultScore()
                        }
                    }
                } else {
                    // 接口请求失败（404/500等）
                    runOnUiThread {
                        Toast.makeText(this@ComprehensiveResultActivity, "得分查询失败，状态码：${response.code}", Toast.LENGTH_SHORT).show()
                        setDefaultScore()
                    }
                }
            }
        })
    }

    /**
     * 解析综合筛查得分，更新诊断概览卡片和图表
     */
    private fun parseScore(resultJson: JSONObject) {
        runOnUiThread {
            // 解析后端字段（与ComprehensiveResult实体类JsonProperty完全一致）
            val breastIndex = resultJson.optInt("Breast_index", 75) // 乳腺指数（默认75）
            val cervicalIndex = resultJson.optInt("Cervical_index", 88) // 宫颈指数（默认88）

            // 1. 更新诊断概览卡片得分
            tvBreastScore.text = "$breastIndex/100"
            tvCervicalScore.text = "$cervicalIndex/100"

            // 2. 更新图表（使用真实得分）
            updateChart(breastIndex.toFloat(), cervicalIndex.toFloat())
        }
    }

    /**
     * 核心2：加密请求医院检查接口（获取详细诊断结果+检查日期）
     * 接口：/api/hospital-result/by-pidh
     * 参数：encryptedPidhUserId = 加密后的身份证号
     * 响应：加密后的JSON字符串 → 解密后解析详细结果
     */
    private fun fetchHospitalDetailEncrypt() {
        if (idCardNumber.isEmpty()) {
            Log.e(TAG, "身份证号为空，无法查询详细结果")
            setDefaultDetail()
            return
        }

        // 步骤1：加密身份证号（明文 → 加密字符串）
        val encryptedIdCard = try {
            SimpleAESUtil.encrypt(idCardNumber)
        } catch (e: Exception) {
            Log.e(TAG, "身份证号加密失败：${e.message}")
            runOnUiThread {
                Toast.makeText(this, "加密失败：${e.message}", Toast.LENGTH_SHORT).show()
                setDefaultDetail()
            }
            return
        }
        Log.d(TAG, "加密后的身份证号（医院接口）：$encryptedIdCard")

        // 步骤2：构建加密请求URL
        val requestUrl = "$HOSPITAL_BASE_URL/by-pidh?encryptedPidhUserId=$encryptedIdCard"
        Log.d(TAG, "加密详细结果接口请求URL：$requestUrl")

        val request = Request.Builder()
            .url(requestUrl)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "详细结果接口请求失败：${e.message}")
                runOnUiThread {
                    setDefaultDetail()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val encryptedResponse = response.body?.string()
                Log.d(TAG, "详细结果接口加密响应：状态码=${response.code}，加密数据=$encryptedResponse")

                if (response.isSuccessful && encryptedResponse != null) {
                    try {
                        // 步骤3：解密响应字符串（加密JSON → 明文JSON）
                        val resultJson = SimpleAESUtil.decrypt(encryptedResponse)
                        Log.d(TAG, "解密后的详细结果JSON：$resultJson")

                        // 步骤4：解析JSON获取详细结果
                        val jsonArray = JSONArray(resultJson)
                        if (jsonArray.length() > 0) {
                            val resultObj = jsonArray.getJSONObject(0)
                            parseDetail(resultObj)
                        } else {
                            runOnUiThread {
                                Toast.makeText(this@ComprehensiveResultActivity, "暂无详细诊断结果", Toast.LENGTH_SHORT).show()
                                setDefaultDetail()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "详细结果解密/解析失败：${e.message}")
                        runOnUiThread {
                            Toast.makeText(this@ComprehensiveResultActivity, "详细结果解析失败：${e.message}", Toast.LENGTH_SHORT).show()
                            setDefaultDetail()
                        }
                    }
                } else {
                    runOnUiThread {
                        setDefaultDetail()
                    }
                }
            }
        })
    }

    /**
     * 解析详细诊断结果+检查日期，填充到对应卡片
     */
    private fun parseDetail(resultJson: JSONObject) {
        runOnUiThread {
            // 1. 解析检查结果字段（与HospitalResult实体类JsonProperty一致）
            val breastUs = resultJson.optString("Breast_US", "乳腺组织回声均匀，未见占位性病变") // 乳腺超声
            val breastMmg = resultJson.optString("Breast_MMG", "BI-RADS 2类：良性发现，未见恶性特征") // 乳腺钼靶
            val breastMri = resultJson.optString("Breast_MRI", "增强扫描未见异常强化灶，乳腺实质信号均匀") // 乳腺MRI
            val cervicalUs = resultJson.optString("Cervical_US", "子宫大小形态正常，宫颈未见异常回声") // 宫颈超声

            // 2. 解析检查日期（hospital_date）：UTC格式转本地日期（yyyy-MM-dd）
            val hospitalDateUtc = resultJson.optString("hospital_date", "")
            checkDateFromApi = formatUtcDate(hospitalDateUtc)

            // 3. 刷新患者信息卡片的检查日期
            updatePatientInfo()

            // 4. 填充详细诊断卡片
            tvUltrasoundResult.text = breastUs
            tvMammoResult.text = breastMmg
            tvMRIResult.text = breastMri
            tvGynoUltrasoundResult.text = cervicalUs
        }
    }

    /**
     * 格式化UTC时间（接口返回的hospital_date）为本地日期格式（yyyy-MM-dd）
     * 后端返回格式：yyyy-MM-dd'T'HH:mm:ss[.SSS]'Z'
     */
    private fun formatUtcDate(utcDateStr: String): String {
        if (utcDateStr.isEmpty()) return ""

        // UTC时间格式化器
        val utcFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.CHINA)
        utcFormat.timeZone = TimeZone.getTimeZone("UTC")

        // 本地日期格式化器（目标格式：yyyy-MM-dd）
        val localFormat = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        localFormat.timeZone = TimeZone.getDefault()

        return try {
            val date = utcFormat.parse(utcDateStr)
            localFormat.format(date ?: Date())
        } catch (e: ParseException) {
            Log.e(TAG, "日期格式化失败：$utcDateStr，错误：${e.message}")
            // 兼容无毫秒的格式（如：2025-11-28T12:00:00Z）
            utcDateStr.split("T")[0] ?: ""
        }
    }

    /**
     * 更新指标图表（使用真实得分）
     */
    private fun updateChart(breastScore: Float, cervicalScore: Float) {
        val chartEntries = listOf(
            BarEntry(0f, breastScore),  // 乳腺指标
            BarEntry(1f, cervicalScore) // 宫颈指标
        )

        val dataSet = BarDataSet(chartEntries, "健康指标得分")
        dataSet.colors = listOf(
            resources.getColor(R.color.pink_light, theme),
            resources.getColor(R.color.green_light, theme)
        )
        dataSet.valueTextColor = resources.getColor(R.color.gray_600, theme)
        dataSet.valueTextSize = 14f

        val barData = BarData(dataSet)
        barData.barWidth = 0.6f

        // X轴配置
        val xAxis = healthChart.xAxis
        xAxis.valueFormatter = IndexAxisValueFormatter(listOf("乳腺指标", "宫颈指标"))
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.setDrawGridLines(false)
        xAxis.textSize = 12f
        xAxis.textColor = resources.getColor(R.color.gray_600, theme)
        xAxis.granularity = 1f
        xAxis.labelCount = 2

        // Y轴配置
        val leftYAxis = healthChart.axisLeft
        leftYAxis.axisMinimum = 0f
        leftYAxis.axisMaximum = 100f
        leftYAxis.setDrawGridLines(true)
        leftYAxis.granularity = 20f
        healthChart.axisRight.isEnabled = false

        // 图表样式
        healthChart.data = barData
        healthChart.legend.isEnabled = false
        healthChart.description.isEnabled = false
        healthChart.setFitBars(true)
        healthChart.animateY(800)
        healthChart.invalidate() // 刷新图表
    }

    /**
     * 得分默认值（接口请求失败/无数据时）
     */
    private fun setDefaultScore() {
        runOnUiThread {
            tvBreastScore.text = "75/100"
            tvCervicalScore.text = "88/100"
            updateChart(75f, 88f)
        }
    }

    /**
     * 详细结果+检查日期默认值（接口请求失败/无数据时）
     */
    private fun setDefaultDetail() {
        runOnUiThread {
            // 默认检查日期：当前日期
            checkDateFromApi = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
            // 刷新患者信息卡片
            updatePatientInfo()

            // 填充默认详细结果
            tvUltrasoundResult.text = "乳腺组织回声均匀，未见占位性病变，血流正常。"
            tvMammoResult.text = "BI-RADS 2类：良性发现，未见恶性特征。"
            tvMRIResult.text = "增强扫描未见异常强化灶，乳腺实质信号均匀。"
            tvGynoUltrasoundResult.text = "子宫大小形态正常，内膜厚度均匀，宫颈未见异常回声。"
        }
    }

    /**
     * 返回首页按钮事件
     */
    private fun setBackButtonListener() {
        btnBacktwo.setOnClickListener {
            finish()
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        }
    }

    /**
     * 系统返回键动画
     */
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }
}