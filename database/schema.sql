-- ============================================================================
-- Multilingual AI Voice Calling Agent — MySQL 8 Normalized Database Schema
-- Compatible with MySQL Workbench 8.0+
-- STRICTLY LOCAL DEVELOPMENT / DEMO SCHEMA
-- ============================================================================

CREATE DATABASE IF NOT EXISTS voice_agent_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE voice_agent_db;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS audit_logs;
DROP TABLE IF EXISTS call_consents;
DROP TABLE IF EXISTS appointments;
DROP TABLE IF EXISTS complaints;
DROP TABLE IF EXISTS loan_products;
DROP TABLE IF EXISTS mock_transactions;
DROP TABLE IF EXISTS bank_accounts_mock;
DROP TABLE IF EXISTS property_leads;
DROP TABLE IF EXISTS properties;
DROP TABLE IF EXISTS conversation_messages;
DROP TABLE IF EXISTS conversations;
DROP TABLE IF EXISTS call_sessions;
DROP TABLE IF EXISTS call_records;
DROP TABLE IF EXISTS customers;
DROP TABLE IF EXISTS ai_agents;
DROP TABLE IF EXISTS business_profiles;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS roles;
DROP TABLE IF EXISTS tenants;

SET FOREIGN_KEY_CHECKS = 1;

-- 1. Tenants
CREATE TABLE tenants (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    domain_type ENUM('BANKING', 'REAL_ESTATE', 'MULTI') NOT NULL DEFAULT 'MULTI',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Roles
CREATE TABLE roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 3. Users
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    username VARCHAR(80) NOT NULL UNIQUE,
    email VARCHAR(150) NOT NULL UNIQUE,
    full_name VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id),
    INDEX idx_users_tenant (tenant_id)
) ENGINE=InnoDB;

-- 4. Business Profiles
CREATE TABLE business_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    business_name VARCHAR(150) NOT NULL,
    tagline VARCHAR(255),
    support_phone VARCHAR(30),
    support_email VARCHAR(150),
    default_language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    supported_languages VARCHAR(100) NOT NULL DEFAULT 'te-IN,en-IN,hi-IN',
    business_hours VARCHAR(150),
    transfer_phone VARCHAR(30),
    branch_info_json JSON,
    faqs_json JSON,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_tenant_business (tenant_id, business_type),
    CONSTRAINT fk_bp_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id)
) ENGINE=InnoDB;

-- 5. AI Agents
CREATE TABLE ai_agents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    business_profile_id BIGINT NOT NULL,
    agent_code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    description VARCHAR(500),
    default_language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    supported_languages VARCHAR(100) NOT NULL DEFAULT 'te-IN,en-IN,hi-IN',
    voice_name VARCHAR(60) DEFAULT 'alloy',
    greeting_en VARCHAR(500),
    greeting_te VARCHAR(500),
    greeting_hi VARCHAR(500),
    system_prompt_override TEXT,
    temperature DECIMAL(3,2) DEFAULT 0.30,
    max_tokens INT DEFAULT 400,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_agent_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_agent_bp FOREIGN KEY (business_profile_id) REFERENCES business_profiles(id),
    INDEX idx_agent_tenant_biz (tenant_id, business_type)
) ENGINE=InnoDB;

-- 6. Customers
CREATE TABLE customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30) NOT NULL,
    email VARCHAR(150),
    business_category ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    requirements TEXT,
    lead_status ENUM('NEW', 'CONTACTED', 'QUALIFIED', 'SITE_VISIT_SCHEDULED', 'CONVERTED', 'CLOSED', 'OPTED_OUT') NOT NULL DEFAULT 'NEW',
    verified_for_banking BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_customer_tenant_phone_biz (tenant_id, phone_number, business_category),
    CONSTRAINT fk_cust_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    INDEX idx_cust_phone (phone_number),
    INDEX idx_cust_biz_status (business_category, lead_status)
) ENGINE=InnoDB;

-- 7. Call Records
CREATE TABLE call_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    call_sid VARCHAR(100) NOT NULL UNIQUE,
    customer_id BIGINT NULL,
    agent_id BIGINT NULL,
    customer_phone VARCHAR(30) NOT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    direction ENUM('INCOMING', 'OUTGOING') NOT NULL,
    provider ENUM('SIMULATOR', 'TWILIO', 'EXOTEL') NOT NULL DEFAULT 'SIMULATOR',
    mode_label VARCHAR(40) NOT NULL DEFAULT 'MOCK_SIMULATOR',
    language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    status ENUM('INITIATED', 'RINGING', 'IN_PROGRESS', 'TRANSFERRED', 'COMPLETED', 'MISSED', 'FAILED', 'NO_ANSWER', 'CANCELLED') NOT NULL DEFAULT 'INITIATED',
    purpose VARCHAR(255),
    call_result VARCHAR(255),
    transfer_target VARCHAR(100),
    retry_count INT NOT NULL DEFAULT 0,
    scheduled_at TIMESTAMP NULL,
    started_at TIMESTAMP NULL,
    ended_at TIMESTAMP NULL,
    duration_seconds INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_call_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_call_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_call_agent FOREIGN KEY (agent_id) REFERENCES ai_agents(id),
    INDEX idx_call_tenant_status (tenant_id, status),
    INDEX idx_call_biz_dir (business_type, direction),
    INDEX idx_call_created (created_at)
) ENGINE=InnoDB;

