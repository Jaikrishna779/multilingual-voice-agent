package com.voiceagent.controller;

import com.voiceagent.banking.BankingKnowledgeService;
import com.voiceagent.banking.MockBankingApiService;
import com.voiceagent.dto.ApiDtos.BankingKnowledgeRequest;
import com.voiceagent.dto.ApiDtos.ComplaintCreateRequest;
import com.voiceagent.entity.BankingKnowledgeEntry;
import com.voiceagent.entity.Complaint;
import com.voiceagent.entity.LoanProduct;
import com.voiceagent.util.TenantContextUtil;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/banking")
public class BankingController {

    private final MockBankingApiService bankingService;
    private final BankingKnowledgeService knowledgeService;
    private final TenantContextUtil tenantContextUtil;

    public BankingController(MockBankingApiService bankingService,
                             BankingKnowledgeService knowledgeService,
                             TenantContextUtil tenantContextUtil) {
        this.bankingService = bankingService;
        this.knowledgeService = knowledgeService;
        this.tenantContextUtil = tenantContextUtil;
    }

    @GetMapping("/accounts/mock")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> mockAccounts() {
        return bankingService.listMockAccountsForAdmin(tenantContextUtil.getCurrentTenantId()).stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("accountReferenceId", a.getAccountReferenceId());
            m.put("accountNumberMasked", a.getAccountNumberMasked());
            m.put("customerName", a.getCustomer().getFullName());
            m.put("customerPhone", a.getCustomer().getPhoneNumber());
            m.put("accountType", a.getAccountType().name());
            m.put("balanceInr", a.getBalanceInr());
            m.put("currency", a.getCurrency());
            m.put("branchName", a.getBranchName());
            m.put("ifscCode", a.getIfscCode());
            m.put("status", a.getStatus().name());
            m.put("mockDataNotice", "STRICTLY DEMO DATA - NO REAL BANK ACCOUNT");
            return m;
        }).toList();
    }

    @GetMapping("/transactions/mock")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> mockTransactions(@RequestParam(required = false) Long accountId) {
        return bankingService.listMockTransactionsForAdmin(tenantContextUtil.getCurrentTenantId(), accountId).stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("txnRef", t.getTxnRef());
            m.put("accountNumberMasked", t.getAccount().getAccountNumberMasked());
            m.put("txnType", t.getTxnType().name());
            m.put("amountInr", t.getAmountInr());
            m.put("description", t.getDescription());
            m.put("category", t.getCategory());
            m.put("balanceAfterInr", t.getBalanceAfterInr());
            m.put("txnDate", t.getTxnDate());
            return m;
        }).toList();
    }

    @GetMapping("/loans")
    public List<LoanProduct> loans() {
        return bankingService.getLoanProducts(tenantContextUtil.getCurrentTenantId());
    }

    @GetMapping("/complaints")
    public List<Complaint> complaints() {
        return bankingService.getComplaints(tenantContextUtil.getCurrentTenantId());
    }

    @PostMapping("/complaints")
    public Complaint createComplaint(@Valid @RequestBody ComplaintCreateRequest req) {
        return bankingService.registerComplaint(req);
    }

    @GetMapping("/profile")
    public Map<String, Object> profile() {
        return bankingService.getBankingProfile(tenantContextUtil.getCurrentTenantId())
                .map(bp -> Map.<String, Object>of(
                        "businessName", bp.getBusinessName(),
                        "tagline", bp.getTagline() != null ? bp.getTagline() : "",
                        "supportPhone", bp.getSupportPhone() != null ? bp.getSupportPhone() : "",
                        "businessHours", bp.getBusinessHours() != null ? bp.getBusinessHours() : "",
                        "branchInfoJson", bp.getBranchInfoJson() != null ? bp.getBranchInfoJson() : "[]",
                        "faqsJson", bp.getFaqsJson() != null ? bp.getFaqsJson() : "[]"
                ))
                .orElse(Map.of());
    }

    @GetMapping("/knowledge")
    public List<BankingKnowledgeEntry> listKnowledge(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q) {
        return knowledgeService.listAll(tenantContextUtil.getCurrentTenantId(), category, q);
    }

    @GetMapping("/knowledge/categories")
    public List<String> knowledgeCategories() {
        return BankingKnowledgeService.CATEGORIES;
    }

    @PostMapping("/knowledge")
    @PreAuthorize("hasRole('ADMIN')")
    public BankingKnowledgeEntry createKnowledge(@Valid @RequestBody BankingKnowledgeRequest req) {
        return knowledgeService.create(tenantContextUtil.getCurrentTenantId(), req);
    }

    @PutMapping("/knowledge/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public BankingKnowledgeEntry updateKnowledge(@PathVariable Long id,
                                                 @Valid @RequestBody BankingKnowledgeRequest req) {
        return knowledgeService.update(tenantContextUtil.getCurrentTenantId(), id, req);
    }

    @DeleteMapping("/knowledge/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> deleteKnowledge(@PathVariable Long id) {
        knowledgeService.delete(tenantContextUtil.getCurrentTenantId(), id);
        return Map.of("deleted", true, "id", id);
    }
}

