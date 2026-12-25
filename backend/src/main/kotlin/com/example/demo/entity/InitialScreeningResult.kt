package com.example.demo.entity

import com.fasterxml.jackson.annotation.JsonBackReference
import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "initial_screening_result")
open class InitialScreeningResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "initial_id", nullable = false)
    @JsonProperty("initial_id")
    open var id: Int? = null

    @Lob
    @Column(name = "nucleic_acid_result", nullable = false)
    @JsonProperty("nucleic_acid_result")
    open var nucleicAcidResult: String? = null

    @Lob
    @Column(name = "protein_result", nullable = false)
    @JsonProperty("protein_result")
    open var proteinResult: String? = null

    @Lob
    @Column(name = "CTC_result", nullable = false)
    @JsonProperty("CTC_result")
    open var ctcResult: String? = null

    @Lob
    @Column(name = "vaginal_discharge_result", nullable = false)
    @JsonProperty("vaginal_discharge_result")
    open var vaginalDischargeResult: String? = null

    @Lob
    @Column(name = "colposcopy_result", nullable = false)
    @JsonProperty("colposcopy_result")
    open var colposcopyResult: String? = null

    @Column(name = "initial_date", nullable = false)
    @JsonProperty("initial_date")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss[.SSS]'Z'", timezone = "UTC")
    open var initialDate: Instant? = null

    @Column(name = "nucleic_acid_path", nullable = false, length = 512)
    @JsonProperty("nucleic_acid_path")
    open var nucleicAcidPath: String? = null

    @Column(name = "protein_path", nullable = false, length = 512)
    @JsonProperty("protein_path")
    open var proteinPath: String? = null

    @Column(name = "CTC_path", nullable = false, length = 512)
    @JsonProperty("CTC_path")
    open var ctcPath: String? = null

    @Column(name = "vaginal_discharge_path", nullable = false, length = 512)
    @JsonProperty("vaginal_discharge_path")
    open var vaginalDischargePath: String? = null

    @Column(name = "colposcopy_path", nullable = false, length = 512)
    @JsonProperty("colposcopy_path")
    open var colposcopyPath: String? = null

    /**
     * 反向关联用户（被动忽略，阻断循环引用）
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "pid", nullable = false)
    @JsonBackReference("user-initial") // 与 UserBaseInfo 的 @JsonManagedReference 标识一致
    open var pid: UserBaseInfo? = null

    // 无参构造器（JPA/Jackson 必需）
    constructor() : super()

    // 有参构造器（不含主键，方便业务创建）
    constructor(
        nucleicAcidResult: String?,
        proteinResult: String?,
        ctcResult: String?,
        vaginalDischargeResult: String?,
        colposcopyResult: String?,
        initialDate: Instant?,
        nucleicAcidPath: String?,
        proteinPath: String?,
        ctcPath: String?,
        vaginalDischargePath: String?,
        colposcopyPath: String?,
        pid: UserBaseInfo?
    ) : this() {
        this.nucleicAcidResult = nucleicAcidResult
        this.proteinResult = proteinResult
        this.ctcResult = ctcResult
        this.vaginalDischargeResult = vaginalDischargeResult
        this.colposcopyResult = colposcopyResult
        this.initialDate = initialDate
        this.nucleicAcidPath = nucleicAcidPath
        this.proteinPath = proteinPath
        this.ctcPath = ctcPath
        this.vaginalDischargePath = vaginalDischargePath
        this.colposcopyPath = colposcopyPath
        this.pid = pid
    }

    override fun toString(): String {
        return "InitialScreeningResult(id=$id, nucleicAcidResult='$nucleicAcidResult', initialDate=$initialDate)"
    }
}