-- 8. Call Sessions
CREATE TABLE call_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    call_record_id BIGINT NOT NULL UNIQUE,
    session_token VARCHAR(120) NOT NULL UNIQUE,
    current_language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    auth_verified BOOLEAN NOT NULL DEFAULT FALSE,
    auth_verified_at TIMESTAMP NULL,
    fallback_count INT NOT NULL DEFAULT 0,
    silence_count INT NOT NULL DEFAULT 0,
    context_json JSON,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_session_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_session_call FOREIGN KEY (call_record_id) REFERENCES call_records(id)
) ENGINE=InnoDB;

-- 9. Conversations
CREATE TABLE conversations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    call_record_id BIGINT NULL,
    customer_id BIGINT NULL,
    agent_id BIGINT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    summary TEXT,
    status ENUM('ACTIVE', 'CLOSED', 'TRANSFERRED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_conv_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_conv_call FOREIGN KEY (call_record_id) REFERENCES call_records(id),
    CONSTRAINT fk_conv_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_conv_agent FOREIGN KEY (agent_id) REFERENCES ai_agents(id),
    INDEX idx_conv_call (call_record_id)
) ENGINE=InnoDB;

-- 10. Conversation Messages
CREATE TABLE conversation_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role ENUM('SYSTEM', 'CUSTOMER', 'ASSISTANT', 'TOOL') NOT NULL,
    language VARCHAR(10) NOT NULL DEFAULT 'en-IN',
    content TEXT NOT NULL,
    detected_intent VARCHAR(100),
    confidence DECIMAL(4,3),
    provider_mode VARCHAR(40) DEFAULT 'MOCK',
    metadata_json JSON,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_msg_conv FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE CASCADE,
    INDEX idx_msg_conv_created (conversation_id, created_at)
) ENGINE=InnoDB;

-- 11. Properties (Real Estate)
CREATE TABLE properties (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    property_code VARCHAR(60) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    property_type ENUM('1BHK', '2BHK', '3BHK', 'VILLA', 'PLOT', 'PENTHOUSE') NOT NULL,
    bedrooms INT NOT NULL DEFAULT 0,
    bathrooms INT NOT NULL DEFAULT 0,
    area_sqft INT NOT NULL,
    location VARCHAR(150) NOT NULL,
    city VARCHAR(100) NOT NULL DEFAULT 'Hyderabad',
    price_inr DECIMAL(14,2) NOT NULL,
    price_display VARCHAR(80) NOT NULL,
    availability_status ENUM('AVAILABLE', 'LIMITED', 'SOLD_OUT', 'COMING_SOON') NOT NULL DEFAULT 'AVAILABLE',
    units_available INT NOT NULL DEFAULT 1,
    amenities TEXT,
    specifications TEXT,
    rera_id VARCHAR(80),
    possession_date VARCHAR(60),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_prop_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    INDEX idx_prop_location_type (location, property_type),
    INDEX idx_prop_price (price_inr),
    INDEX idx_prop_availability (availability_status)
) ENGINE=InnoDB;

-- 12. Property Leads (Real Estate)
CREATE TABLE property_leads (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    customer_id BIGINT NULL,
    call_record_id BIGINT NULL,
    customer_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30) NOT NULL,
    preferred_location VARCHAR(150),
    property_type VARCHAR(40),
    budget_min_inr DECIMAL(14,2),
    budget_max_inr DECIMAL(14,2),
    bedrooms INT,
    preferred_site_visit_date DATE NULL,
    requirements TEXT,
    lead_status ENUM('NEW', 'CONTACTED', 'QUALIFIED', 'SITE_VISIT_SCHEDULED', 'NEGOTIATION', 'CONVERTED', 'LOST') NOT NULL DEFAULT 'NEW',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_lead_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_lead_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_lead_call FOREIGN KEY (call_record_id) REFERENCES call_records(id),
    INDEX idx_lead_phone (phone_number),
    INDEX idx_lead_status (lead_status)
) ENGINE=InnoDB;

