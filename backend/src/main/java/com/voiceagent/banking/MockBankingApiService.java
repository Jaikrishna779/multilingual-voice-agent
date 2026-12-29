package com.voiceagent.banking;

import com.voiceagent.dto.ApiDtos.ComplaintCreateRequest;
import com.voiceagent.entity.*;
import com.voiceagent.exception.ForbiddenOperationException;
import com.voiceagent.repository.*;
import com.voiceagent.service.AuditService;
import com.voiceagent.util.TenantContextUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MockBankingApiService implements BankingApiGateway {

    private final BankAccountMockRepository accountRepository;
    private final MockTransactionRepository transactionRepository;
    private final LoanProductRepository loanProductRepository;
    private final ComplaintRepository complaintRepository;
    private final CustomerRepository customerRepository;
    private final CallRecordRepository callRecordRepository;
    private final BusinessProfileRepository businessProfileRepository;
    private final AuditService auditService;
    private final TenantContextUtil tenantContextUtil;

    public MockBankingApiService(BankAccountMockRepository accountRepository,
                                 MockTransactionRepository transactionRepository,
                                 LoanProductRepository loanProductRepository,
                                 ComplaintRepository complaintRepository,
                                 CustomerRepository customerRepository,
                                 CallRecordRepository callRecordRepository,
                                 BusinessProfileRepository businessProfileRepository,
                                 AuditService auditService,
                                 TenantContextUtil tenantContextUtil) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.loanProductRepository = loanProductRepository;
        this.complaintRepository = complaintRepository;
        this.customerRepository = customerRepository;
        this.callRecordRepository = callRecordRepository;
        this.businessProfileRepository = businessProfileRepository;
        this.auditService = auditService;
        this.tenantContextUtil = tenantContextUtil;
    }

    @Override
    public Optional<BankAccountMock> getVerifiedAccountByCustomerPhone(Long tenantId, String phoneNumber, boolean customerAuthenticated) {
        if (!customerAuthenticated) {
            auditService.log("BLOCKED_UNAUTH_BALANCE_ACCESS", "BANK_ACCOUNT_MOCK", phoneNumber, "BANKING",
                    "Prevented balance access before customer authentication");
            throw new ForbiddenOperationException("Customer authentication is required before accessing bank account balance.");
        }
        Optional<Customer> customer = customerRepository
                .findByTenantIdAndPhoneNumberAndBusinessCategory(tenantId, phoneNumber, Enums.BusinessType.BANKING);
        if (customer.isEmpty()) {
            return Optional.empty();
        }
        Optional<BankAccountMock> account = accountRepository.findByTenantIdAndCustomerId(tenantId, customer.get().getId())
                .stream().findFirst();
        account.ifPresent(a -> auditService.log("BALANCE_ENQUIRY_MOCK_API", "BANK_ACCOUNT_MOCK", a.getAccountReferenceId(), "BANKING",
                "Verified mock balance queried via AI assistant for " + a.getAccountNumberMasked()));
        return account;
    }

    @Override
    public List<MockTransaction> getVerifiedTransactions(Long tenantId, Long accountId, boolean customerAuthenticated) {
        if (!customerAuthenticated) {
            auditService.log("BLOCKED_UNAUTH_TXN_ACCESS", "MOCK_TRANSACTION", String.valueOf(accountId), "BANKING",
                    "Prevented transaction history access before customer authentication");
            throw new ForbiddenOperationException("Customer authentication is required before accessing transaction history.");
        }
        auditService.log("TXN_HISTORY_ENQUIRY_MOCK_API", "MOCK_TRANSACTION", String.valueOf(accountId), "BANKING",
                "Verified mock transaction history queried");
        return transactionRepository.findByAccountIdOrderByTxnDateDesc(accountId);
    }

    @Override
    public List<BankAccountMock> listMockAccountsForAdmin(Long tenantId) {
        auditService.log("ADMIN_VIEW_MOCK_ACCOUNTS", "BANK_ACCOUNT_MOCK", "ALL", "BANKING",
                "Viewed mock banking account records");
        return accountRepository.findByTenantId(tenantId);
    }

    @Override
    public List<MockTransaction> listMockTransactionsForAdmin(Long tenantId, Long accountId) {
        auditService.log("ADMIN_VIEW_MOCK_TRANSACTIONS", "MOCK_TRANSACTION",
                accountId != null ? String.valueOf(accountId) : "ALL", "BANKING",
                "Viewed mock banking transactions");
        if (accountId != null) {
            return transactionRepository.findByAccountIdOrderByTxnDateDesc(accountId);
        }
        return transactionRepository.findByTenantIdOrderByTxnDateDesc(tenantId);
    }

    public List<LoanProduct> getLoanProducts(Long tenantId) {
        return loanProductRepository.findByTenantIdAndActiveTrue(tenantId);
    }

    public List<Complaint> getComplaints(Long tenantId) {
        return complaintRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    public List<Complaint> getComplaintsForCustomerPhone(Long tenantId, String phoneNumber) {
        return complaintRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .filter(c -> c.getCustomer() != null && phoneNumber.equals(c.getCustomer().getPhoneNumber()))
                .toList();
    }

    public Optional<Complaint> findComplaintByTicket(Long tenantId, String ticketNumber) {
        return complaintRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .filter(c -> c.getTicketNumber().equalsIgnoreCase(ticketNumber))
                .findFirst();
    }

    public Optional<BusinessProfile> getBankingProfile(Long tenantId) {
        return businessProfileRepository.findByTenantIdAndBusinessType(tenantId, Enums.BusinessType.BANKING);
    }

    @Transactional
    public Complaint registerComplaint(ComplaintCreateRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        Complaint c = new Complaint();
        c.setTenant(tenant);
        if (req.customerId() != null) {
            customerRepository.findById(req.customerId()).ifPresent(c::setCustomer);
        }
        if (req.callId() != null) {
            callRecordRepository.findById(req.callId()).ifPresent(c::setCallRecord);
        }
        c.setTicketNumber("CMP-BANK-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        c.setBusinessType(req.businessType() != null ? req.businessType() : Enums.BusinessType.BANKING);
        c.setCategory(req.category());
        c.setDescription(req.description());
        c.setPriority(req.priority() != null ? req.priority() : Enums.ComplaintPriority.MEDIUM);
        c.setStatus(Enums.ComplaintStatus.OPEN);
        c = complaintRepository.save(c);
        auditService.log("COMPLAINT_REGISTERED", "COMPLAINT", c.getTicketNumber(), c.getBusinessType().name(),
                "Registered complaint category=" + c.getCategory());
        return c;
    }
}

