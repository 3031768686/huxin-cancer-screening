package UI

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication.R
import utils.SimpleAESUtil
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class InitialScreeningActivity : AppCompatActivity() {
    // 基础配置
    private val client = OkHttpClient()
    private val BASE_URL = "http://10.193.192.176:8080/api/initial-screening"
    private val IMAGE_BASE_URL = "http://10.193.192.176:8080"
    private lateinit var sharedPref: SharedPreferences

    // 视图组件
    private lateinit var tvDnaResult: TextView
    private lateinit var tvProteinResult: TextView
    private lateinit var tvCtcResult: TextView
    private lateinit var tvVdResult: TextView
    private lateinit var tvCpsResult: TextView

    private lateinit var dnaTestImage: ImageView
    private lateinit var proteinTestImage: ImageView
    private lateinit var ctcTestImage: ImageView
    private lateinit var vdTestImage: ImageView
    private lateinit var cpsTestImage: ImageView

    // 日志标签
    companion object {
        private const val TAG = "InitialScreeningActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_initial_screening)

        // 初始化
        sharedPref = getSharedPreferences("user_prefs", MODE_PRIVATE)
        initViews()

        // 核心逻辑：加密请求加载数据
        loadInitialScreeningDataEncrypt()

        // 返回按钮
        findViewById<Button>(R.id.btnBackone)?.setOnClickListener { onBackPressed() }
    }

    /**
     * 初始化所有视图组件
     */
    private fun initViews() {
        // 文本组件
        tvDnaResult = findViewById(R.id.tv_dna_result)
        tvProteinResult = findViewById(R.id.tv_protein_result)
        tvCtcResult = findViewById(R.id.tv_ctc_result)
        tvVdResult = findViewById(R.id.tv_vd_result)
        tvCpsResult = findViewById(R.id.tv_cps_result)

        // 图片组件
        dnaTestImage = findViewById(R.id.dna_test_image)
        proteinTestImage = findViewById(R.id.protein_test_image)
        ctcTestImage = findViewById(R.id.ctc_test_image)
        vdTestImage = findViewById(R.id.vd_test_image)
        cpsTestImage = findViewById(R.id.cps_test_image)

        // 设置默认占位图
        setPlaceholderImages()
    }

    /**
     * 核心方法：加密请求+前端预处理清洗Base64字符串
     */
    private fun loadInitialScreeningDataEncrypt() {
        // 1. 获取并校验用户ID（身份证号）
        val userId = getUserId()
        Log.d(TAG, "待加密身份证号：$userId")

        if (userId.isBlank() || userId.length != 18) {
            Toast.makeText(this, "身份证号格式错误", Toast.LENGTH_SHORT).show()
            setDefaultData()
            return
        }

        // 2. 加密身份证号
        val encryptedUserId = try {
            SimpleAESUtil.encrypt(userId)
        } catch (e: Exception) {
            Log.e(TAG, "加密失败：${e.message}")
            Toast.makeText(this, "加密失败：${e.message}", Toast.LENGTH_SHORT).show()
            setDefaultData()
            return
        }
        Log.d(TAG, "加密后的用户ID：$encryptedUserId")

        // 3. 构建请求URL
        val requestUrl = "$BASE_URL/by-pid?encryptedPidUserId=$encryptedUserId"
        Log.d(TAG, "最终请求URL：$requestUrl")

        // 4. 发起网络请求
        val request = Request.Builder().url(requestUrl).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "网络请求失败：${e.message}")
                runOnUiThread {
                    Toast.makeText(this@InitialScreeningActivity, "网络请求失败", Toast.LENGTH_SHORT).show()
                    setDefaultData()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                Log.d(TAG, "接口响应状态码：${response.code}")
                val encryptedResponse = response.body?.string()

                // 成功响应处理
                if (response.isSuccessful && encryptedResponse != null) {
                    try {
                        // ========== 方案一核心：清洗Base64字符串 ==========
                        // 移除所有空白字符（空格、换行、制表符等非法字符）
                        val cleanCipherText = encryptedResponse.replace("\\s+".toRegex(), "")
                        Log.d(TAG, "清洗前加密字符串：[$encryptedResponse]")
                        Log.d(TAG, "清洗后加密字符串：[$cleanCipherText]")

                        // 解密清洗后的字符串
                        val resultJson = SimpleAESUtil.decrypt(cleanCipherText)
                        Log.d(TAG, "解密后的JSON数据：$resultJson")

                        // 解析JSON并更新UI
                        val jsonArray = JSONArray(resultJson)
                        runOnUiThread {
                            if (jsonArray.length() > 0) {
                                updateUIWithData(jsonArray.getJSONObject(0))
                                Toast.makeText(this@InitialScreeningActivity, "数据加载成功", Toast.LENGTH_SHORT).show()
                            } else {
                                setDefaultData()
                                Toast.makeText(this@InitialScreeningActivity, "暂无检测数据", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "解密/解析失败：${e.message}")
                        runOnUiThread {
                            Toast.makeText(this@InitialScreeningActivity, "数据解析失败：${e.message}", Toast.LENGTH_SHORT).show()
                            setDefaultData()
                        }
                    }
                }
                // 错误响应处理
                else {
                    Log.e(TAG, "接口请求失败，状态码：${response.code}")
                    if (encryptedResponse != null) {
                        try {
                            // 错误信息也需清洗后解密
                            val cleanErrorText = encryptedResponse.replace("\\s+".toRegex(), "")
                            val errorMsg = SimpleAESUtil.decrypt(cleanErrorText)
                            Log.e(TAG, "后端返回错误：$errorMsg")
                            runOnUiThread { Toast.makeText(this@InitialScreeningActivity, errorMsg, Toast.LENGTH_LONG).show() }
                        } catch (e: Exception) {
                            Log.e(TAG, "解密错误信息失败：${e.message}")
                        }
                    }
                    runOnUiThread {
                        setDefaultData()
                        Toast.makeText(this@InitialScreeningActivity, "请求失败：${response.code}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    /**
     * 获取用户ID（优先级：Intent → SharedPreferences）
     */
    private fun getUserId(): String {
        // 从Intent获取
        val idCardFromIntent = intent.getStringExtra("ID_CARD") ?: ""
        if (idCardFromIntent.isNotBlank()) return idCardFromIntent

        // 从SharedPreferences获取
        return sharedPref.getString("id_card", "") ?: ""
    }

    /**
     * 更新UI数据
     */
    private fun updateUIWithData(result: JSONObject) {
        // 更新文本结果
        tvDnaResult.text = result.optString("nucleic_acid_result", "暂无数据")
        tvProteinResult.text = result.optString("protein_result", "暂无数据")
        tvCtcResult.text = result.optString("CTC_result", "暂无数据")
        tvVdResult.text = result.optString("vaginal_discharge_result", "暂无数据")
        tvCpsResult.text = result.optString("colposcopy_result", "暂无数据")

        // 加载检测图片
        loadImage(result.optString("nucleic_acid_path", ""), dnaTestImage)
        loadImage(result.optString("protein_path", ""), proteinTestImage)
        loadImage(result.optString("CTC_path", ""), ctcTestImage)
        loadImage(result.optString("vaginal_discharge_path", ""), vdTestImage)
        loadImage(result.optString("colposcopy_path", ""), cpsTestImage)
    }

    /**
     * 从URL加载图片
     */
    private fun loadImage(path: String, imageView: ImageView) {
        if (path.isBlank()) {
            imageView.setImageResource(android.R.drawable.ic_menu_gallery)
            return
        }

        // 构建完整图片URL
        val fullUrl = if (path.startsWith("http")) path else "$IMAGE_BASE_URL/$path"
        val request = Request.Builder().url(fullUrl).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { imageView.setImageResource(android.R.drawable.ic_menu_report_image) }
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    val bitmap = BitmapFactory.decodeStream(response.body?.byteStream())
                    runOnUiThread { imageView.setImageBitmap(bitmap) }
                } else {
                    runOnUiThread { imageView.setImageResource(android.R.drawable.ic_menu_report_image) }
                }
            }
        })
    }

    /**
     * 设置默认占位图
     */
    private fun setPlaceholderImages() {
        dnaTestImage.setImageResource(android.R.drawable.ic_popup_sync)
        proteinTestImage.setImageResource(android.R.drawable.ic_popup_sync)
        ctcTestImage.setImageResource(android.R.drawable.ic_popup_sync)
        vdTestImage.setImageResource(android.R.drawable.ic_popup_sync)
        cpsTestImage.setImageResource(android.R.drawable.ic_popup_sync)
    }

    /**
     * 无数据时设置默认值
     */
    private fun setDefaultData() {
        tvDnaResult.text = "暂无数据"
        tvProteinResult.text = "暂无数据"
        tvCtcResult.text = "暂无数据"
        tvVdResult.text = "暂无数据"
        tvCpsResult.text = "暂无数据"
        setPlaceholderImages()
    }

    /**
     * 返回按钮动画
     */
    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }
}