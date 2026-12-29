package com.voiceagent.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "tenants")
public class Tenant extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_code", nullable = false, unique = true, length = 64)
    private String tenantCode;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "domain_type", nullable = false, length = 20)
    private Enums.DomainType domainType = Enums.DomainType.MULTI;

    @Column(nullable = false)
    private Boolean active = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantCode() { return tenantCode; }
    public void setTenantCode(String tenantCode) { this.tenantCode = tenantCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Enums.DomainType getDomainType() { return domainType; }
    public void setDomainType(Enums.DomainType domainType) { this.domainType = domainType; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}

