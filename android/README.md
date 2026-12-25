# android —— Android 客户端

本目录包含项目的两个 Android 工程（Kotlin）：

| 目录 | 说明 | 包名 | 技术栈 |
|---|---|---|---|
| `doctor-app/` | **医生端 App**：连接检测设备、四模块仪器控制、实时预览、医学影像 AI 分析、病历 | `com.geeksville.mesh` | Kotlin、MVVM、StateFlow/Channel、Coroutines、Socket、WebView、Retrofit/OkHttp |
| `user-app/` | **用户端 App**：登录注册、初筛结果、综合结果、健康建议 | `com.example.myapplication` | Kotlin、Android SDK 35（minSdk 24）、Retrofit + Gson + Scalars、OkHttp、MPAndroidChart |

> 说明：E 盘中的 `终端/` 是 Bootstrap 5 的 Web 数据终端原型，已放在仓库根目录 [`../web/`](../web/README.md)，不是 Android 工程。

---

## 一、医生端 App（`doctor-app/`）

基于开源项目 [Meshtastic-Android](https://github.com/meshtastic/Meshtastic-Android)（Kotlin）二次开发，保留其 MVVM、Coroutines/Flow、ViewBinding、BLE 扫描等工程骨架，替换为医疗检测业务。**该工程沿用上游 GPL-3.0 许可证，见 `doctor-app/LICENSE`。**

### 主要功能模块

| 模块 | 文件（`app/src/main/java/com/geeksville/mesh/`） | 说明 |
|---|---|---|
| 设备连接 | `ui/WifiFragment.kt`、`ui/WifiConnectionManager.kt` | 通过 WiFi 与 RK3576 建立 TCP 长连接（`:8888`），`StateFlow` 管理连接状态，`Channel` 缓冲消息防止图片/结果丢失 |
| 共享相机状态 | `ui/WifiConnectionManager.kt` | `CameraOwner`（PCR / PROTEIN / CTC / VAGINAL）协调 USB 相机组与工业相机组归属，与板端互斥逻辑对应 |
| 仪器控制 | `ui/InstrumentControlFragment.kt`、`InstrumentPagerAdapter.kt`、`PcrControl*`、`ProteinControl*`、`CtcControl*`、`VaginalControl*` | 四个页签分别控制核酸/蛋白/液体活检/阴道分泌物：加热、泵开关、拍照分析、录像分析、结果解析、拍照保存到图库 |
| 实时预览 | `PcrControlFragment.kt`、`ProteinControlFragment.kt`、`CtcControlFragment.kt`、`VaginalControlFragment.kt` | WebView 加载板端 MJPEG 流：USB 相机 `:8001/stream.mjpg`，工业相机 `:8000/stream.mjpg` |
| 医学影像分析 | `ui/MedicalImageFragment.kt`、`network/ApiClient.kt`、`QwenApiService.kt`、`QwenDataModels.kt` | 选择本地图片 → 压缩为 Base64 Data URL → 调用 DashScope `qwen-vl-max`，按“初步诊断 / 影像表现 / 诊断建议”结构化输出 |
| 诊断 / 病历 | `ui/DiagnosisFragment.kt`、`ui/MedicalRecordFragment.kt`、`ui/MainActivity.kt` | 辅助诊断、病历页（部分为界面原型） |
| 设备扫描 | `ui/BluetoothFragment.kt`、`DeviceScanAdapter.kt`、`DiscoveredDevice.kt` | 继承自上游框架的蓝牙扫描界面 |

### 连接配置位置（编译前按实际环境修改）

| 配置 | 文件 | 当前值 |
|---|---|---|
| 板端 IP（TCP 控制通道） | `ui/WifiFragment.kt` 的 `RASPBERRY_PI_IP` | `10.55.235.210` |
| TCP 控制端口 | `ui/WifiFragment.kt` 的 `RASPBERRY_PI_PORT` | `8888` |
| 工业相机 MJPEG 地址 | `ui/CtcControlFragment.kt`、`ui/VaginalControlFragment.kt` 的 `SERVER_IP` / `STREAM_URL` | `http://<板IP>:8000/stream.mjpg` |
| USB 相机 MJPEG 地址 | `ui/PcrControlFragment.kt`、`ui/ProteinControlFragment.kt` | `http://<板IP>:8001/stream.mjpg` |
| DashScope API Key | `ui/MedicalImageFragment.kt` 的 `apiKey` | **已脱敏为 `YOUR_DASHSCOPE_API_KEY`，请填入自己的 Key；生产环境应改为服务端下发短期 Token** |

### 构建说明

- 需要 Android Studio / Gradle（工程自带 `gradlew`），JDK 17。
- `google-services.json` 已从仓库移除（含 Firebase 配置）；只有 `google` flavor 且启用 Crashlytics 时才需要，自用编译可改 `useCrashlytics` 或自备该文件。
- `local.properties` 不入库，请由 Android Studio 自动生成（配置本机 SDK 路径）。
- 详细协议见 [`../docs/开发板技术文档.md`](../docs/开发板技术文档.md) 第 3 节。

---

## 二、用户端 App（`user-app/`）

### 页面与功能

| 页面 | 文件（`app/src/main/java/UI/`） | 说明 |
|---|---|---|
| 登录 / 注册 | `LoginRegisterActivity.kt` | 身份证号 + 姓名 + 手机号登录，AES 加密请求 |
| 首页 | `MainActivity.kt` | 初筛结果 / 综合结果 / 健康建议入口，保存登录状态 |
| 初筛结果 | `InitialScreeningActivity.kt` | 展示核酸、蛋白质、CTC、阴道分泌物结果与报告图片（图片从后端 `/static/uploads/` 加载） |
| 综合结果 | `ComprehensiveResultActivity.kt` | 乳腺癌 / 宫颈癌风险指数、医院检查明细（超声、钼靶、MRI 等），MPAndroidChart 图表 |
| 健康建议 | `HealthAdviceActivity.kt` | 按风险等级显示乳腺/宫颈状态与建议 |
| 用户信息 | `UserInfoActivity.kt` | 个人信息展示与退出登录 |

### 加密与网络

- `network/RetrofitClient.kt`、`network/ApiService.kt`、`network/EncryptionHelper.kt`：Retrofit + OkHttp + Scalars/Gson。
- `utils/SimpleAESUtil.kt`：AES-128（ECB / PKCS5Padding）+ Base64，与后端 `SimpleAESUtil.kt` 保持一致（**两者必须使用相同密钥**）。
- 当前为竞赛演示用固定密钥，生产环境应改为安全的密钥协商与 AES-GCM。

### 连接配置位置

| 配置 | 文件 | 当前值 |
|---|---|---|
| 后端基础地址 | `network/RetrofitClient.kt` 的 `BASE_URL` | `http://10.193.192.176:8080/` |
| 初筛结果接口 / 图片地址 | `UI/InitialScreeningActivity.kt` 的 `BASE_URL`、`IMAGE_BASE_URL` | 同上主机 |
| 综合结果 / 医院结果接口 | `UI/ComprehensiveResultActivity.kt`、`UI/HealthAdviceActivity.kt` | 同上主机 |

> 代码中出现的 `10.193.192.176`、`10.55.235.210` 均为当时实验室内网地址，请按自己的部署环境修改。

### 构建说明

- Android Studio / Gradle（工程自带 `gradlew`），compileSdk 35，minSdk 24，JDK 11+。
- `local.properties` 不入库，由 Android Studio 生成。
- `../docs/images/app-user-home.png` 为用户端首页实机截图。

---

## 三、截图

| 用户端首页 | 检测设备实物 |
|---|---|
| ![用户端首页](../docs/images/app-user-home.png) | ![设备实物](../docs/images/device-photo-1.jpg) |

> 医生端 App 各控制页面截图在 E 盘中暂无独立图片文件，建议后续从真机补充到 `../docs/images/`（如 `app-doctor-pcr.png`、`app-doctor-ctc.png`）。

---

## 四、提交前检查

- 不要提交 `build/`、`.gradle/`、`.idea/`、`.kotlin/`、`local.properties`、`google-services.json`、`keystore.properties`、`*.apk`（均已在仓库根 `.gitignore` 中忽略）。
- 不要提交真实 API Key、数据库口令、Wi-Fi 密码。
