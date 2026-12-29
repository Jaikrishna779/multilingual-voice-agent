package com.voiceagent.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "bank_accounts_mock")
public class BankAccountMock extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "account_number_masked", nullable = false, length = 30)
    private String accountNumberMasked;

    @Column(name = "account_reference_id", nullable = false, unique = true, length = 64)
    private String accountReferenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private Enums.AccountType accountType;

    @Column(name = "balance_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal balanceInr;

    @Column(nullable = false, length = 10)
    private String currency = "INR";

    @Column(name = "branch_name", nullable = false, length = 120)
    private String branchName;

    @Column(name = "ifsc_code", nullable = false, length = 20)
    private String ifscCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.AccountStatus status = Enums.AccountStatus.ACTIVE;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }
    public String getAccountNumberMasked() { return accountNumberMasked; }
    public void setAccountNumberMasked(String accountNumberMasked) { this.accountNumberMasked = accountNumberMasked; }
    public String getAccountReferenceId() { return accountReferenceId; }
    public void setAccountReferenceId(String accountReferenceId) { this.accountReferenceId = accountReferenceId; }
    public Enums.AccountType getAccountType() { return accountType; }
    public void setAccountType(Enums.AccountType accountType) { this.accountType = accountType; }
    public BigDecimal getBalanceInr() { return balanceInr; }
    public void setBalanceInr(BigDecimal balanceInr) { this.balanceInr = balanceInr; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
    public Enums.AccountStatus getStatus() { return status; }
    public void setStatus(Enums.AccountStatus status) { this.status = status; }
}

