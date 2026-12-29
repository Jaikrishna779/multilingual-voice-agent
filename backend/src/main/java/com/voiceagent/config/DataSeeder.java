package com.voiceagent.config;

import com.voiceagent.entity.*;
import com.voiceagent.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final BusinessProfileRepository businessProfileRepository;
    private final AiAgentRepository aiAgentRepository;
    private final CustomerRepository customerRepository;
    private final PropertyRepository propertyRepository;
    private final LoanProductRepository loanProductRepository;
    private final BankAccountMockRepository bankAccountMockRepository;
    private final MockTransactionRepository mockTransactionRepository;
    private final CallConsentRepository callConsentRepository;
    private final PropertyLeadRepository propertyLeadRepository;
    private final AppointmentRepository appointmentRepository;
    private final ComplaintRepository complaintRepository;
    private final CallRecordRepository callRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final com.voiceagent.banking.BankingKnowledgeService bankingKnowledgeService;

    public DataSeeder(TenantRepository tenantRepository,
                      RoleRepository roleRepository,
                      UserRepository userRepository,
                      BusinessProfileRepository businessProfileRepository,
                      AiAgentRepository aiAgentRepository,
                      CustomerRepository customerRepository,
                      PropertyRepository propertyRepository,
                      LoanProductRepository loanProductRepository,
                      BankAccountMockRepository bankAccountMockRepository,
                      MockTransactionRepository mockTransactionRepository,
                      CallConsentRepository callConsentRepository,
                      PropertyLeadRepository propertyLeadRepository,
                      AppointmentRepository appointmentRepository,
                      ComplaintRepository complaintRepository,
                      CallRecordRepository callRecordRepository,
                      PasswordEncoder passwordEncoder,
                      com.voiceagent.banking.BankingKnowledgeService bankingKnowledgeService) {
        this.tenantRepository = tenantRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.businessProfileRepository = businessProfileRepository;
        this.aiAgentRepository = aiAgentRepository;
        this.customerRepository = customerRepository;
        this.propertyRepository = propertyRepository;
        this.loanProductRepository = loanProductRepository;
        this.bankAccountMockRepository = bankAccountMockRepository;
        this.mockTransactionRepository = mockTransactionRepository;
        this.callConsentRepository = callConsentRepository;
        this.propertyLeadRepository = propertyLeadRepository;
        this.appointmentRepository = appointmentRepository;
        this.complaintRepository = complaintRepository;
        this.callRecordRepository = callRecordRepository;
        this.passwordEncoder = passwordEncoder;
        this.bankingKnowledgeService = bankingKnowledgeService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Tenant tenant = tenantRepository.findByTenantCode("ABC-PLATFORM").orElseGet(() -> {
            Tenant t = new Tenant();
            t.setTenantCode("ABC-PLATFORM");
            t.setName("ABC Multi-Domain Voice Platform");
            t.setDomainType(Enums.DomainType.MULTI);
            t.setActive(true);
            return tenantRepository.save(t);
        });

        Role adminRole = roleRepository.findByName("ROLE_ADMIN")
                .orElseGet(() -> roleRepository.save(new Role("ROLE_ADMIN", "Full platform administration")));
        Role agentRole = roleRepository.findByName("ROLE_AGENT")
                .orElseGet(() -> roleRepository.save(new Role("ROLE_AGENT", "Human support and sales representative")));
        roleRepository.findByName("ROLE_VIEWER")
                .orElseGet(() -> roleRepository.save(new Role("ROLE_VIEWER", "Read-only analytics viewer")));

        if (!userRepository.existsByUsername("admin")) {
            User admin = new User();
            admin.setTenant(tenant);
            admin.setRole(adminRole);
            admin.setUsername("admin");
            admin.setEmail("admin@voiceagent.local");
            admin.setFullName("Platform Administrator");
            admin.setPasswordHash(passwordEncoder.encode("Admin@123"));
            admin.setActive(true);
            userRepository.save(admin);
            log.info("Seeded default local admin user: admin / Admin@123");
        }

        if (!userRepository.existsByUsername("agent")) {
            User agent = new User();
            agent.setTenant(tenant);
            agent.setRole(agentRole);
            agent.setUsername("agent");
            agent.setEmail("agent@voiceagent.local");
            agent.setFullName("Support Representative");
            agent.setPasswordHash(passwordEncoder.encode("Agent@123"));
            agent.setActive(true);
            userRepository.save(agent);
            log.info("Seeded default local agent user: agent / Agent@123");
        }

        BusinessProfile bankProfile = businessProfileRepository
                .findByTenantIdAndBusinessType(tenant.getId(), Enums.BusinessType.BANKING)
                .orElseGet(() -> {
                    BusinessProfile bp = new BusinessProfile();
                    bp.setTenant(tenant);
                    bp.setBusinessType(Enums.BusinessType.BANKING);
                    bp.setBusinessName("ABC Bank");
                    bp.setTagline("Your Trusted Multilingual Digital Bank");
                    bp.setSupportPhone("+91-40-4000-1000");
                    bp.setSupportEmail("support@abcbank.local");
                    bp.setDefaultLanguage("en-IN");
                    bp.setSupportedLanguages("te-IN,en-IN,hi-IN");
                    bp.setBusinessHours("Mon-Sat 9:30 AM - 4:30 PM IST (AI 24x7)");
                    bp.setTransferPhone("+91-40-4000-1099");
                    bp.setBranchInfoJson("[{\"branch\":\"Kukatpally Branch\",\"address\":\"Road No 2, KPHB Colony, Hyderabad\",\"ifsc\":\"ABCB0001001\",\"hours\":\"9:30 AM - 4:30 PM\"},{\"branch\":\"Hitech City Branch\",\"address\":\"Cyber Towers Lane, Madhapur, Hyderabad\",\"ifsc\":\"ABCB0001002\",\"hours\":\"9:30 AM - 5:00 PM\"},{\"branch\":\"Banjara Hills Branch\",\"address\":\"Road No 12, Banjara Hills, Hyderabad\",\"ifsc\":\"ABCB0001003\",\"hours\":\"9:30 AM - 4:30 PM\"}]");
                    bp.setFaqsJson("[{\"q\":\"What are your customer care hours?\",\"a\":\"Our AI banking assistant is available 24x7. Branch officers are available Monday to Saturday, 9:30 AM to 4:30 PM IST.\"},{\"q\":\"How do I check my account balance?\",\"a\":\"Complete secure authentication through the bank approved verification flow. Never share OTP, ATM PIN, CVV, or passwords over a call.\"},{\"q\":\"How do I register a complaint?\",\"a\":\"Tell our AI assistant about your issue and receive a complaint ticket number immediately.\"}]");
                    bp.setActive(true);
                    return businessProfileRepository.save(bp);
                });

        BusinessProfile reProfile = businessProfileRepository
                .findByTenantIdAndBusinessType(tenant.getId(), Enums.BusinessType.REAL_ESTATE)
                .orElseGet(() -> {
                    BusinessProfile bp = new BusinessProfile();
                    bp.setTenant(tenant);
                    bp.setBusinessType(Enums.BusinessType.REAL_ESTATE);
                    bp.setBusinessName("ABC Properties");
                    bp.setTagline("Verified Homes Across Hyderabad");
                    bp.setSupportPhone("+91-40-4000-2000");
                    bp.setSupportEmail("sales@abcproperties.local");
                    bp.setDefaultLanguage("en-IN");
                    bp.setSupportedLanguages("te-IN,en-IN,hi-IN");
                    bp.setBusinessHours("Daily 9:00 AM - 8:00 PM IST");
                    bp.setTransferPhone("+91-40-4000-2099");
                    bp.setBranchInfoJson("[{\"office\":\"Kukatpally Sales Lounge\",\"address\":\"JNTU Main Road, Kukatpally, Hyderabad\",\"hours\":\"9:00 AM - 8:00 PM\"},{\"office\":\"Gachibowli Experience Center\",\"address\":\"Financial District Road, Gachibowli, Hyderabad\",\"hours\":\"9:30 AM - 7:30 PM\"}]");
                    bp.setFaqsJson("[{\"q\":\"Are all projects RERA approved?\",\"a\":\"Yes, every listed property includes its verified RERA registration ID.\"},{\"q\":\"Can I schedule a free site visit?\",\"a\":\"Yes, share your preferred date and time and we will schedule a guided site visit.\"}]");
                    bp.setActive(true);
                    return businessProfileRepository.save(bp);
                });

        AiAgent bankAgent = aiAgentRepository.findByAgentCode("BANKING-AI-01").orElseGet(() -> {
            AiAgent a = new AiAgent();
            a.setTenant(tenant);
            a.setBusinessProfile(bankProfile);
            a.setAgentCode("BANKING-AI-01");
            a.setName("ABC Bank AI Assistant");
            a.setBusinessType(Enums.BusinessType.BANKING);
            a.setDescription("Handles general banking enquiries, verified mock balance & transactions, loans, branches, complaints, and human transfers.");
            a.setDefaultLanguage("en-IN");
            a.setSupportedLanguages("te-IN,en-IN,hi-IN");
            a.setVoiceName("alloy");
            a.setGreetingEn("Welcome to ABC Bank. I am your AI banking assistant. How can I help you today? You can speak in English, Telugu, or Hindi.");
            a.setGreetingTe("ABC బ్యాంక్‌కు స్వాగతం. నేను మీ AI బ్యాంకింగ్ అసిస్టెంట్‌ను. నేను మీకు ఎలా సహాయం చేయగలను? మీరు తెలుగు, ఇంగ్లీష్ లేదా హిందీలో మాట్లాడవచ్చు.");
            a.setGreetingHi("ABC बैंक में आपका स्वागत है। मैं आपका AI बैंकिंग असिस्टेंट हूँ। मैं आपकी क्या सहायता कर सकता हूँ? आप हिंदी, तेलुगु या अंग्रेज़ी में बात कर सकते हैं।");
            a.setTemperature(new BigDecimal("0.25"));
            a.setMaxTokens(350);
            a.setEnabled(true);
            return aiAgentRepository.save(a);
        });

        AiAgent reAgent = aiAgentRepository.findByAgentCode("REALESTATE-AI-01").orElseGet(() -> {
            AiAgent a = new AiAgent();
            a.setTenant(tenant);
            a.setBusinessProfile(reProfile);
            a.setAgentCode("REALESTATE-AI-01");
            a.setName("ABC Properties AI Assistant");
            a.setBusinessType(Enums.BusinessType.REAL_ESTATE);
            a.setDescription("Handles property search, 1BHK/2BHK/3BHK/villa enquiries, pricing from database, lead capture, site visits, and sales transfers.");
            a.setDefaultLanguage("en-IN");
            a.setSupportedLanguages("te-IN,en-IN,hi-IN");
            a.setVoiceName("nova");
            a.setGreetingEn("Welcome to ABC Properties. I am your AI property assistant. Looking for a 1BHK, 2BHK, 3BHK, or villa? I can assist you in English, Telugu, or Hindi.");
            a.setGreetingTe("ABC ప్రాపర్టీస్‌కు స్వాగతం. నేను మీ AI ప్రాపర్టీ అసిస్టెంట్‌ను. మీరు ఏ ప్రాంతంలో మరియు ఏ రకం ఫ్లాట్ కోసం చూస్తున్నారు?");
            a.setGreetingHi("ABC प्रॉपर्टीज़ में आपका स्वागत है। मैं आपका AI प्रॉपर्टी असिस्टेंट हूँ। आप किस क्षेत्र और किस प्रकार के घर की तलाश कर रहे हैं?");
            a.setTemperature(new BigDecimal("0.35"));
            a.setMaxTokens(350);
            a.setEnabled(true);
            return aiAgentRepository.save(a);
        });

        if (customerRepository.count() == 0) {
            Customer c1 = saveCustomer(tenant, "Ramesh Kumar", "+919848000101", "ramesh.demo@example.local", Enums.BusinessType.BANKING, "te-IN", "Savings account balance and home loan interest query", Enums.LeadStatus.QUALIFIED, true);
            Customer c2 = saveCustomer(tenant, "Priya Sharma", "+919848000102", "priya.demo@example.local", Enums.BusinessType.BANKING, "hi-IN", "Personal loan eligibility and branch timings", Enums.LeadStatus.CONTACTED, true);
            Customer c3 = saveCustomer(tenant, "Srinivas Rao", "+919848000201", "srinivas.demo@example.local", Enums.BusinessType.REAL_ESTATE, "te-IN", "2BHK apartment in Kukatpally around 60 lakhs", Enums.LeadStatus.QUALIFIED, false);
            Customer c4 = saveCustomer(tenant, "Ananya Reddy", "+919848000202", "ananya.demo@example.local", Enums.BusinessType.REAL_ESTATE, "en-IN", "3BHK gated community flat in Gachibowli", Enums.LeadStatus.SITE_VISIT_SCHEDULED, false);
            saveCustomer(tenant, "Vikram Singh", "+919848000203", "vikram.demo@example.local", Enums.BusinessType.REAL_ESTATE, "hi-IN", "Independent villa near Kompally budget 1.6 Cr", Enums.LeadStatus.NEW, false);

            BankAccountMock acct1 = new BankAccountMock();
            acct1.setTenant(tenant);
            acct1.setCustomer(c1);
            acct1.setAccountNumberMasked("XXXX-XXXX-4821");
            acct1.setAccountReferenceId("MOCK-ACCT-1001");
            acct1.setAccountType(Enums.AccountType.SAVINGS);
            acct1.setBalanceInr(new BigDecimal("148520.75"));
            acct1.setCurrency("INR");
            acct1.setBranchName("Kukatpally Branch");
            acct1.setIfscCode("ABCB0001001");
            acct1.setStatus(Enums.AccountStatus.ACTIVE);
            acct1 = bankAccountMockRepository.save(acct1);

            BankAccountMock acct2 = new BankAccountMock();
            acct2.setTenant(tenant);
            acct2.setCustomer(c2);
            acct2.setAccountNumberMasked("XXXX-XXXX-7394");
            acct2.setAccountReferenceId("MOCK-ACCT-1002");
            acct2.setAccountType(Enums.AccountType.SAVINGS);
            acct2.setBalanceInr(new BigDecimal("64230.00"));
            acct2.setCurrency("INR");
            acct2.setBranchName("Hitech City Branch");
            acct2.setIfscCode("ABCB0001002");
            acct2.setStatus(Enums.AccountStatus.ACTIVE);
            acct2 = bankAccountMockRepository.save(acct2);

            saveTxn(tenant, acct1, "TXN-DEMO-9001", Enums.TransactionType.CREDIT, "75000.00", "Monthly Salary Credit (Demo)", "SALARY", "152420.75", 10);
            saveTxn(tenant, acct1, "TXN-DEMO-9002", Enums.TransactionType.DEBIT, "2400.00", "Electricity Bill Payment (Demo)", "UTILITY", "150020.75", 6);
            saveTxn(tenant, acct1, "TXN-DEMO-9003", Enums.TransactionType.DEBIT, "1500.00", "UPI Grocery Transfer (Demo)", "SHOPPING", "148520.75", 2);
            saveTxn(tenant, acct2, "TXN-DEMO-9004", Enums.TransactionType.CREDIT, "52000.00", "Freelance Payout (Demo)", "INCOME", "67230.00", 8);
            saveTxn(tenant, acct2, "TXN-DEMO-9005", Enums.TransactionType.DEBIT, "3000.00", "Mobile & Broadband Bill (Demo)", "UTILITY", "64230.00", 3);

            if (propertyRepository.count() == 0) {
                saveProperty(tenant, "PROP-KUK-101", "Sri Sai Residency 1BHK", "1BHK", 1, 1, 680, "Kukatpally", "3600000.00", "36 Lakhs", Enums.AvailabilityStatus.AVAILABLE, 6, "Lift, Parking, Power Backup, CCTV", "East facing, modular kitchen, ceramic flooring", "P02200001001", "Ready to Move");
                saveProperty(tenant, "PROP-KUK-201", "Green Park Heights 2BHK", "2BHK", 2, 2, 1185, "Kukatpally", "5850000.00", "58.5 Lakhs", Enums.AvailabilityStatus.AVAILABLE, 9, "Clubhouse, Gym, Swimming Pool, 24x7 Security, Covered Parking", "East/West facing, vitrified tiles, UPVC windows", "P02200002001", "Dec 2027");
                saveProperty(tenant, "PROP-KUK-202", "Lakeview Enclave 2BHK", "2BHK", 2, 2, 1240, "Kukatpally", "6200000.00", "62 Lakhs", Enums.AvailabilityStatus.LIMITED, 3, "Park View, Gym, Children Play Area, EV Charging", "Corner flat, granite kitchen platform, solar hot water", "P02200002002", "Ready to Move");
                Property skyline = saveProperty(tenant, "PROP-GAC-301", "Skyline Towers 3BHK", "3BHK", 3, 3, 1790, "Gachibowli", "11500000.00", "1.15 Crore", Enums.AvailabilityStatus.AVAILABLE, 12, "Infinity Pool, Co-working Lounge, Tennis Court, Smart Access", "Italian marble living room, 2 covered parking slots", "P02400003001", "Jun 2028");
                saveProperty(tenant, "PROP-MAD-201", "Cyber Courtyard 2BHK", "2BHK", 2, 2, 1290, "Madhapur", "8400000.00", "84 Lakhs", Enums.AvailabilityStatus.LIMITED, 2, "Rooftop Garden, Gym, Metro Access 600m", "Vastu compliant, teak main door, false ceiling", "P02400002003", "Ready to Move");
                saveProperty(tenant, "PROP-KOM-V01", "Palm Meadows Luxury Villa", "VILLA", 4, 4, 2950, "Kompally", "16500000.00", "1.65 Crore", Enums.AvailabilityStatus.AVAILABLE, 4, "Private Garden, Clubhouse, Jogging Track, 24x7 Security", "G+2 triplex villa, home theatre room, 2-car garage", "P02200004001", "Mar 2028");
                saveProperty(tenant, "PROP-MIY-301", "Sunrise Crest 3BHK", "3BHK", 3, 3, 1620, "Miyapur", "7900000.00", "79 Lakhs", Enums.AvailabilityStatus.AVAILABLE, 7, "Clubhouse, Banquet Hall, Intercom, Solar Fencing", "3 balconies, utility area, piped gas", "P02200003002", "Sep 2027");

                PropertyLead lead1 = new PropertyLead();
                lead1.setTenant(tenant);
                lead1.setCustomer(c3);
                lead1.setCustomerName("Srinivas Rao");
                lead1.setPhoneNumber("+919848000201");
                lead1.setPreferredLocation("Kukatpally");
                lead1.setPropertyType("2BHK");
                lead1.setBudgetMinInr(new BigDecimal("5000000.00"));
                lead1.setBudgetMaxInr(new BigDecimal("6200000.00"));
                lead1.setBedrooms(2);
                lead1.setPreferredSiteVisitDate(LocalDate.now().plusDays(3));
                lead1.setRequirements("East facing preferred near Metro");
                lead1.setLeadStatus(Enums.LeadStatus.QUALIFIED);
                propertyLeadRepository.save(lead1);

                PropertyLead lead2 = new PropertyLead();
                lead2.setTenant(tenant);
                lead2.setCustomer(c4);
                lead2.setCustomerName("Ananya Reddy");
                lead2.setPhoneNumber("+919848000202");
                lead2.setPreferredLocation("Gachibowli");
                lead2.setPropertyType("3BHK");
                lead2.setBudgetMinInr(new BigDecimal("10000000.00"));
                lead2.setBudgetMaxInr(new BigDecimal("12500000.00"));
                lead2.setBedrooms(3);
                lead2.setPreferredSiteVisitDate(LocalDate.now().plusDays(2));
                lead2.setRequirements("Gated community with clubhouse and 2 parking slots");
                lead2.setLeadStatus(Enums.LeadStatus.SITE_VISIT_SCHEDULED);
                lead2 = propertyLeadRepository.save(lead2);

                Appointment appt = new Appointment();
                appt.setTenant(tenant);
                appt.setCustomer(c4);
                appt.setProperty(skyline);
                appt.setLead(lead2);
                appt.setBusinessType(Enums.BusinessType.REAL_ESTATE);
                appt.setCustomerName("Ananya Reddy");
                appt.setPhoneNumber("+919848000202");
                appt.setAppointmentDate(LocalDate.now().plusDays(2));
                appt.setAppointmentTime("11:00 AM");
                appt.setLocation("Skyline Towers, Gachibowli");
                appt.setNotes("Guided 3BHK model flat tour");
                appt.setStatus(Enums.AppointmentStatus.CONFIRMED);
                appointmentRepository.save(appt);
            }

            if (loanProductRepository.count() == 0) {
                saveLoan(tenant, "LOAN-HOME-01", "ABC Home Advantage Loan", Enums.LoanType.HOME, "8.45", "9.25", "500000.00", "50000000.00", 30, "Salaried or self-employed, age 21-65, min monthly income INR 35,000, credit score 700+.", "0.50% of loan amount (max INR 15,000)");
                saveLoan(tenant, "LOAN-PERS-01", "ABC Instant Personal Loan", Enums.LoanType.PERSONAL, "10.75", "14.50", "50000.00", "2500000.00", 5, "Salaried with min 1 yr experience, monthly net income INR 25,000+, credit score 680+.", "1.00% - 1.50% of loan amount");
                saveLoan(tenant, "LOAN-VEH-01", "ABC Auto Drive Loan", Enums.LoanType.VEHICLE, "8.95", "10.80", "100000.00", "10000000.00", 7, "Age 21-65, min annual income INR 3,00,000, valid KYC documents.", "Flat INR 2,500");
                saveLoan(tenant, "LOAN-EDU-01", "ABC Scholar Education Loan", Enums.LoanType.EDUCATION, "8.15", "10.20", "100000.00", "15000000.00", 15, "Admission confirmation from recognized university in India or abroad with co-applicant.", "Nil up to INR 20 Lakhs");
            }

            saveConsent(tenant, "+919848000101", Enums.BusinessType.BANKING, true, false, "WEB_FORM", "Demo banking callback consent");
            saveConsent(tenant, "+919848000201", Enums.BusinessType.REAL_ESTATE, true, false, "PROPERTY_PORTAL", "Requested 2BHK Kukatpally callback");
            saveConsent(tenant, "+919848000202", Enums.BusinessType.REAL_ESTATE, true, false, "EXPERIENCE_CENTER", "Site visit follow-up consent");
            saveConsent(tenant, "+919848000999", Enums.BusinessType.REAL_ESTATE, false, true, "OPT_OUT_REQUEST", "Do-Not-Call registered");

            Complaint comp = new Complaint();
            comp.setTenant(tenant);
            comp.setCustomer(c2);
            comp.setTicketNumber("CMP-BANK-1001");
            comp.setBusinessType(Enums.BusinessType.BANKING);
            comp.setCategory("CARD_SERVICE");
            comp.setDescription("Debit card contactless limit update request delayed.");
            comp.setPriority(Enums.ComplaintPriority.MEDIUM);
            comp.setStatus(Enums.ComplaintStatus.OPEN);
            complaintRepository.save(comp);

            saveCall(tenant, "SIM-DEMO-1001", c1, bankAgent, "+919848000101", Enums.BusinessType.BANKING, Enums.CallDirection.INCOMING, "te-IN", Enums.CallStatus.COMPLETED, "Balance and home loan query", "Provided loan info and authenticated mock balance", 215);
            saveCall(tenant, "SIM-DEMO-1002", c3, reAgent, "+919848000201", Enums.BusinessType.REAL_ESTATE, Enums.CallDirection.OUTGOING, "te-IN", Enums.CallStatus.COMPLETED, "2BHK Kukatpally follow-up", "Shared Green Park Heights & Lakeview Enclave options", 184);
            saveCall(tenant, "SIM-DEMO-1003", c4, reAgent, "+919848000202", Enums.BusinessType.REAL_ESTATE, Enums.CallDirection.INCOMING, "en-IN", Enums.CallStatus.COMPLETED, "3BHK Gachibowli site visit", "Scheduled site visit for Skyline Towers", 240);
            saveCall(tenant, "SIM-DEMO-1004", c2, bankAgent, "+919848000102", Enums.BusinessType.BANKING, Enums.CallDirection.INCOMING, "hi-IN", Enums.CallStatus.MISSED, "General support", "Disconnected early", 0);
        }

        // Idempotently seed open-ended Banking Knowledge Base (works for fresh and existing DBs)
        bankingKnowledgeService.seedDefaultsIfMissing(tenant);
    }

    private Customer saveCustomer(Tenant tenant, String name, String phone, String email, Enums.BusinessType biz, String lang, String req, Enums.LeadStatus status, boolean verified) {
        Customer c = new Customer();
        c.setTenant(tenant);
        c.setFullName(name);
        c.setPhoneNumber(phone);
        c.setEmail(email);
        c.setBusinessCategory(biz);
        c.setPreferredLanguage(lang);
        c.setRequirements(req);
        c.setLeadStatus(status);
        c.setVerifiedForBanking(verified);
        return customerRepository.save(c);
    }

    private void saveTxn(Tenant tenant, BankAccountMock acct, String ref, Enums.TransactionType type, String amount, String desc, String cat, String balAfter, int daysAgo) {
        MockTransaction t = new MockTransaction();
        t.setTenant(tenant);
        t.setAccount(acct);
        t.setTxnRef(ref);
        t.setTxnType(type);
        t.setAmountInr(new BigDecimal(amount));
        t.setDescription(desc);
        t.setCategory(cat);
        t.setBalanceAfterInr(new BigDecimal(balAfter));
        t.setTxnDate(LocalDateTime.now().minusDays(daysAgo));
        mockTransactionRepository.save(t);
    }

    private Property saveProperty(Tenant tenant, String code, String title, String type, int beds, int baths, int sqft, String loc, String price, String display, Enums.AvailabilityStatus status, int units, String amenities, String specs, String rera, String possession) {
        Property p = new Property();
        p.setTenant(tenant);
        p.setPropertyCode(code);
        p.setTitle(title);
        p.setPropertyType(type);
        p.setBedrooms(beds);
        p.setBathrooms(baths);
        p.setAreaSqft(sqft);
        p.setLocation(loc);
        p.setCity("Hyderabad");
        p.setPriceInr(new BigDecimal(price));
        p.setPriceDisplay(display);
        p.setAvailabilityStatus(status);
        p.setUnitsAvailable(units);
        p.setAmenities(amenities);
        p.setSpecifications(specs);
        p.setReraId(rera);
        p.setPossessionDate(possession);
        return propertyRepository.save(p);
    }

    private void saveLoan(Tenant tenant, String code, String name, Enums.LoanType type, String minR, String maxR, String minA, String maxA, int tenure, String elig, String fee) {
        LoanProduct lp = new LoanProduct();
        lp.setTenant(tenant);
        lp.setProductCode(code);
        lp.setLoanName(name);
        lp.setLoanType(type);
        lp.setInterestRateMin(new BigDecimal(minR));
        lp.setInterestRateMax(new BigDecimal(maxR));
        lp.setMinAmountInr(new BigDecimal(minA));
        lp.setMaxAmountInr(new BigDecimal(maxA));
        lp.setMaxTenureYears(tenure);
        lp.setEligibilityCriteria(elig);
        lp.setProcessingFeeInfo(fee);
        lp.setActive(true);
        loanProductRepository.save(lp);
    }

    private void saveConsent(Tenant tenant, String phone, Enums.BusinessType biz, boolean given, boolean dnc, String src, String notes) {
        CallConsent cc = new CallConsent();
        cc.setTenant(tenant);
        cc.setPhoneNumber(phone);
        cc.setBusinessType(biz);
        cc.setConsentGiven(given);
        cc.setDoNotCall(dnc);
        cc.setConsentSource(src);
        cc.setNotes(notes);
        if (given) cc.setConsentedAt(LocalDateTime.now().minusDays(1));
        if (dnc) cc.setOptedOutAt(LocalDateTime.now().minusDays(1));
        callConsentRepository.save(cc);
    }

    private void saveCall(Tenant tenant, String sid, Customer c, AiAgent a, String phone, Enums.BusinessType biz, Enums.CallDirection dir, String lang, Enums.CallStatus status, String purpose, String result, int duration) {
        CallRecord cr = new CallRecord();
        cr.setTenant(tenant);
        cr.setCallSid(sid);
        cr.setCustomer(c);
        cr.setAgent(a);
        cr.setCustomerPhone(phone);
        cr.setBusinessType(biz);
        cr.setDirection(dir);
        cr.setProvider(Enums.TelephonyProviderType.SIMULATOR);
        cr.setModeLabel("MOCK_SIMULATOR");
        cr.setLanguage(lang);
        cr.setStatus(status);
        cr.setPurpose(purpose);
        cr.setCallResult(result);
        cr.setStartedAt(LocalDateTime.now().minusMinutes(duration > 0 ? 60 + duration / 60 : 45));
        cr.setEndedAt(LocalDateTime.now().minusMinutes(60));
        cr.setDurationSeconds(duration);
        callRecordRepository.save(cr);
    }
}

