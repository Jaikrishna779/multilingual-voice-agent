package com.voiceagent.customer;

import com.voiceagent.dto.ApiDtos.CustomerCreateRequest;
import com.voiceagent.dto.ApiDtos.CustomerDto;
import com.voiceagent.entity.Customer;
import com.voiceagent.entity.Enums;
import com.voiceagent.entity.Tenant;
import com.voiceagent.exception.ResourceNotFoundException;
import com.voiceagent.repository.CustomerRepository;
import com.voiceagent.service.AuditService;
import com.voiceagent.util.TenantContextUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final TenantContextUtil tenantContextUtil;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository,
                           TenantContextUtil tenantContextUtil,
                           AuditService auditService) {
        this.customerRepository = customerRepository;
        this.tenantContextUtil = tenantContextUtil;
        this.auditService = auditService;
    }

    public List<CustomerDto> listCustomers(Enums.BusinessType businessCategory) {
        Long tenantId = tenantContextUtil.getCurrentTenantId();
        List<Customer> list = businessCategory != null
                ? customerRepository.findByTenantIdAndBusinessCategoryOrderByCreatedAtDesc(tenantId, businessCategory)
                : customerRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return list.stream().map(this::toDto).toList();
    }

    public CustomerDto getCustomer(Long id) {
        Customer c = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
        return toDto(c);
    }

    @Transactional
    public CustomerDto createCustomer(CustomerCreateRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        Customer c = customerRepository
                .findByTenantIdAndPhoneNumberAndBusinessCategory(tenant.getId(), req.phoneNumber().trim(), req.businessCategory())
                .orElseGet(Customer::new);
        c.setTenant(tenant);
        c.setFullName(req.fullName().trim());
        c.setPhoneNumber(req.phoneNumber().trim());
        c.setEmail(req.email());
        c.setBusinessCategory(req.businessCategory());
        c.setPreferredLanguage(req.preferredLanguage() != null && !req.preferredLanguage().isBlank() ? req.preferredLanguage() : "en-IN");
        c.setRequirements(req.requirements());
        c.setLeadStatus(req.leadStatus() != null ? req.leadStatus() : Enums.LeadStatus.NEW);
        c = customerRepository.save(c);
        auditService.log("CUSTOMER_SAVED", "CUSTOMER", String.valueOf(c.getId()), c.getBusinessCategory().name(),
                "Saved customer " + c.getFullName() + " (" + c.getPhoneNumber() + ")");
        return toDto(c);
    }

    public Customer findOrCreate(Tenant tenant, String name, String phone, Enums.BusinessType biz, String lang) {
        return customerRepository.findByTenantIdAndPhoneNumberAndBusinessCategory(tenant.getId(), phone, biz)
                .orElseGet(() -> {
                    Customer c = new Customer();
                    c.setTenant(tenant);
                    c.setFullName(name != null && !name.isBlank() ? name : "Caller " + phone);
                    c.setPhoneNumber(phone);
                    c.setBusinessCategory(biz);
                    c.setPreferredLanguage(lang != null && !lang.isBlank() ? lang : "en-IN");
                    c.setLeadStatus(Enums.LeadStatus.NEW);
                    return customerRepository.save(c);
                });
    }

    public CustomerDto toDto(Customer c) {
        return new CustomerDto(
                c.getId(), c.getFullName(), c.getPhoneNumber(), c.getEmail(),
                c.getBusinessCategory(), c.getPreferredLanguage(), c.getRequirements(),
                c.getLeadStatus(), c.getVerifiedForBanking(), c.getCreatedAt()
        );
    }
}

