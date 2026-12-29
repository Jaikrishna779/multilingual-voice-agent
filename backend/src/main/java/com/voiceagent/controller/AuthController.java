package com.voiceagent.controller;

import com.voiceagent.dto.AuthDtos.*;
import com.voiceagent.entity.Role;
import com.voiceagent.entity.Tenant;
import com.voiceagent.entity.User;
import com.voiceagent.exception.BadRequestException;
import com.voiceagent.repository.RoleRepository;
import com.voiceagent.repository.TenantRepository;
import com.voiceagent.repository.UserRepository;
import com.voiceagent.security.JwtTokenProvider;
import com.voiceagent.util.TenantContextUtil;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantContextUtil tenantContextUtil;

    public AuthController(AuthenticationManager authenticationManager,
                          JwtTokenProvider jwtTokenProvider,
                          UserRepository userRepository,
                          RoleRepository roleRepository,
                          TenantRepository tenantRepository,
                          PasswordEncoder passwordEncoder,
                          TenantContextUtil tenantContextUtil) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.tenantContextUtil = tenantContextUtil;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(req.username(), req.password()));
        User user = userRepository.findByUsername(req.username())
                .orElseThrow(() -> new BadRequestException("User not found"));
        String token = jwtTokenProvider.generateToken(user.getUsername(), user.getRole().getName(),
                user.getTenant().getId(), user.getId());
        return new AuthResponse(token, user.getUsername(), user.getFullName(), user.getEmail(),
                user.getRole().getName(), user.getTenant().getId(), user.getTenant().getName());
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        if (userRepository.existsByUsername(req.username())) {
            throw new BadRequestException("Username already exists: " + req.username());
        }
        if (userRepository.existsByEmail(req.email())) {
            throw new BadRequestException("Email already registered: " + req.email());
        }
        Tenant tenant = tenantRepository.findByTenantCode("ABC-PLATFORM")
                .orElseThrow(() -> new BadRequestException("Default tenant not configured"));
        String roleName = (req.role() != null && req.role().equalsIgnoreCase("ROLE_ADMIN")) ? "ROLE_AGENT" :
                (req.role() != null && !req.role().isBlank() ? req.role().toUpperCase() : "ROLE_AGENT");
        Role role = roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.findByName("ROLE_AGENT").orElseThrow());

        User user = new User();
        user.setTenant(tenant);
        user.setRole(role);
        user.setUsername(req.username().trim());
        user.setEmail(req.email().trim().toLowerCase());
        user.setFullName(req.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setActive(true);
        user = userRepository.save(user);

        String token = jwtTokenProvider.generateToken(user.getUsername(), role.getName(), tenant.getId(), user.getId());
        return new AuthResponse(token, user.getUsername(), user.getFullName(), user.getEmail(),
                role.getName(), tenant.getId(), tenant.getName());
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        User u = tenantContextUtil.getCurrentUser();
        if (u == null) {
            return Map.of("authenticated", false);
        }
        return Map.of(
                "authenticated", true,
                "username", u.getUsername(),
                "fullName", u.getFullName(),
                "email", u.getEmail(),
                "role", u.getRole().getName(),
                "tenantId", u.getTenant().getId(),
                "tenantName", u.getTenant().getName()
        );
    }
}

