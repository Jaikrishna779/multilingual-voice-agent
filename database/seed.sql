-- ============================================================================
-- Multilingual AI Voice Calling Agent — Demo / Seed Data (MySQL 8)
-- STRICTLY SAMPLE DATA FOR LOCAL DEVELOPMENT (NO REAL BANK DATA)
-- Default login accounts (BCrypt hashes generated on startup by DataSeeder.java
-- if missing; SQL below uses placeholder admin/agent records when seeding manually):
--   admin / Admin@123  (ROLE_ADMIN)
--   agent / Agent@123  (ROLE_AGENT)
-- ============================================================================

USE voice_agent_db;

INSERT INTO tenants (id, tenant_code, name, domain_type, active) VALUES
(1, 'ABC-PLATFORM', 'ABC Multi-Domain Voice Platform', 'MULTI', TRUE)
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO roles (id, name, description) VALUES
(1, 'ROLE_ADMIN', 'Full platform administration including sensitive mock banking inspection and settings'),
(2, 'ROLE_AGENT', 'Human support/sales representative with call handling and non-sensitive customer access'),
(3, 'ROLE_VIEWER', 'Read-only dashboard analytics access')
ON DUPLICATE KEY UPDATE description = VALUES(description);

INSERT INTO business_profiles (id, tenant_id, business_type, business_name, tagline, support_phone, support_email, default_language, supported_languages, business_hours, transfer_phone, branch_info_json, faqs_json, active) VALUES
(1, 1, 'BANKING', 'ABC Bank', 'Your Trusted Multilingual Digital Bank', '+91-40-4000-1000', 'support@abcbank.local', 'en-IN', 'te-IN,en-IN,hi-IN', 'Mon-Sat 9:30 AM - 4:30 PM IST (AI 24x7)', '+91-40-4000-1099',
 '[{"branch":"Kukatpally Branch","address":"Road No 2, KPHB Colony, Hyderabad","ifsc":"ABCB0001001","hours":"9:30 AM - 4:30 PM"},{"branch":"Hitech City Branch","address":"Cyber Towers Lane, Madhapur, Hyderabad","ifsc":"ABCB0001002","hours":"9:30 AM - 5:00 PM"},{"branch":"Banjara Hills Branch","address":"Road No 12, Banjara Hills, Hyderabad","ifsc":"ABCB0001003","hours":"9:30 AM - 4:30 PM"}]',
 '[{"q":"What are your customer care hours?","a":"Our AI banking assistant is available 24x7. Human branch officers are available Monday to Saturday, 9:30 AM to 4:30 PM IST."},{"q":"How do I check my account balance?","a":"Complete secure authentication through the bank approved verification flow. Never share OTP, ATM PIN, CVV, or passwords over a call."},{"q":"How can I file a complaint?","a":"Describe the issue and our AI assistant will register a complaint ticket and share your ticket number."}]',
 TRUE),
(2, 1, 'REAL_ESTATE', 'ABC Properties', 'Verified Homes Across Hyderabad', '+91-40-4000-2000', 'sales@abcproperties.local', 'en-IN', 'te-IN,en-IN,hi-IN', 'Daily 9:00 AM - 8:00 PM IST', '+91-40-4000-2099',
 '[{"office":"Kukatpally Sales Lounge","address":"JNTU Main Road, Kukatpally, Hyderabad","hours":"9:00 AM - 8:00 PM"},{"office":"Gachibowli Experience Center","address":"Financial District Road, Gachibowli, Hyderabad","hours":"9:30 AM - 7:30 PM"}]',
 '[{"q":"Are all projects RERA approved?","a":"Yes, every listed project in ABC Properties includes its verified RERA registration ID."},{"q":"Can I schedule a free site visit?","a":"Yes, our AI assistant can collect your preferred date and time to schedule a guided site visit."}]',
 TRUE)
ON DUPLICATE KEY UPDATE business_name = VALUES(business_name);

INSERT INTO ai_agents (id, tenant_id, business_profile_id, agent_code, name, business_type, description, default_language, supported_languages, voice_name, greeting_en, greeting_te, greeting_hi, temperature, max_tokens, enabled) VALUES
(1, 1, 1, 'BANKING-AI-01', 'ABC Bank AI Assistant', 'BANKING', 'Handles general banking enquiries, verified balance & transactions via mock API, loans, branches, complaints, and human transfers.', 'en-IN', 'te-IN,en-IN,hi-IN', 'alloy',
 'Hello! I am the AI assistant from ABC Bank. How can I help you today? You can speak in English, Telugu, or Hindi.',
 'నమస్కారం! నేను ABC బ్యాంక్ AI అసిస్టెంట్‌ను. నేను మీకు ఎలా సహాయం చేయగలను? మీరు తెలుగు, ఇంగ్లీష్ లేదా హిందీలో మాట్లాడవచ్చు.',
 'नमस्ते! मैं ABC बैंक का AI असिस्टेंट हूँ। मैं आपकी क्या सहायता कर सकता हूँ? आप हिंदी, तेलुगु या अंग्रेज़ी में बात कर सकते हैं।',
 0.25, 350, TRUE),
