package com.voiceagent.service;

import com.voiceagent.entity.AuditLog;
import com.voiceagent.entity.Tenant;
import com.voiceagent.entity.User;
import com.voiceagent.repository.AuditLogRepository;
import com.voiceagent.util.TenantContextUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private final AuditLogRepository auditLogRepository;
    private final TenantContextUtil tenantContextUtil;

    public AuditService(AuditLogRepository auditLogRepository, TenantContextUtil tenantContextUtil) {
        this.auditLogRepository = auditLogRepository;
        this.tenantContextUtil = tenantContextUtil;
    }

    public void log(String action, String resourceType, String resourceId, String businessType, String details) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        if (tenant == null) return;
        User user = tenantContextUtil.getCurrentUser();
        AuditLog entry = new AuditLog();
        entry.setTenant(tenant);
        entry.setUser(user);
        entry.setActor(user != null ? user.getUsername() : "SYSTEM");
        entry.setAction(action);
        entry.setResourceType(resourceType);
        entry.setResourceId(resourceId);
        entry.setBusinessType(businessType);
        entry.setDetails(details);
        auditLogRepository.save(entry);
        log.info("AUDIT [{}] {} on {}:{} ({}) - {}", entry.getActor(), action, resourceType, resourceId, businessType, details);
    }

    public List<AuditLog> getRecentLogs() {
        return auditLogRepository.findTop100ByTenantIdOrderByCreatedAtDesc(tenantContextUtil.getCurrentTenantId());
    }
}

