package com.example.demo.entity

import com.fasterxml.jackson.annotation.JsonBackReference
import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "comprehensive_result")
open class ComprehensiveResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comprehensive_result_id", nullable = false)
    @JsonProperty("comprehensive_result_id")
    open var id: Int? = null

    @Column(name = "Breast_index", nullable = false)
    @JsonProperty("Breast_index")
    open var breastIndex: Int? = null

    @Column(name = "Cervical_index", nullable = false)
    @JsonProperty("Cervical_index")
    open var cervicalIndex: Int? = null

    @Column(name = "Breast_screening_result", nullable = false, length = 10)
    @JsonProperty("Breast_screening_result")
    open var breastScreeningResult: String? = null

    @Column(name = "Cervical_screening_result", nullable = false, length = 10)
    @JsonProperty("Cervical_screening_result")
    open var cervicalScreeningResult: String? = null

    @Column(name = "comprehensive_date", nullable = false)
    @JsonProperty("comprehensive_date")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss[.SSS]'Z'", timezone = "UTC")
    open var comprehensiveDate: Instant? = null

    /**
     * 反向关联用户（被动忽略，阻断循环引用）
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "pidc", nullable = false)
    @JsonBackReference("user-comprehensive") // 与 UserBaseInfo 的 @JsonManagedReference 标识一致
    open var pidc: UserBaseInfo? = null

    // 无参构造器（JPA/Jackson 必需）
    constructor() : super()

    // 有参构造器（不含主键）
    constructor(
        breastIndex: Int?,
        cervicalIndex: Int?,
        breastScreeningResult: String?,
        cervicalScreeningResult: String?,
        comprehensiveDate: Instant?,
        pidc: UserBaseInfo?
    ) : this() {
        this.breastIndex = breastIndex
        this.cervicalIndex = cervicalIndex
        this.breastScreeningResult = breastScreeningResult
        this.cervicalScreeningResult = cervicalScreeningResult
        this.comprehensiveDate = comprehensiveDate
        this.pidc = pidc
    }

    override fun toString(): String {
        return "ComprehensiveResult(id=$id, breastIndex=$breastIndex, comprehensiveDate=$comprehensiveDate)"
    }
}