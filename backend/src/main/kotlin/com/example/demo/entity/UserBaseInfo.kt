package com.example.demo.entity

import com.fasterxml.jackson.annotation.JsonManagedReference
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.persistence.*

@Entity
@Table(name = "user_base_info")
class UserBaseInfo {

    @Id
    @Column(name = "user_id", nullable = false, length = 18)
    @JsonProperty("user_id")
    var userId: String? = null

    @Column(name = "user_name", nullable = false, length = 20)
    @JsonProperty("user_name")
    var userName: String? = null

    @Column(name = "user_phone", nullable = false, length = 20)
    @JsonProperty("user_phone")
    var userPhone: String? = null

    /**
     * 医院检查结果关联（主动序列化，搭配子实体的 @JsonBackReference）
     */
    @OneToMany(mappedBy = "pidh", fetch = FetchType.LAZY)
    @JsonProperty("hospitalResults")
    @JsonManagedReference("user-hospital") // 唯一标识，与子实体配对
    var hospitalResults: MutableList<HospitalResult> = mutableListOf()

    /**
     * 初筛结果关联（主动序列化）
     */
    @OneToMany(mappedBy = "pid", fetch = FetchType.LAZY)
    @JsonProperty("initialScreeningResults")
    @JsonManagedReference("user-initial") // 唯一标识，与子实体配对
    var initialScreeningResults: MutableList<InitialScreeningResult> = mutableListOf()

    /**
     * 综合筛查结果关联（主动序列化）
     */
    @OneToMany(mappedBy = "pidc", fetch = FetchType.LAZY)
    @JsonProperty("comprehensiveResults")
    @JsonManagedReference("user-comprehensive") // 唯一标识，与子实体配对
    var comprehensiveResults: MutableList<ComprehensiveResult> = mutableListOf()

    // JPA/Jackson 必需的无参构造器
    constructor() : super()

    // 便捷构造器（基础字段）
    constructor(
        @JsonProperty("user_id") userId: String?,
        @JsonProperty("user_name") userName: String?,
        @JsonProperty("user_phone") userPhone: String?
    ) : this() {
        this.userId = userId
        this.userName = userName
        this.userPhone = userPhone
    }

    // 完整构造器（含所有关联）
    constructor(
        userId: String?,
        userName: String?,
        userPhone: String?,
        hospitalResults: MutableList<HospitalResult>,
        initialScreeningResults: MutableList<InitialScreeningResult>,
        comprehensiveResults: MutableList<ComprehensiveResult>
    ) : this(userId, userName, userPhone) {
        this.hospitalResults = hospitalResults
        this.initialScreeningResults = initialScreeningResults
        this.comprehensiveResults = comprehensiveResults
    }

    override fun toString(): String {
        return "UserBaseInfo(userId='$userId', userName='$userName', userPhone='$userPhone')"
    }
}