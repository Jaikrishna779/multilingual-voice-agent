package com.voiceagent.util;

import com.voiceagent.entity.Tenant;
import com.voiceagent.entity.User;
import com.voiceagent.repository.TenantRepository;
import com.voiceagent.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class TenantContextUtil {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;

    public TenantContextUtil(UserRepository userRepository, TenantRepository tenantRepository) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
    }

    public User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return userRepository.findByUsername(auth.getName()).orElse(null);
    }

    public Tenant getCurrentTenant() {
        User user = getCurrentUser();
        if (user != null && user.getTenant() != null) {
            return user.getTenant();
        }
        return tenantRepository.findByTenantCode("ABC-PLATFORM")
                .orElseGet(() -> tenantRepository.findAll().stream().findFirst().orElse(null));
    }

    public Long getCurrentTenantId() {
        Tenant tenant = getCurrentTenant();
        return tenant != null ? tenant.getId() : 1L;
    }

    public String getCurrentActor() {
        User user = getCurrentUser();
        return user != null ? user.getUsername() : "SYSTEM";
    }

    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}