(2, 1, 2, 'REALESTATE-AI-01', 'ABC Properties AI Assistant', 'REAL_ESTATE', 'Handles property search, 1BHK/2BHK/3BHK/villa enquiries, pricing from database, lead capture, site visits, and sales transfers.', 'en-IN', 'te-IN,en-IN,hi-IN', 'nova',
 'Hello! I am the AI assistant from ABC Properties. Looking for a home? I can assist you in English, Telugu, or Hindi.',
 'నమస్కారం! నేను ABC ప్రాపర్టీస్ AI అసిస్టెంట్‌ను. మీరు ఇల్లు లేదా ఫ్లాట్ కోసం చూస్తున్నారా? నేను తెలుగు, ఇంగ్లీష్ లేదా హిందీలో సహాయం చేయగలను.',
 'नमस्ते! मैं ABC प्रॉपर्टीज़ का AI असिस्टेंट हूँ। क्या आप घर या फ्लैट देख रहे हैं? मैं हिंदी, तेलुगु या अंग्रेज़ी में सहायता कर सकता हूँ।',
 0.35, 350, TRUE)
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO customers (id, tenant_id, full_name, phone_number, email, business_category, preferred_language, requirements, lead_status, verified_for_banking) VALUES
(1, 1, 'Ramesh Kumar', '+919848000101', 'ramesh.demo@example.local', 'BANKING', 'te-IN', 'Savings account balance and home loan interest query', 'QUALIFIED', TRUE),
(2, 1, 'Priya Sharma', '+919848000102', 'priya.demo@example.local', 'BANKING', 'hi-IN', 'Personal loan eligibility and branch timings', 'CONTACTED', TRUE),
(3, 1, 'Srinivas Rao', '+919848000201', 'srinivas.demo@example.local', 'REAL_ESTATE', 'te-IN', '2BHK apartment in Kukatpally around 60 lakhs', 'QUALIFIED', FALSE),
(4, 1, 'Ananya Reddy', '+919848000202', 'ananya.demo@example.local', 'REAL_ESTATE', 'en-IN', '3BHK gated community flat in Gachibowli', 'SITE_VISIT_SCHEDULED', FALSE),
(5, 1, 'Vikram Singh', '+919848000203', 'vikram.demo@example.local', 'REAL_ESTATE', 'hi-IN', 'Independent villa near Kompally budget 1.6 Cr', 'NEW', FALSE)
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name);

INSERT INTO properties (id, tenant_id, property_code, title, property_type, bedrooms, bathrooms, area_sqft, location, city, price_inr, price_display, availability_status, units_available, amenities, specifications, rera_id, possession_date) VALUES
(1, 1, 'PROP-KUK-101', 'Sri Sai Residency 1BHK', '1BHK', 1, 1, 680, 'Kukatpally', 'Hyderabad', 3600000.00, '36 Lakhs', 'AVAILABLE', 6, 'Lift, Parking, Power Backup, CCTV', 'East facing, modular kitchen, ceramic flooring', 'P02200001001', 'Ready to Move'),
(2, 1, 'PROP-KUK-201', 'Green Park Heights 2BHK', '2BHK', 2, 2, 1185, 'Kukatpally', 'Hyderabad', 5850000.00, '58.5 Lakhs', 'AVAILABLE', 9, 'Clubhouse, Gym, Swimming Pool, 24x7 Security, Covered Parking', 'East/West facing, vitrified tiles, UPVC windows, rainwater harvesting', 'P02200002001', 'Dec 2027'),
(3, 1, 'PROP-KUK-202', 'Lakeview Enclave 2BHK', '2BHK', 2, 2, 1240, 'Kukatpally', 'Hyderabad', 6200000.00, '62 Lakhs', 'LIMITED', 3, 'Park View, Gym, Children Play Area, EV Charging', 'Corner flat, granite kitchen platform, solar hot water', 'P02200002002', 'Ready to Move'),
(4, 1, 'PROP-GAC-301', 'Skyline Towers 3BHK', '3BHK', 3, 3, 1790, 'Gachibowli', 'Hyderabad', 11500000.00, '1.15 Crore', 'AVAILABLE', 12, 'Infinity Pool, Co-working Lounge, Tennis Court, Smart Access', 'Italian marble living room, central AC provision, 2 covered parking slots', 'P02400003001', 'Jun 2028'),
(5, 1, 'PROP-MAD-201', 'Cyber Courtyard 2BHK', '2BHK', 2, 2, 1290, 'Madhapur', 'Hyderabad', 8400000.00, '84 Lakhs', 'LIMITED', 2, 'Rooftop Garden, Gym, Metro Access 600m', 'Vastu compliant, teak main door, false ceiling', 'P02400002003', 'Ready to Move'),
(6, 1, 'PROP-KOM-V01', 'Palm Meadows Luxury Villa', 'VILLA', 4, 4, 2950, 'Kompally', 'Hyderabad', 16500000.00, '1.65 Crore', 'AVAILABLE', 4, 'Private Garden, Clubhouse, Jogging Track, 24x7 Security', 'G+2 triplex villa, home theatre room, 2-car garage', 'P02200004001', 'Mar 2028'),
(7, 1, 'PROP-MIY-301', 'Sunrise Crest 3BHK', '3BHK', 3, 3, 1620, 'Miyapur', 'Hyderabad', 7900000.00, '79 Lakhs', 'AVAILABLE', 7, 'Clubhouse, Banquet Hall, Intercom, Solar Fencing', '3 balconies, utility area, piped gas', 'P02200003002', 'Sep 2027')
ON DUPLICATE KEY UPDATE title = VALUES(title);

