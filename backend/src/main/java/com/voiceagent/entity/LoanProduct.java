package com.voiceagent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "loan_products")
public class LoanProduct extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "product_code", nullable = false, unique = true, length = 60)
    private String productCode;

    @Column(name = "loan_name", nullable = false, length = 150)
    private String loanName;

    @Enumerated(EnumType.STRING)
    @Column(name = "loan_type", nullable = false, length = 20)
    private Enums.LoanType loanType;

    @Column(name = "interest_rate_min", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRateMin;

    @Column(name = "interest_rate_max", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRateMax;

    @Column(name = "min_amount_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal minAmountInr;

    @Column(name = "max_amount_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal maxAmountInr;

    @Column(name = "max_tenure_years", nullable = false)
    private Integer maxTenureYears;

    @Column(name = "eligibility_criteria", nullable = false, columnDefinition = "TEXT")
    private String eligibilityCriteria;

    @Column(name = "processing_fee_info", length = 255)
    private String processingFeeInfo;

    @Column(nullable = false)
    private Boolean active = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public String getProductCode() { return productCode; }
    public void setProductCode(String productCode) { this.productCode = productCode; }
    public String getLoanName() { return loanName; }
    public void setLoanName(String loanName) { this.loanName = loanName; }
    public Enums.LoanType getLoanType() { return loanType; }
    public void setLoanType(Enums.LoanType loanType) { this.loanType = loanType; }
    public BigDecimal getInterestRateMin() { return interestRateMin; }
    public void setInterestRateMin(BigDecimal interestRateMin) { this.interestRateMin = interestRateMin; }
    public BigDecimal getInterestRateMax() { return interestRateMax; }
    public void setInterestRateMax(BigDecimal interestRateMax) { this.interestRateMax = interestRateMax; }
    public BigDecimal getMinAmountInr() { return minAmountInr; }
    public void setMinAmountInr(BigDecimal minAmountInr) { this.minAmountInr = minAmountInr; }
    public BigDecimal getMaxAmountInr() { return maxAmountInr; }
    public void setMaxAmountInr(BigDecimal maxAmountInr) { this.maxAmountInr = maxAmountInr; }
    public Integer getMaxTenureYears() { return maxTenureYears; }
    public void setMaxTenureYears(Integer maxTenureYears) { this.maxTenureYears = maxTenureYears; }
    public String getEligibilityCriteria() { return eligibilityCriteria; }
    public void setEligibilityCriteria(String eligibilityCriteria) { this.eligibilityCriteria = eligibilityCriteria; }
    public String getProcessingFeeInfo() { return processingFeeInfo; }
    public void setProcessingFeeInfo(String processingFeeInfo) { this.processingFeeInfo = processingFeeInfo; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
