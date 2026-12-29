package com.voiceagent.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "mock_transactions")
public class MockTransaction extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "account_id", nullable = false)
    private BankAccountMock account;

    @Column(name = "txn_ref", nullable = false, unique = true, length = 64)
    private String txnRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "txn_type", nullable = false, length = 10)
    private Enums.TransactionType txnType;

    @Column(name = "amount_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal amountInr;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(length = 80)
    private String category;

    @Column(name = "balance_after_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal balanceAfterInr;

    @Column(name = "txn_date", nullable = false)
    private LocalDateTime txnDate;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public BankAccountMock getAccount() { return account; }
    public void setAccount(BankAccountMock account) { this.account = account; }
    public String getTxnRef() { return txnRef; }
    public void setTxnRef(String txnRef) { this.txnRef = txnRef; }
    public Enums.TransactionType getTxnType() { return txnType; }
    public void setTxnType(Enums.TransactionType txnType) { this.txnType = txnType; }
    public BigDecimal getAmountInr() { return amountInr; }
    public void setAmountInr(BigDecimal amountInr) { this.amountInr = amountInr; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getBalanceAfterInr() { return balanceAfterInr; }
    public void setBalanceAfterInr(BigDecimal balanceAfterInr) { this.balanceAfterInr = balanceAfterInr; }
    public LocalDateTime getTxnDate() { return txnDate; }
    public void setTxnDate(LocalDateTime txnDate) { this.txnDate = txnDate; }
}