INSERT INTO loan_products (id, tenant_id, product_code, loan_name, loan_type, interest_rate_min, interest_rate_max, min_amount_inr, max_amount_inr, max_tenure_years, eligibility_criteria, processing_fee_info, active) VALUES
(1, 1, 'LOAN-HOME-01', 'ABC Home Advantage Loan', 'HOME', 8.45, 9.25, 500000.00, 50000000.00, 30, 'Salaried or self-employed, age 21-65, minimum monthly income INR 35,000, credit score 700+.', '0.50% of loan amount (max INR 15,000)', TRUE),
(2, 1, 'LOAN-PERS-01', 'ABC Instant Personal Loan', 'PERSONAL', 10.75, 14.50, 50000.00, 2500000.00, 5, 'Salaried with minimum 1 year experience, monthly net income INR 25,000+, credit score 680+.', '1.00% - 1.50% of loan amount', TRUE),
(3, 1, 'LOAN-VEH-01', 'ABC Auto Drive Loan', 'VEHICLE', 8.95, 10.80, 100000.00, 10000000.00, 7, 'Age 21-65, minimum annual income INR 3,00,000, valid KYC documents.', 'Flat INR 2,500', TRUE),
(4, 1, 'LOAN-EDU-01', 'ABC Scholar Education Loan', 'EDUCATION', 8.15, 10.20, 100000.00, 15000000.00, 15, 'Admission confirmation from recognized university in India or abroad with co-applicant.', 'Nil for loans up to INR 20 Lakhs', TRUE)
ON DUPLICATE KEY UPDATE loan_name = VALUES(loan_name);

INSERT INTO bank_accounts_mock (id, tenant_id, customer_id, account_number_masked, account_reference_id, account_type, balance_inr, currency, branch_name, ifsc_code, status) VALUES
(1, 1, 1, 'XXXX-XXXX-4821', 'MOCK-ACCT-1001', 'SAVINGS', 148520.75, 'INR', 'Kukatpally Branch', 'ABCB0001001', 'ACTIVE'),
(2, 1, 2, 'XXXX-XXXX-7394', 'MOCK-ACCT-1002', 'SAVINGS', 64230.00, 'INR', 'Hitech City Branch', 'ABCB0001002', 'ACTIVE')
ON DUPLICATE KEY UPDATE balance_inr = VALUES(balance_inr);