-- 13. Mock Bank Accounts (STRICTLY DEMO DATA - NO REAL CUSTOMER DATA)
CREATE TABLE bank_accounts_mock (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    account_number_masked VARCHAR(30) NOT NULL,
    account_reference_id VARCHAR(64) NOT NULL UNIQUE,
    account_type ENUM('SAVINGS', 'CURRENT', 'FIXED_DEPOSIT') NOT NULL,
    balance_inr DECIMAL(14,2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    branch_name VARCHAR(120) NOT NULL,
    ifsc_code VARCHAR(20) NOT NULL,
    status ENUM('ACTIVE', 'FROZEN', 'CLOSED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bank_acct_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_bank_acct_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    INDEX idx_bank_acct_customer (customer_id)
) ENGINE=InnoDB;

-- 14. Mock Transactions (STRICTLY DEMO DATA)
CREATE TABLE mock_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    account_id BIGINT NOT NULL,
    txn_ref VARCHAR(64) NOT NULL UNIQUE,
    txn_type ENUM('CREDIT', 'DEBIT') NOT NULL,
    amount_inr DECIMAL(14,2) NOT NULL,
    description VARCHAR(255) NOT NULL,
    category VARCHAR(80),
    balance_after_inr DECIMAL(14,2) NOT NULL,
    txn_date TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_txn_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_txn_account FOREIGN KEY (account_id) REFERENCES bank_accounts_mock(id),
    INDEX idx_txn_account_date (account_id, txn_date)
) ENGINE=InnoDB;

-- 15. Loan Products (Banking)
CREATE TABLE loan_products (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    product_code VARCHAR(60) NOT NULL UNIQUE,
    loan_name VARCHAR(150) NOT NULL,
    loan_type ENUM('HOME', 'PERSONAL', 'VEHICLE', 'EDUCATION', 'BUSINESS', 'GOLD') NOT NULL,
    interest_rate_min DECIMAL(5,2) NOT NULL,
    interest_rate_max DECIMAL(5,2) NOT NULL,
    min_amount_inr DECIMAL(14,2) NOT NULL,
    max_amount_inr DECIMAL(14,2) NOT NULL,
    max_tenure_years INT NOT NULL,
    eligibility_criteria TEXT NOT NULL,
    processing_fee_info VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_loan_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id)
) ENGINE=InnoDB;

-- 16. Complaints (Banking / General)
CREATE TABLE complaints (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    customer_id BIGINT NULL,
    call_record_id BIGINT NULL,
    ticket_number VARCHAR(64) NOT NULL UNIQUE,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    category VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    priority ENUM('LOW', 'MEDIUM', 'HIGH', 'CRITICAL') NOT NULL DEFAULT 'MEDIUM',
    status ENUM('OPEN', 'IN_PROGRESS', 'ESCALATED', 'RESOLVED', 'CLOSED') NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_comp_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_comp_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_comp_call FOREIGN KEY (call_record_id) REFERENCES call_records(id)
) ENGINE=InnoDB;

-- 17. Appointments (Site Visits / Branch Visits)
CREATE TABLE appointments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    customer_id BIGINT NULL,
    property_id BIGINT NULL,
    lead_id BIGINT NULL,
    call_record_id BIGINT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    customer_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30) NOT NULL,
    appointment_date DATE NOT NULL,
    appointment_time VARCHAR(20) NOT NULL,
    location VARCHAR(200),
    notes TEXT,
    status ENUM('SCHEDULED', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'RESCHEDULED') NOT NULL DEFAULT 'SCHEDULED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_appt_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_appt_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_appt_property FOREIGN KEY (property_id) REFERENCES properties(id),
    CONSTRAINT fk_appt_lead FOREIGN KEY (lead_id) REFERENCES property_leads(id),
    CONSTRAINT fk_appt_call FOREIGN KEY (call_record_id) REFERENCES call_records(id),
    INDEX idx_appt_date_status (appointment_date, status)
) ENGINE=InnoDB;

-- 18. Call Consents & DNC Registry
CREATE TABLE call_consents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    phone_number VARCHAR(30) NOT NULL,
    business_type ENUM('BANKING', 'REAL_ESTATE') NOT NULL,
    consent_given BOOLEAN NOT NULL DEFAULT FALSE,
    do_not_call BOOLEAN NOT NULL DEFAULT FALSE,
    consent_source VARCHAR(120),
    notes VARCHAR(255),
    consented_at TIMESTAMP NULL,
    opted_out_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_consent_tenant_phone_biz (tenant_id, phone_number, business_type),
    CONSTRAINT fk_consent_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id)
) ENGINE=InnoDB;

-- 19. Audit Logs
CREATE TABLE audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NULL,
    actor VARCHAR(120) NOT NULL,
    action VARCHAR(120) NOT NULL,
    resource_type VARCHAR(80) NOT NULL,
    resource_id VARCHAR(100),
    business_type VARCHAR(30),
    details TEXT,
    ip_address VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_audit_action_created (action, created_at)
) ENGINE=InnoDB;

-- 20. Banking Knowledge Base (Admin-Manageable Multilingual Grounding)
CREATE TABLE banking_knowledge_entries (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    category VARCHAR(40) NOT NULL,
    topic_key VARCHAR(80) NOT NULL,
    title VARCHAR(160) NOT NULL,
    keywords TEXT NOT NULL,
    content_en TEXT NOT NULL,
    content_te TEXT NOT NULL,
    content_hi TEXT NOT NULL,
    source_label VARCHAR(50) NOT NULL DEFAULT 'STANDARD_BANKING_PROCEDURE',
    requires_auth BOOLEAN NOT NULL DEFAULT FALSE,
    requires_branch_confirmation BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_bke_tenant_topic (tenant_id, topic_key),
    CONSTRAINT fk_bke_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    INDEX idx_bke_tenant_cat (tenant_id, category, enabled)
) ENGINE=InnoDB;

