package com.example.demo.entity

import com.fasterxml.jackson.annotation.JsonBackReference
import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "hospital_result")
open class HospitalResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hospital_result_id", nullable = false)
    @JsonProperty("hospital_result_id")
    open var id: Int? = null

    @Column(name = "Breast_US", length = 50)
    @JsonProperty("Breast_US")
    open var breastUs: String? = null

    @Column(name = "Breast_MMG", length = 50)
    @JsonProperty("Breast_MMG")
    open var breastMmg: String? = null

    @Column(name = "Breast_MRI", length = 50)
    @JsonProperty("Breast_MRI")
    open var breastMri: String? = null

    @Column(name = "Cervical_US", length = 50)
    @JsonProperty("Cervical_US")
    open var cervicalUs: String? = null

    @Column(name = "hospital_date")
    @JsonProperty("hospital_date")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss[.SSS]'Z'", timezone = "UTC")
    open var hospitalDate: Instant? = null

    /**
     * 反向关联用户（被动忽略，阻断循环引用）
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "pidh", nullable = false)
    @JsonBackReference("user-hospital") // 与 UserBaseInfo 的 @JsonManagedReference 标识一致
    open var pidh: UserBaseInfo? = null

    // 无参构造器（JPA/Jackson 必需）
    constructor() : super()

    // 有参构造器（不含主键）
    constructor(
        breastUs: String?,
        breastMmg: String?,
        breastMri: String?,
        cervicalUs: String?,
        hospitalDate: Instant?,
        pidh: UserBaseInfo?
    ) : this() {
        this.breastUs = breastUs
        this.breastMmg = breastMmg
        this.breastMri = breastMri
        this.cervicalUs = cervicalUs
        this.hospitalDate = hospitalDate
        this.pidh = pidh
    }

    override fun toString(): String {
        return "HospitalResult(id=$id, breastUs='$breastUs', hospitalDate=$hospitalDate)"
    }
}