INSERT INTO mock_transactions (id, tenant_id, account_id, txn_ref, txn_type, amount_inr, description, category, balance_after_inr, txn_date) VALUES
(1, 1, 1, 'TXN-DEMO-9001', 'CREDIT', 75000.00, 'Monthly Salary Credit (Demo)', 'SALARY', 152420.75, DATE_SUB(NOW(), INTERVAL 10 DAY)),
(2, 1, 1, 'TXN-DEMO-9002', 'DEBIT', 2400.00, 'Electricity Bill Payment (Demo)', 'UTILITY', 150020.75, DATE_SUB(NOW(), INTERVAL 6 DAY)),
(3, 1, 1, 'TXN-DEMO-9003', 'DEBIT', 1500.00, 'UPI Grocery Transfer (Demo)', 'SHOPPING', 148520.75, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(4, 1, 2, 'TXN-DEMO-9004', 'CREDIT', 52000.00, 'Freelance Payout (Demo)', 'INCOME', 67230.00, DATE_SUB(NOW(), INTERVAL 8 DAY)),
(5, 1, 2, 'TXN-DEMO-9005', 'DEBIT', 3000.00, 'Mobile & Broadband Bill (Demo)', 'UTILITY', 64230.00, DATE_SUB(NOW(), INTERVAL 3 DAY))
ON DUPLICATE KEY UPDATE description = VALUES(description);

INSERT INTO call_consents (id, tenant_id, phone_number, business_type, consent_given, do_not_call, consent_source, notes, consented_at) VALUES
(1, 1, '+919848000101', 'BANKING', TRUE, FALSE, 'WEB_FORM', 'Demo banking callback consent', NOW()),
(2, 1, '+919848000201', 'REAL_ESTATE', TRUE, FALSE, 'PROPERTY_PORTAL', 'Requested 2BHK Kukatpally callback', NOW()),
(3, 1, '+919848000202', 'REAL_ESTATE', TRUE, FALSE, 'EXPERIENCE_CENTER', 'Site visit follow-up consent', NOW()),
(4, 1, '+919848000999', 'REAL_ESTATE', FALSE, TRUE, 'OPT_OUT_REQUEST', 'Customer requested Do-Not-Call', NULL)
ON DUPLICATE KEY UPDATE consent_given = VALUES(consent_given);

INSERT INTO property_leads (id, tenant_id, customer_id, customer_name, phone_number, preferred_location, property_type, budget_min_inr, budget_max_inr, bedrooms, preferred_site_visit_date, requirements, lead_status) VALUES
(1, 1, 3, 'Srinivas Rao', '+919848000201', 'Kukatpally', '2BHK', 5000000.00, 6200000.00, 2, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'East facing preferred near Metro', 'QUALIFIED'),
(2, 1, 4, 'Ananya Reddy', '+919848000202', 'Gachibowli', '3BHK', 10000000.00, 12500000.00, 3, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'Gated community with clubhouse and 2 parking slots', 'SITE_VISIT_SCHEDULED')
ON DUPLICATE KEY UPDATE lead_status = VALUES(lead_status);

INSERT INTO appointments (id, tenant_id, customer_id, property_id, lead_id, business_type, customer_name, phone_number, appointment_date, appointment_time, location, notes, status) VALUES
(1, 1, 4, 4, 2, 'REAL_ESTATE', 'Ananya Reddy', '+919848000202', DATE_ADD(CURDATE(), INTERVAL 2 DAY), '11:00 AM', 'Skyline Towers, Gachibowli', 'Guided 3BHK model flat tour', 'CONFIRMED')
ON DUPLICATE KEY UPDATE status = VALUES(status);

INSERT INTO complaints (id, tenant_id, customer_id, ticket_number, business_type, category, description, priority, status) VALUES
(1, 1, 2, 'CMP-BANK-1001', 'BANKING', 'CARD_SERVICE', 'Debit card contactless limit update request delayed.', 'MEDIUM', 'OPEN')
ON DUPLICATE KEY UPDATE status = VALUES(status);

INSERT INTO call_records (id, tenant_id, call_sid, customer_id, agent_id, customer_phone, business_type, direction, provider, mode_label, language, status, purpose, call_result, started_at, ended_at, duration_seconds) VALUES
(1, 1, 'SIM-DEMO-1001', 1, 1, '+919848000101', 'BANKING', 'INCOMING', 'SIMULATOR', 'MOCK_SIMULATOR', 'te-IN', 'COMPLETED', 'Balance and home loan query', 'Provided loan info and authenticated mock balance', DATE_SUB(NOW(), INTERVAL 3 HOUR), DATE_SUB(NOW(), INTERVAL 175 MINUTE), 215),
(2, 1, 'SIM-DEMO-1002', 3, 2, '+919848000201', 'REAL_ESTATE', 'OUTGOING', 'SIMULATOR', 'MOCK_SIMULATOR', 'te-IN', 'COMPLETED', '2BHK Kukatpally follow-up', 'Shared Green Park Heights & Lakeview Enclave options', DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 116 MINUTE), 184),
(3, 1, 'SIM-DEMO-1003', 4, 2, '+919848000202', 'REAL_ESTATE', 'INCOMING', 'SIMULATOR', 'MOCK_SIMULATOR', 'en-IN', 'COMPLETED', '3BHK Gachibowli site visit', 'Scheduled site visit for Skyline Towers', DATE_SUB(NOW(), INTERVAL 90 MINUTE), DATE_SUB(NOW(), INTERVAL 86 MINUTE), 240),
(4, 1, 'SIM-DEMO-1004', 2, 1, '+919848000102', 'BANKING', 'INCOMING', 'SIMULATOR', 'MOCK_SIMULATOR', 'hi-IN', 'MISSED', 'General support', 'No response / disconnected early', DATE_SUB(NOW(), INTERVAL 45 MINUTE), DATE_SUB(NOW(), INTERVAL 45 MINUTE), 0)
ON DUPLICATE KEY UPDATE status = VALUES(status);

