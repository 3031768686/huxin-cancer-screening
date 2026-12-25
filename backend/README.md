# backend —— 业务后端（Spring Boot）

对应 E 盘源码：`代码/基于SpringBoot架构开发的数据库接口`。

## 技术栈

- Kotlin 1.9.25 + Spring Boot 3.5.6（Java 17）
- Spring Web、Spring Data JPA、MySQL 8、Jackson
- Maven Wrapper（`mvnw` / `mvnw.cmd`）

## 目录说明

```text
backend/
├── pom.xml
├── mvnw / mvnw.cmd / .mvn/
└── src/main/
    ├── kotlin/com/example/demo/
    │   ├── controller/     # UserBaseInfo / InitialScreeningResult / HospitalResult / ComprehensiveResult
    │   ├── service/        # 业务层（含 UserBaseInfoServiceImpl）
    │   ├── repository/     # Spring Data JPA Repository
    │   ├── entity/         # 4 个实体：用户基本信息、初筛结果、医院检查结果、综合结果
    │   ├── dto/            # LoginRequestDto
    │   └── utils/SimpleAESUtil.kt   # AES-128 加解密（与用户端 App 对齐）
    └── resources/
        ├── application.properties
        └── static/uploads/ # 初筛报告示例图片（核酸/蛋白/CTC/阴道分泌物/阴道镜）
```

## 数据模型

```text
UserBaseInfo（userId=身份证号，userName，userPhone）
 ├─ 1:N → InitialScreeningResult   初筛：核酸、蛋白、CTC、阴道分泌物、阴道镜结果 + 报告图片路径
 ├─ 1:N → HospitalResult           医院检查：乳腺超声/钼靶/MRI、宫颈超声等
 └─ 1:N → ComprehensiveResult      综合评估：乳腺癌/宫颈癌风险指数与筛查结论
```

## 接口一览

| 模块 | 方法与路径 | 说明 |
|---|---|---|
| 用户 | `POST /api/user/login` | 加密登录：请求体 `{"encryptedData": "<AES密文>"}`，返回加密 JSON 字符串 |
| 用户 | `POST /api/user` | 新建用户 |
| 用户 | `GET /api/user/{encryptedUserId}` | 按加密身份证号查询 |
| 用户 | `GET /api/user/all` / `DELETE /api/user/{userId}` | 列表 / 删除 |
| 用户 | `GET /api/user/by-phone?encryptedPhone=...` | 按加密手机号查询 |
| 初筛 | `POST /api/initial-screening`、`GET /api/initial-screening/all`、`GET/DELETE /api/initial-screening/{id}` | 初筛结果 CRUD |
| 初筛 | `GET /api/initial-screening/by-pid?encryptedUserId=...` | 按用户查初筛结果（用户端 App 使用） |
| 医院检查 | `POST/GET/DELETE /api/hospital-result/...` | 医院检查结果 CRUD |
| 医院检查 | `GET /api/hospital-result/by-pidh?encryptedUserId=...` | 按用户查医院检查结果（用户端 App 使用） |
| 综合结果 | `POST/GET/DELETE /api/comprehensive-result/...` | 综合结果 CRUD |
| 综合结果 | `GET /api/comprehensive-result/by-pidc?encryptedUserId=...` | 按用户查综合结果（用户端 App 使用） |

> 加密约定：请求参数与响应体使用 **AES-128 / ECB / PKCS5Padding + Base64**；后端解密时兼容 URL 传输中 `+` 变空格及 URL-safe Base64。密钥需与用户端 `utils/SimpleAESUtil.kt` 保持一致。

## 运行说明

1. 准备 MySQL 8，创建数据库（默认库名 `cbcs`）：

   ```sql
   CREATE DATABASE cbcs DEFAULT CHARACTER SET utf8mb4;
   ```

2. 设置数据库账号（**不要把真实口令写进仓库**）：

   ```bash
   export DB_USERNAME=root          # Windows PowerShell: $env:DB_USERNAME="root"
   export DB_PASSWORD=your_password # Windows PowerShell: $env:DB_PASSWORD="your_password"
   ```

   如 DataSource URL 不同，请修改 `src/main/resources/application.properties` 中的 `spring.datasource.url`。JPA 配置了 `ddl-auto=update`，首次启动自动建表。

3. 启动：

   ```bash
   cd backend
   ./mvnw spring-boot:run            # Windows: mvnw.cmd spring-boot:run
   ```

   默认监听 `http://<主机>:8080/`。

## 提交前注意（已处理/待加固）

- 原 `application.properties` 中的明文数据库口令已替换为 `YOUR_DB_USERNAME` / `YOUR_DB_PASSWORD` 占位，请通过环境变量或本地配置提供。
- `SimpleAESUtil.kt` 中当前为竞赛演示用固定密钥（同时被用户端 App 使用），**生产环境应改为安全的密钥管理与 AES-GCM**。
- `static/uploads/` 中为演示用示例图片，不包含真实患者影像。
