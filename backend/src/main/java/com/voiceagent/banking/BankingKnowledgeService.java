package com.voiceagent.banking;

import com.voiceagent.dto.ApiDtos.BankingKnowledgeRequest;
import com.voiceagent.entity.BankingKnowledgeEntry;
import com.voiceagent.entity.Tenant;
import com.voiceagent.exception.BadRequestException;
import com.voiceagent.exception.ResourceNotFoundException;
import com.voiceagent.repository.BankingKnowledgeRepository;
import com.voiceagent.repository.TenantRepository;
import com.voiceagent.service.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class BankingKnowledgeService {

    public static final List<String> CATEGORIES = List.of(
            "ACCOUNTS", "CARDS", "DIGITAL_BANKING", "LOANS",
            "CREDIT_SCORE", "DEPOSITS", "TRANSACTIONS", "BANK_SERVICES", "SECURITY"
    );

    private static final Pattern SPLIT_NON_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "is", "are", "was", "were", "a", "an", "of", "in", "on", "to", "for", "with", "and", "or",
            "my", "your", "our", "me", "i", "we", "you", "it", "this", "that", "can", "could", "will", "would",
            "how", "what", "when", "where", "why", "which", "please", "tell", "about", "want", "need", "know",
            "give", "do", "does", "did", "have", "has", "if", "am", "from", "by", "at", "be", "bank", "abc",
            "నా", "నేను", "మీ", "నాకు", "కావాలి", "ఉందా", "ఉంది", "ఏమిటి", "ఎలా", "చెప్పండి", "చెప్తారా", "గురించి", "తెలుసుకోవచ్చా",
            "mera", "meri", "mere", "mujhe", "kya", "hai", "hain", "kaise", "batao", "bataiye", "chahiye", "ke", "ka", "ki", "ko", "mein",
            "मेरा", "मेरी", "मुझे", "क्या", "है", "कैसे", "बताएं", "बताइए", "चाहिए", "के", "का", "की", "को", "में"
    );

    public record ScoredEntry(BankingKnowledgeEntry entry, int score) {}

    private final BankingKnowledgeRepository repository;
    private final TenantRepository tenantRepository;
    private final AuditService auditService;

    public BankingKnowledgeService(BankingKnowledgeRepository repository,
                                   TenantRepository tenantRepository,
                                   AuditService auditService) {
        this.repository = repository;
        this.tenantRepository = tenantRepository;
        this.auditService = auditService;
    }

    public List<BankingKnowledgeEntry> listAll(Long tenantId, String category, String query) {
        List<BankingKnowledgeEntry> base = (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category))
                ? repository.findByTenantIdAndCategoryIgnoreCaseOrderByTitleAsc(tenantId, category.trim())
                : repository.findByTenantIdOrderByCategoryAscTitleAsc(tenantId);
        if (query == null || query.isBlank()) return base;
        String lower = query.trim().toLowerCase(Locale.ROOT);
        return base.stream()
                .filter(e -> containsLower(e.getTitle(), lower)
                        || containsLower(e.getTopicKey(), lower)
                        || containsLower(e.getKeywords(), lower)
                        || containsLower(e.getContentEn(), lower)
                        || containsLower(e.getContentTe(), lower)
                        || containsLower(e.getContentHi(), lower))
                .toList();
    }

    public List<ScoredEntry> searchRelevant(Long tenantId, String query, int maxResults) {
        if (query == null || query.isBlank()) return List.of();
        List<BankingKnowledgeEntry> enabled = repository.findByTenantIdAndEnabledTrueOrderByCategoryAscTitleAsc(tenantId);
        if (enabled.isEmpty()) return List.of();

        String lowerQuery = query.toLowerCase(Locale.ROOT).trim();
        Set<String> tokens = tokenize(lowerQuery);

        List<ScoredEntry> scored = new ArrayList<>();
        for (BankingKnowledgeEntry entry : enabled) {
            int score = scoreEntry(entry, lowerQuery, tokens);
            if (score >= 4) {
                scored.add(new ScoredEntry(entry, score));
            }
        }
        scored.sort(Comparator.comparingInt(ScoredEntry::score).reversed()
                .thenComparing(se -> se.entry().getTitle()));
        return scored.stream().limit(Math.max(1, maxResults)).toList();
    }

    @Transactional
    public BankingKnowledgeEntry create(Long tenantId, BankingKnowledgeRequest req) {
        String topicKey = req.topicKey().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
        if (repository.findByTenantIdAndTopicKey(tenantId, topicKey).isPresent()) {
            throw new BadRequestException("Knowledge entry already exists for topicKey: " + topicKey);
        }
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found: " + tenantId));

        BankingKnowledgeEntry e = new BankingKnowledgeEntry();
        e.setTenant(tenant);
        e.setTopicKey(topicKey);
        applyRequest(e, req);
        BankingKnowledgeEntry saved = repository.save(e);
        auditService.log("KNOWLEDGE_ENTRY_CREATED", "BANKING_KNOWLEDGE", saved.getTopicKey(), "BANKING",
                "Created KB entry '" + saved.getTitle() + "' in category " + saved.getCategory());
        return saved;
    }

    @Transactional
    public BankingKnowledgeEntry update(Long tenantId, Long id, BankingKnowledgeRequest req) {
        BankingKnowledgeEntry e = repository.findById(id)
                .filter(item -> item.getTenant().getId().equals(tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Knowledge entry not found: " + id));
        if (req.topicKey() != null && !req.topicKey().isBlank()) {
            String normalized = req.topicKey().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
            if (!normalized.equals(e.getTopicKey())) {
                if (repository.findByTenantIdAndTopicKey(tenantId, normalized).isPresent()) {
                    throw new BadRequestException("Knowledge entry already exists for topicKey: " + normalized);
                }
                e.setTopicKey(normalized);
            }
        }
        applyRequest(e, req);
        BankingKnowledgeEntry saved = repository.save(e);
        auditService.log("KNOWLEDGE_ENTRY_UPDATED", "BANKING_KNOWLEDGE", saved.getTopicKey(), "BANKING",
                "Updated KB entry '" + saved.getTitle() + "' (enabled=" + saved.getEnabled() + ")");
        return saved;
    }

    @Transactional
    public void delete(Long tenantId, Long id) {
        BankingKnowledgeEntry e = repository.findById(id)
                .filter(item -> item.getTenant().getId().equals(tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Knowledge entry not found: " + id));
        repository.delete(e);
        auditService.log("KNOWLEDGE_ENTRY_DELETED", "BANKING_KNOWLEDGE", e.getTopicKey(), "BANKING",
                "Deleted KB entry '" + e.getTitle() + "'");
    }

    public String getLocalizedContent(BankingKnowledgeEntry entry, String lang) {
        if ("te-IN".equals(lang) && entry.getContentTe() != null && !entry.getContentTe().isBlank()) {
            return entry.getContentTe();
        }
        if ("hi-IN".equals(lang) && entry.getContentHi() != null && !entry.getContentHi().isBlank()) {
            return entry.getContentHi();
        }
        return entry.getContentEn();
    }

    private void applyRequest(BankingKnowledgeEntry e, BankingKnowledgeRequest req) {
        String cat = req.category().trim().toUpperCase(Locale.ROOT);
        e.setCategory(CATEGORIES.contains(cat) ? cat : "BANK_SERVICES");
        e.setTitle(req.title().trim());
        e.setKeywords(req.keywords() != null ? req.keywords().trim() : "");
        e.setContentEn(req.contentEn().trim());
        e.setContentTe(req.contentTe() != null && !req.contentTe().isBlank() ? req.contentTe().trim() : req.contentEn().trim());
        e.setContentHi(req.contentHi() != null && !req.contentHi().isBlank() ? req.contentHi().trim() : req.contentEn().trim());
        e.setSourceLabel(req.sourceLabel() != null && !req.sourceLabel().isBlank()
                ? req.sourceLabel().trim().toUpperCase(Locale.ROOT)
                : "STANDARD_BANKING_PROCEDURE");
        e.setRequiresAuth(Boolean.TRUE.equals(req.requiresAuth()));
        e.setRequiresBranchConfirmation(Boolean.TRUE.equals(req.requiresBranchConfirmation()));
        e.setEnabled(req.enabled() == null || req.enabled());
    }

    private int scoreEntry(BankingKnowledgeEntry entry, String lowerQuery, Set<String> tokens) {
        int score = 0;
        String kwRaw = entry.getKeywords() != null ? entry.getKeywords().toLowerCase(Locale.ROOT) : "";
        String[] phrases = kwRaw.split(",");
        for (String rawPhrase : phrases) {
            String phrase = rawPhrase.trim();
            if (phrase.length() < 2) continue;
            if (lowerQuery.contains(phrase)) {
                score += phrase.contains(" ") ? 10 : (phrase.length() >= 5 ? 6 : 4);
            } else if (phrase.length() >= 4) {
                for (String token : tokens) {
                    if (token.length() >= 4 && (phrase.equals(token) || phrase.startsWith(token) || token.startsWith(phrase))) {
                        score += 3;
                        break;
                    }
                }
            }
        }
        String titleLower = entry.getTitle() != null ? entry.getTitle().toLowerCase(Locale.ROOT) : "";
        for (String token : tokens) {
            if (token.length() >= 4 && titleLower.contains(token)) {
                score += 3;
            }
        }
        return score;
    }

    private Set<String> tokenize(String lowerQuery) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : SPLIT_NON_WORD.split(lowerQuery)) {
            if (part.length() >= 2 && !STOP_WORDS.contains(part)) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private boolean containsLower(String field, String lower) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(lower);
    }

    @Transactional
    public void seedDefaultsIfMissing(Tenant tenant) {
        List<SeedItem> items = buildDefaultEntries();
        for (SeedItem item : items) {
            if (repository.findByTenantIdAndTopicKey(tenant.getId(), item.topicKey()).isEmpty()) {
                BankingKnowledgeEntry e = new BankingKnowledgeEntry();
                e.setTenant(tenant);
                e.setCategory(item.category());
                e.setTopicKey(item.topicKey());
                e.setTitle(item.title());
                e.setKeywords(item.keywords());
                e.setContentEn(item.en());
                e.setContentTe(item.te());
                e.setContentHi(item.hi());
                e.setSourceLabel(item.sourceLabel());
                e.setRequiresAuth(item.requiresAuth());
                e.setRequiresBranchConfirmation(item.requiresBranchConfirmation());
                e.setEnabled(true);
                repository.save(e);
            }
        }
    }

    private record SeedItem(
            String category, String topicKey, String title, String keywords,
            String en, String te, String hi,
            String sourceLabel, boolean requiresAuth, boolean requiresBranchConfirmation
    ) {}

    private List<SeedItem> buildDefaultEntries() {
        return List.of(
                // === A. BANK ACCOUNTS ===
                new SeedItem("ACCOUNTS", "ACC_SAVINGS", "Savings Account Overview",
                        "savings account,saving account,sb account,savings interest,సేవింగ్స్ ఖాతా,సేవింగ్స్ అకౌంట్,పొదుపు ఖాతా,बचत खाता,सेविंग्स अकाउंट",
                        "A savings account is for everyday deposits, withdrawals, UPI, debit cards, and earning interest on idle funds. Exact ABC Bank savings interest rates and slab rules should be confirmed at your branch or official bank website.",
                        "సేవింగ్స్ ఖాతా రోజువారీ డిపాజిట్లు, ఉపసంహరణలు, UPI, డెబిట్ కార్డ్ మరియు వడ్డీ పొందడానికి ఉపయోగపడుతుంది. ABC బ్యాంక్ ఖచ్చితమైన సేవింగ్స్ వడ్డీ రేట్లను మీ బ్రాంచ్ లేదా అధికారిక వెబ్‌సైట్‌లో నిర్ధారించుకోండి.",
                        "बचत खाता रोजमर्रा के जमा, निकासी, UPI, डेबिट कार्ड और ब्याज कमाने के लिए होता है। ABC बैंक की सटीक बचत ब्याज दरें अपनी शाखा या आधिकारिक वेबसाइट से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("ACCOUNTS", "ACC_CURRENT", "Current Account Overview",
                        "current account,business account,company account,overdraft,కరెంట్ ఖాతా,కరెంట్ అకౌంట్,బిజినెస్ ఖాతా,चालू खाता,करंट अकाउंट",
                        "Current accounts are designed for businesses, traders, and professionals who need frequent daily transactions without typical savings withdrawal caps. They usually do not pay interest; exact minimum balance and charges should be confirmed at an ABC Bank branch.",
                        "కరెంట్ ఖాతా వ్యాపారవేత్తలు మరియు తరచుగా లావాదేవీలు చేసే సంస్థల కోసం ఉద్దేశించబడింది. దీనికి సాధారణంగా వడ్డీ ఉండదు; కనీస బ్యాలెన్స్ మరియు చార్జీలను ABC బ్యాంక్ బ్రాంచ్‌లో నిర్ధారించండి.",
                        "चालू खाता व्यवसायों और अधिक दैनिक लेन-देन करने वालों के लिए है। इसमें आमतौर पर ब्याज नहीं मिलता; न्यूनतम बैलेंस और शुल्क ABC बैंक शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("ACCOUNTS", "ACC_SALARY", "Salary Account",
                        "salary account,corporate salary,zero balance salary,జీతం ఖాతా,సాలరీ అకౌంట్,సాలరీ ఖాతా,सैलरी अकाउंट,वेतन खाता",
                        "Salary accounts are typically opened through an employer tie-up and often offer zero-balance privileges while salary credits continue. If salary is not credited for consecutive months, banks may convert it to a standard savings account; confirm ABC Bank terms with your branch.",
                        "సాలరీ ఖాతాలు సాధారణంగా ఉద్యోగ సంస్థ ద్వారా తెరవబడతాయి మరియు జీతం జమ అవుతున్నంత వరకు జీరో-బ్యాలెన్స్ సౌకర్యం ఉండవచ్చు. ఖచ్చితమైన ABC బ్యాంక్ నియమాలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "सैलरी अकाउंट आमतौर पर नियोक्ता के माध्यम से खुलता है और वेतन आते रहने तक जीरो-बैलेंस सुविधा मिल सकती है। सटीक ABC बैंक शर्तें शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("ACCOUNTS", "ACC_ZERO_BALANCE_MIN_BAL", "Zero-Balance & Minimum Balance Rules",
                        "zero balance,bsbda,basic savings,minimum balance,min balance,amb,mab,penalty,జీరో బ్యాలెన్స్,కనీస బ్యాలెన్స్,మినిమమ్ బ్యాలెన్స్,जीरो बैलेंस,न्यूनतम बैलेंस,मिनिमम बैलेंस",
                        "Under RBI guidelines, Basic Savings Bank Deposit Accounts (BSBDA) require zero minimum balance and provide basic free withdrawals and debit card services. Regular savings/current accounts may have Monthly Average Balance (MAB) rules; exact ABC Bank MAB amounts and charges must be confirmed at the branch.",
                        "RBI నిబంధనల ప్రకారం బేసిక్ సేవింగ్స్ ఖాతా (BSBDA) కు కనీస బ్యాలెన్స్ అవసరం లేదు. సాధారణ ఖాతాలకు నెలవారీ సగటు బ్యాలెన్స్ నియమాలు ఉండవచ్చు; ABC బ్యాంక్ ఖచ్చితమైన మొత్తం మరియు జరిమానాలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "RBI दिशानिर्देशों के अनुसार बेसिक सेविंग्स अकाउंट (BSBDA) में न्यूनतम बैलेंस की आवश्यकता नहीं होती। सामान्य खातों के लिए ABC बैंक का सटीक न्यूनतम बैलेंस और शुल्क शाखा से पुष्टि करें।",
                        "RBI_GUIDANCE", false, true),

                new SeedItem("ACCOUNTS", "ACC_OPENING", "How to Open a Bank Account",
                        "open account,new account,account opening,create account,khata kholna,ఖాతా తెరవడం,కొత్త ఖాతా,అకౌంట్ ఓపెన్,खाता खोलना,नया खाता",
                        "To open a new bank account in India, visit a branch or official digital onboarding channel with valid KYC documents such as Aadhaar or Passport/Voter ID/Driving Licence (OVD), PAN card (or Form 60), and a passport-size photograph. Exact ABC Bank onboarding availability should be confirmed with the branch.",
                        "కొత్త బ్యాంక్ ఖాతా తెరవడానికి చెల్లుబాటు అయ్యే KYC పత్రాలు (ఆధార్/పాస్‌పోర్ట్/డ్రైవింగ్ లైసెన్స్), PAN కార్డ్ (లేదా ఫారం 60) మరియు ఫోటోతో బ్రాంచ్ లేదా అధికారిక డిజిటల్ ఛానెల్‌ను సంప్రదించండి.",
                        "नया बैंक खाता खोलने के लिए वैध KYC दस्तावेज़ (आधार/पासपोर्ट/वोटर आईडी/ड्राइविंग लाइसेंस), PAN कार्ड (या फॉर्म 60) और फोटो लेकर शाखा या आधिकारिक डिजिटल चैनल पर जाएं।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("ACCOUNTS", "ACC_CLOSURE", "Account Closure Procedure",
                        "close account,account closure,delete account,shut account,ఖాతా మూసివేత,అకౌంట్ క్లోజ్,खाता बंद,अकाउंट क्लोज",
                        "To close an account, submit an account closure request at your home branch, return unused cheque leaves/debit card if requested, settle any pending dues, and withdraw or transfer the remaining balance. Confirm any ABC Bank closure fee rules with the branch before closing.",
                        "ఖాతా మూసివేయడానికి మీ హోమ్ బ్రాంచ్‌లో అభ్యర్థన సమర్పించండి, మిగిలిన బ్యాలెన్స్‌ను బదిలీ చేయండి, పెండింగ్ బకాయిలు చెల్లించండి మరియు అవసరమైన కార్డ్/చెక్ బుక్ తిరిగి ఇవ్వండి.",
                        "खाता बंद करने के लिए अपनी होम शाखा में अनुरोध जमा करें, बकाया भुगतान करें, शेष राशि ट्रांसफर करें और लागू होने पर डेबिट कार्ड/चेक बुक जमा करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("ACCOUNTS", "ACC_KYC", "KYC & Re-KYC Requirements",
                        "kyc,re-kyc,rekyc,update kyc,video kyc,aadhaar pan link,కేవైసీ,రీ-కేవైసీ,केवाईसी,री-केवाईसी",
                        "KYC (Know Your Customer) verifies your identity and address using an Officially Valid Document (Aadhaar, Passport, Voter ID, Driving Licence, or NREGA job card) plus PAN/Form 60. Banks periodically ask for Re-KYC; never share OTPs or documents over unverified phone calls or links.",
                        "KYC అంటే మీ గుర్తింపు మరియు చిరునామాను ఆధార్, పాస్‌పోర్ట్, ఓటర్ ID లేదా డ్రైవింగ్ లైసెన్స్ మరియు PAN/ఫారం 60 ద్వారా ధృవీకరించడం. బ్యాంకులు సమయానుసారం Re-KYC అడుగుతాయి; అనుమానాస్పద లింక్‌లు లేదా కాల్స్‌లో OTP/పత్రాలు ఎప్పుడూ పంపకండి.",
                        "KYC आपकी पहचान और पते का सत्यापन है जो आधार, पासपोर्ट, वोटर आईडी या ड्राइविंग लाइसेंस तथा PAN/फॉर्म 60 से होता है। अनधिकृत कॉल या लिंक पर कभी भी OTP या दस्तावेज़ साझा न करें।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("ACCOUNTS", "ACC_NOMINEE", "Nominee Registration & Update",
                        "nominee,nomination,add nominee,change nominee,నామినీ,నామినేషన్,नॉमिनी,नॉमिनेशन",
                        "You can add, view, or update a nominee for savings, current, FD, RD, or locker accounts through official internet banking, mobile banking, or by submitting Form DA-1/DA-2/DA-3 at an ABC Bank branch. Adding a nominee makes claim settlement simpler for your family.",
                        "సేవింగ్స్, కరెంట్, FD, RD ఖాతాలకు మీరు అధికారిక నెట్ బ్యాంకింగ్, మొబైల్ యాప్ లేదా ABC బ్యాంక్ బ్రాంచ్‌లో నామినీని జతచేయవచ్చు లేదా మార్చవచ్చు. ఇది క్లెయిమ్ ప్రక్రియను సులభతరం చేస్తుంది.",
                        "आप आधिकारिक नेट बैंकिंग, मोबाइल ऐप या ABC बैंक शाखा में फॉर्म जमा करके बचत, चालू, FD या RD खाते में नॉमिनी जोड़ या बदल सकते हैं।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("ACCOUNTS", "ACC_MOBILE_ADDRESS_UPDATE", "Mobile Number & Address Update",
                        "mobile number update,change phone,change mobile,address update,change address,email update,మొబైల్ నంబర్ మార్చడం,ఫోన్ నంబర్ మార్చాలి,చిరునామా మార్చడం,అడ్రస్ అప్డేట్,मोबाइल नंबर बदलना,पता बदलना,एड्रेस अपडेट",
                        "To update your registered mobile number or communication address, visit your ABC Bank branch with valid identity/address proof or use the bank's authenticated mobile/internet banking service where available. For security, phone AI assistants cannot directly change your mobile number or address.",
                        "రిజిస్టర్డ్ మొబైల్ నంబర్ లేదా చిరునామా మార్చడానికి చెల్లుబాటు అయ్యే గుర్తింపు/చిరునామా ఆధారాలతో ABC బ్యాంక్ బ్రాంచ్‌ను సందర్శించండి లేదా అధికారిక యాప్‌ను ఉపయోగించండి. భద్రత దృష్ట్యా AI కాల్ ద్వారా నేరుగా మార్చలేము.",
                        "रजिस्टर्ड मोबाइल नंबर या पता बदलने के लिए वैध पहचान/पता प्रमाण के साथ ABC बैंक शाखा जाएं या आधिकारिक ऐप/नेट बैंकिंग का उपयोग करें। सुरक्षा कारणों से AI कॉल पर यह सीधे नहीं बदला जा सकता।",
                        "STANDARD_BANKING_PROCEDURE", false, false),

                // === B. DEBIT AND CREDIT CARDS ===
                new SeedItem("CARDS", "CARD_DEBIT_OVERVIEW", "Debit Card / ATM Card Services",
                        "debit card,atm card,debit card features,atm withdrawal,డెబిట్ కార్డ్,ఏటీఎం కార్డ్,ఏటిఎం,डेबिट कार्ड,एटीएम कार्ड",
                        "Debit/ATM cards draw funds directly from your linked bank account for ATM cash withdrawals, POS shopping, and online payments. You can manage domestic/international usage and daily limits via official mobile/internet banking. Exact ABC Bank card variants and annual charges should be confirmed at your branch.",
                        "డెబిట్/ATM కార్డ్ ద్వారా మీ ఖాతా నుండే నేరుగా నగదు ఉపసంహరణ, షాపింగ్ మరియు ఆన్‌లైన్ చెల్లింపులు చేయవచ్చు. రోజువారీ పరిమితులను అధికారిక యాప్‌లో మార్చుకోవచ్చు. ABC బ్యాంక్ కార్డ్ రకాలు, చార్జీలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "डेबिट/एटीएम कार्ड आपके बैंक खाते से सीधे नकदी निकासी, शॉपिंग और ऑनलाइन भुगतान की सुविधा देता है। दैनिक सीमाएं आधिकारिक ऐप से नियंत्रित की जा सकती हैं। ABC बैंक के शुल्क शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("CARDS", "CARD_CREDIT_OVERVIEW", "Credit Card Overview",
                        "credit card,credit limit,bill due date,minimum due,reward points,క్రెడిట్ కార్డ్,క్రెడిట్ లిమిట్,बकाया,क्रेडिट कार्ड,क्रेडिट लिमिट",
                        "A credit card lets you borrow up to an approved limit and repay by the monthly billing due date. Paying the full total amount due avoids high revolving interest charges; paying only minimum due attracts interest. Confirm ABC Bank credit card eligibility, interest, and annual fees with a branch officer.",
                        "క్రెడిట్ కార్డ్‌తో మంజూరైన పరిమితి వరకు ఖర్చు చేసి బిల్లు తేదీలోపు చెల్లించవచ్చు. పూర్తి మొత్తం చెల్లిస్తే వడ్డీ పడదు; మినిమమ్ డ్యూ మాత్రమే చెల్లిస్తే వడ్డీ పడుతుంది. ABC బ్యాంక్ కార్డ్ వివరాలు మరియు ఫీజులను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "क्रेडिट कार्ड से स्वीकृत सीमा तक खर्च करके बिल तिथि से पहले भुगतान किया जा सकता है। पूरी राशि चुकाने से ब्याज से बचा जा सकता है। ABC बैंक की पात्रता और शुल्क शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("CARDS", "CARD_BLOCK_LOST", "Blocking a Lost or Stolen Card",
                        "block card,lost card,lost my debit card,lost my credit card,block it,stolen card,freeze card,hotlist,stop card,card poyindi,కార్డ్ పోయింది,కార్డ్ బ్లాక్,డెబిట్ కార్డ్ బ్లాక్,कार्ड खो गया,कार्ड ब्लॉक,कार्ड चोरी",
                        "If your debit or credit card is lost, stolen, or compromised, block it immediately using the official ABC Bank mobile app, internet banking, or official 24x7 customer care helpline. Never share your card number, CVV, PIN, or OTP during a call. I can also register a high-priority complaint ticket or connect you to a bank officer right away.",
                        "మీ డెబిట్ లేదా క్రెడిట్ కార్డ్ పోయినా లేదా దొంగిలించబడినా వెంటనే అధికారిక యాప్, నెట్ బ్యాంకింగ్ లేదా 24x7 హెల్ప్‌లైన్ ద్వారా బ్లాక్ చేయండి. కాల్‌లో కార్డ్ నంబర్, CVV, PIN లేదా OTP ఎప్పుడూ చెప్పకండి. నేను వెంటనే హై-ప్రయారిటీ టికెట్ నమోదు చేయగలను లేదా అధికారికి కలుపుతాను.",
                        "यदि आपका डेबिट या क्रेडिट कार्ड खो गया या चोरी हो गया है, तो तुरंत आधिकारिक ऐप, नेट बैंकिंग या 24x7 हेल्पलाइन से उसे ब्लॉक करें। कॉल पर कभी कार्ड नंबर, CVV, PIN या OTP साझा न करें। मैं तुरंत शिकायत दर्ज कर सकता हूँ या अधिकारी से जोड़ सकता हूँ।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("CARDS", "CARD_ACTIVATE_REPLACE", "Card Activation & Replacement",
                        "activate card,activate my new,replacement credit card,replacement debit card,new card activation,card replacement,damaged card,expired card,card renew,కార్డ్ యాక్టివేషన్,కొత్త కార్డ్,కార్డ్ రీప్లేస్‌మెంట్,कार्ड एक्टिवेट,कार्ड रिप्लेसमेंट,खराब कार्ड",
                        "New or replacement debit/credit cards can be activated through the bank's official mobile app, internet banking, or ATM green-PIN flow after identity verification. If a card is damaged or expired, request a replacement via the app or branch; confirm ABC Bank replacement fees before applying.",
                        "కొత్త లేదా రీప్లేస్‌మెంట్ కార్డ్‌ను అధికారిక యాప్, నెట్ బ్యాంకింగ్ లేదా ATM గ్రీన్-పిన్ ద్వారా యాక్టివేట్ చేసుకోవచ్చు. కార్డ్ పాడైనా లేదా గడువు ముగిసినా యాప్ లేదా బ్రాంచ్‌లో రీప్లేస్‌మెంట్ అభ్యర్థించండి.",
                        "नए या रिप्लेसमेंट कार्ड को आधिकारिक ऐप, नेट बैंकिंग या ATM ग्रीन-पिन से सक्रिय करें। क्षतिग्रस्त या समाप्त कार्ड के लिए ऐप या शाखा से नया कार्ड मंगवाएं।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("CARDS", "CARD_PIN_PROCEDURE", "Card PIN Generation / Reset Procedure",
                        "pin generation,generate pin,generate a new atm pin,new atm pin,atm pin,green pin,set pin,reset pin,forgot pin,change atm pin,పిన్ సెట్,ఏటీఎం పిన్ మార్చడం,గ్రీన్ పిన్,पिन जनरेट,एटीएम पिन बदलना,ग्रीन पिन",
                        "Never tell your ATM PIN to anyone, including bank staff or AI assistants. To generate or reset your PIN safely, use Green PIN at an official bank ATM, the official mobile banking app, or internet banking. If you suspect someone knows your PIN, change it immediately via official channels.",
                        "మీ ATM PIN ను ఎప్పుడూ ఎవరికీ చెప్పకండి. కొత్త PIN సెట్ చేయడానికి లేదా మార్చడానికి అధికారిక బ్యాంక్ ATM లో గ్రీన్ పిన్, అధికారిక మొబైల్ యాప్ లేదా నెట్ బ్యాంకింగ్ మాత్రమే ఉపయోగించండి.",
                        "अपना ATM PIN कभी किसी को न बताएं। सुरक्षित रूप से नया पिन बनाने या बदलने के लिए केवल आधिकारिक ATM (ग्रीन पिन), मोबाइल ऐप या नेट बैंकिंग का उपयोग करें।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("CARDS", "CARD_LIMITS_INTL", "Card Limits & International Transactions",
                        "card limit,daily limit,atm limit,international transaction,forex,online limit,contactless,tap and pay,కార్డ్ లిమిట్,ఇంటర్నేషనల్ లావాదేవీ,అంతర్జాతీయ,कार्ड लिमिट,इंटरनेशनल ट्रांजैक्शन,विदेशी भुगतान",
                        "Per RBI card tokenization and channel-control rules, new cards start with domestic ATM/POS enabled while online, contactless, and international transactions can be toggled on or off in official banking apps with custom spending limits. Confirm ABC Bank forex markup charges with your branch before travelling abroad.",
                        "RBI నియమాల ప్రకారం ఆన్‌లైన్, కాంటాక్ట్‌లెస్ మరియు అంతర్జాతీయ లావాదేవీలను అధికారిక యాప్‌లో మీరే ఆన్/ఆఫ్ చేసి రోజువారీ పరిమితి పెట్టుకోవచ్చు. విదేశీ ప్రయాణానికి ముందు ABC బ్యాంక్ ఫారెక్స్ చార్జీలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "RBI नियमों के अनुसार ऑनलाइन, कॉन्टैक्टलेस और अंतरराष्ट्रीय लेन-देन को आधिकारिक ऐप से चालू/बंद और सीमित किया जा सकता है। विदेश यात्रा से पहले ABC बैंक का फॉरेक्स शुल्क शाखा से पुष्टि करें।",
                        "RBI_GUIDANCE", false, true),

                // === C. DIGITAL BANKING ===
                new SeedItem("DIGITAL_BANKING", "DIG_UPI_APPS", "UPI, Google Pay & PhonePe Support",
                        "upi,google pay,gpay,phonepe,receive refunds,without entering pin,without pin,paytm,bhim,upi pin,qr code,collect request,యూపీఐ,గూగుల్ పే,ఫోన్ పే,జీపే,यूपीआई,गूगल पे,फोनपे,भीम",
                        "UPI (Unified Payments Interface) supports instant 24x7 bank-to-bank transfers via apps like Google Pay, PhonePe, BHIM, or bank apps. Remember: you only enter your UPI PIN to SEND money, never to receive money or claim cashback/refunds. Never share your UPI PIN or scan unknown QR codes.",
                        "UPI ద్వారా గూగుల్ పే, ఫోన్ పే, BHIM వంటి యాప్‌లతో 24x7 తక్షణ డబ్బు బదిలీ చేయవచ్చు. ముఖ్య గమనిక: డబ్బు పంపడానికి మాత్రమే UPI PIN అవసరం; డబ్బు పొందడానికి లేదా రీఫండ్ కోసం ఎప్పుడూ PIN కొట్టకండి.",
                        "UPI से Google Pay, PhonePe, BHIM जैसे ऐप्स द्वारा 24x7 तुरंत पैसे भेज सकते हैं। ध्यान रखें: UPI PIN केवल पैसे भेजने के लिए लगता है, पैसे प्राप्त करने या रिफंड के लिए कभी नहीं।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("DIGITAL_BANKING", "DIG_FAILED_PENDING_REFUND", "Failed or Pending Digital / UPI Transactions & Refunds",
                        "failed transaction,pending transaction,money deducted,debited not credited,upi failed,refund,auto reversal,t+1,t+5,డబ్బు కట్ అయింది,ఫెయిల్డ్ లావాదేవీ,పెండింగ్,రీఫండ్,पैसे कट गए,फेल ट्रांजैक्शन,पेंडिंग,रिफंड",
                        "Under RBI auto-reversal norms, failed UPI/IMPS/ATM debits are typically auto-reversed within T+1 working day (T+5 for certain ATM/POS failures). If funds are not reversed within the timeline, note the UTR/transaction reference and raise a complaint ticket so the bank can track and escalate it.",
                        "RBI నియమాల ప్రకారం ఫెయిల్ అయిన UPI/IMPS/ATM లావాదేవీల డబ్బు సాధారణంగా T+1 పని దినంలో (కొన్ని ATM/POS కేసులలో T+5 లో) ఆటోమేటిక్‌గా తిరిగి జమ అవుతుంది. అలా రాకపోతే UTR నంబర్‌తో ఫిర్యాదు నమోదు చేయండి.",
                        "RBI नियमों के अनुसार विफल UPI/IMPS/ATM कटौती सामान्यतः T+1 कार्य दिवस में (कुछ ATM/POS मामलों में T+5 में) अपने आप वापस आ जाती है। न आने पर UTR नंबर के साथ शिकायत दर्ज करें।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("DIGITAL_BANKING", "DIG_NEFT_RTGS_IMPS", "NEFT vs RTGS vs IMPS Fund Transfers",
                        "neft,rtgs,imps,fund transfer,money transfer,difference neft rtgs imps,transfer limit,ఎన్ఈఎఫ్టీ,ఆర్టీజీఎస్,ఐఎంపీఎస్,డబ్బు బదిలీ,ట్రాన్స్‌ఫర్,एनईएफटी,आरटीजीएस,आईएमपीएस,पैसे ट्रांसफर",
                        "In India, IMPS works 24x7 for instant transfers (typically up to ₹5 lakh per transaction). NEFT works 24x7 in half-hourly batches with no minimum amount. RTGS works 24x7 for high-value real-time transfers starting from ₹2 lakh minimum. Exact ABC Bank transfer limits or fees should be confirmed on official channels.",
                        "IMPS 24x7 తక్షణ బదిలీలకు (సాధారణంగా ₹5 లక్షల వరకు), NEFT కనీస పరిమితి లేకుండా 24x7 బ్యాచ్ బదిలీలకు, RTGS ₹2 లక్షలు మరియు అంతకంటే ఎక్కువ మొత్తాల రియల్-టైమ్ బదిలీలకు ఉపయోగపడుతుంది.",
                        "भारत में IMPS 24x7 तुरंत ट्रांसफर (आमतौर पर ₹5 लाख तक), NEFT बिना न्यूनतम सीमा के 24x7 बैच ट्रांसफर और RTGS ₹2 लाख या उससे अधिक के रियल-टाइम ट्रांसफर के लिए उपलब्ध है।",
                        "RBI_GUIDANCE", false, true),

                new SeedItem("DIGITAL_BANKING", "DIG_INTERNET_MOBILE_BANKING", "Internet Banking & Mobile Banking",
                        "internet banking,net banking,mobile banking,login issue,app lock,password reset,beneficiary,నెట్ బ్యాంకింగ్,ఇంటర్నెట్ బ్యాంకింగ్,మొబైల్ బ్యాంకింగ్,యాప్,नेट बैंकिंग,इंटरनेट बैंकिंग,मोबाइल बैंकिंग",
                        "Use only ABC Bank's official website or verified app store mobile app for internet/mobile banking, statements, FD booking, and beneficiary transfers. Always reset forgotten passwords through official self-service links — never share passwords or OTPs with callers.",
                        "ఇంటర్నెట్ మరియు మొబైల్ బ్యాంకింగ్ కోసం ABC బ్యాంక్ అధికారిక వెబ్‌సైట్ లేదా ధృవీకరించిన యాప్ మాత్రమే వాడండి. పాస్‌వర్డ్ మర్చిపోతే అధికారిక రీసెట్ ఆప్షన్ వాడండి; ఎవరికీ OTP/పాస్‌వర్డ్ చెప్పకండి.",
                        "इंटरनेट और मोबाइल बैंकिंग के लिए केवल ABC बैंक की आधिकारिक वेबसाइट या सत्यापित ऐप का उपयोग करें। पासवर्ड भूलने पर आधिकारिक रीसेट विकल्प ही उपयोग करें।",
                        "STANDARD_BANKING_PROCEDURE", false, false),

                // === D. LOANS ===
                new SeedItem("LOANS", "LOAN_GOLD", "Gold Loan Information",
                        "gold loan,jewel loan,pledge gold,బంగారం రుణం,గోల్డ్ లోన్,గోల్డ్ లోన్ వివరాలు,गोल्ड लोन,सोने पर लोन",
                        "A gold loan lets you borrow money by pledging gold ornaments as collateral, usually with faster processing than unsecured loans. Exact ABC Bank gold loan interest rates, loan-to-value (LTV) limits (subject to RBI norms), and valuation fees must be confirmed with an ABC Bank branch.",
                        "గోల్డ్ లోన్ ద్వారా బంగారు ఆభరణాలను తాకట్టు పెట్టి త్వరగా రుణం పొందవచ్చు. ABC బ్యాంక్ ఖచ్చితమైన వడ్డీ రేట్లు, LTV పరిమితులు మరియు చార్జీలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "गोल्ड लोन में सोने के गहनों को गिरवी रखकर तुलनात्मक रूप से जल्दी ऋण मिलता है। ABC बैंक की सटीक ब्याज दरें, LTV सीमा और शुल्क शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("LOANS", "LOAN_BUSINESS", "Business / MSME Loan Information",
                        "business loan,msme loan,working capital,mudra,startup loan,బిజినెస్ లోన్,వ్యాపార రుణం,ఎంఎస్ఎంఈ,बिजनेस लोन,व्यवसाय ऋण,एमएसएमई",
                        "Business/MSME loans support working capital, equipment, or expansion for businesses and self-employed professionals. Lenders generally assess business vintage, bank statements, GST/ITR filings, and credit history. Confirm ABC Bank's currently active business loan rates and eligibility with a branch officer.",
                        "బిజినెస్/MSME లోన్‌లు వ్యాపార విస్తరణ మరియు వర్కింగ్ క్యాపిటల్ కోసం ఉపయోగపడతాయి. బ్యాంకులు వ్యాపార చరిత్ర, స్టేట్‌మెంట్స్, GST/ITR మరియు క్రెడిట్ స్కోర్ పరిశీలిస్తాయి. ABC బ్యాంక్ రేట్లను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "बिजनेस/MSME लोन कार्यशील पूंजी और व्यापार विस्तार के लिए होते हैं। बैंक आमतौर पर व्यवसाय की अवधि, बैंक स्टेटमेंट, GST/ITR और क्रेडिट स्कोर देखते हैं। ABC बैंक की शर्तें शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("LOANS", "LOAN_VEHICLE_EDUCATION", "Vehicle & Education Loans",
                        "vehicle loan,car loan,bike loan,two wheeler,auto loan,education loan,student loan,study abroad,వాహన రుణం,కార్ లోన్,బైక్ లోన్,విద్యా రుణం,ఎడ్యుకేషన్ లోన్,वाहन लोन,कार लोन,शिक्षा लोन,एजुकेशन लोन",
                        "ABC Bank configures Vehicle Loans and Education Loans inside the loan products database (check configured rates from verified loan records). Exact down-payment, moratorium period, collateral requirements, and processing charges should be confirmed with a loan officer.",
                        "ABC బ్యాంక్ వాహన మరియు విద్యా రుణాల వడ్డీ రేట్లు మా లోన్ ప్రోడక్ట్స్ డేటాబేస్ నుండి ధృవీకరించబడతాయి. డౌన్ పేమెంట్, మోరటోరియం మరియు ప్రాసెసింగ్ ఫీజు వివరాలను లోన్ అధికారితో నిర్ధారించండి.",
                        "ABC बैंक वाहन और शिक्षा ऋण की ब्याज दरें हमारे लोन डेटाबेस से सत्यापित हैं। डाउन पेमेंट, मोरेटोरियम और प्रोसेसिंग शुल्क की पुष्टि लोन अधिकारी से करें।",
                        "DATABASE_PRODUCT_INFO", false, true),

                new SeedItem("LOANS", "LOAN_REPAYMENT_FORECLOSURE", "Loan Repayment, Prepayment & Foreclosure",
                        "foreclosure,foreclosure charges,floating rate,floating-rate,prepayment,prepayment penalty,part payment,close loan early,loan repayment,ecs,nach,auto debit,bounce,లోన్ క్లోజ్,ఫోర్‌క్లోజర్,ప్రీపేమెంట్,రుణ చెల్లింపు,फोरक्लोजर,प्रीपेमेंट,लोन बंद,ईएमआई बाउंस",
                        "Loans are repaid monthly via EMI (often through ECS/NACH auto-debit). Under RBI rules, banks cannot charge foreclosure/prepayment penalties on floating-rate term loans sanctioned to individual borrowers for non-business purposes. Fixed-rate loans and personal loans may have charges — confirm exact ABC Bank foreclosure terms with your branch.",
                        "రుణాలు సాధారణంగా ECS/NACH ద్వారా నెలవారీ EMI రూపంలో చెల్లించబడతాయి. RBI నియమాల ప్రకారం వ్యక్తిగత ఫ్లోటింగ్-రేట్ టర్మ్ లోన్లకు ముందస్తు మూసివేత జరిమానా ఉండదు. ఇతర రుణాల చార్జీలను ABC బ్యాంక్ బ్రాంచ్‌లో నిర్ధారించండి.",
                        "लोन की अदायगी मासिक EMI (ECS/NACH) से होती है। RBI नियमों के अनुसार व्यक्तिगत फ्लोटिंग-रेट टर्म लोन पर फोरक्लोजर शुल्क नहीं लगता। अन्य लोन के लिए ABC बैंक शर्तें शाखा से पुष्टि करें।",
                        "RBI_GUIDANCE", false, true),

                new SeedItem("LOANS", "LOAN_DOCUMENTS", "Documents Required for Loans",
                        "loan documents,documents required,paperwork,salary slips,itr,form 16,property papers,పత్రాలు,డాక్యుమెంట్స్,లోన్ డాక్యుమెంట్స్,పే స్లిప్స్,दस्तावेज,कागजात,लोन डॉक्यूमेंट",
                        "Common loan documents include KYC (Aadhaar/Passport/Voter ID + PAN), recent 3–6 months bank statements, salary slips & Form 16 (salaried) or 2–3 years ITR/financials (self-employed), plus property/admission/vehicle quotation documents as applicable. Final checklist depends on the exact loan type at your branch.",
                        "లోన్‌కు సాధారణంగా KYC (ఆధార్/PAN), గత 3–6 నెలల బ్యాంక్ స్టేట్‌మెంట్స్, సాలరీ స్లిప్స్/ఫారం 16 (ఉద్యోగులకు) లేదా ITR (వ్యాపారులకు), మరియు ఆస్తి/వాహన/కళాశాల పత్రాలు అవసరం. తుది జాబితా కోసం బ్రాంచ్‌ను సంప్రదించండి.",
                        "लोन के लिए आमतौर पर KYC (आधार/PAN), 3–6 माह के बैंक स्टेटमेंट, सैलरी स्लिप/फॉर्म 16 या ITR, तथा संबंधित संपत्ति/वाहन/प्रवेश दस्तावेज़ लगते हैं। अंतिम सूची शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                // === E. CREDIT SCORE ===
                new SeedItem("CREDIT_SCORE", "CS_CIBIL_OVERVIEW", "Credit Score / CIBIL Requirements & Live Check Limit",
                        "credit score,cibil,experian,equifax,crif,credit score check,what is my cibil,700,680,క్రెడిట్ స్కోర్,సిబిల్,సిబిల్ స్కోర్,క्रेडिट स्कोर,सिबिल,सिबिल स्कोर",
                        "A credit score (such as CIBIL, Experian, Equifax, or CRIF High Mark) ranges from 300 to 900 and reflects your repayment history. I cannot fetch a live credit score in this demo environment. For ABC Bank configured eligibility guidance, Home Loans typically look for 700+ and Personal Loans 680+.",
                        "క్రెడిట్ స్కోర్ (CIBIL వంటివి) 300 నుండి 900 మధ్య ఉంటుంది. ఈ డెమో కాల్‌లో నేను లైవ్ స్కోర్ తనిఖీ చేయలేను. ABC బ్యాంక్ మార్గదర్శకాల ప్రకారం సాధారణంగా హోమ్ లోన్‌కు 700+, పర్సనల్ లోన్‌కు 680+ అవసరం.",
                        "क्रेडिट स्कोर (CIBIL आदि) 300 से 900 के बीच होता है। मैं इस डेमो कॉल में लाइव स्कोर नहीं जांच सकता। ABC बैंक पात्रता मानदंडों के अनुसार सामान्यतः होम लोन के लिए 700+ और पर्सनल लोन के लिए 680+ स्कोर आवश्यक है।",
                        "BANK_POLICY_CONFIG", false, false),

                new SeedItem("CREDIT_SCORE", "CS_IMPROVE_LOW_REPORT", "How to Improve a Low Credit Score & Check Credit Reports",
                        "improve credit score,low credit score,bad cibil,increase cibil,credit report,dispute error,loan with low score,స్కోర్ పెంచుకోవడం,తక్కువ క్రెడిట్ స్కోర్,క్రెడిట్ రిపోర్ట్,स्कोर कैसे बढ़ाएं,कम क्रेडिट स्कोर,क्रेडिट रिपोर्ट",
                        "To improve your credit score: pay every EMI and credit card bill on time, keep credit card utilization below 30%, avoid applying for multiple loans at once, and check your official credit report annually (entitled to one free full report per bureau per year under RBI norms) to dispute errors.",
                        "క్రెడిట్ స్కోర్ పెంచుకోవడానికి EMI మరియు క్రెడిట్ కార్డ్ బిల్లులు సమయానికి చెల్లించండి, కార్డ్ వినియోగం 30% లోపు ఉంచండి, ఒకేసారి ఎక్కువ లోన్ దరఖాస్తులు చేయకండి మరియు RBI నియమం ప్రకారం ఏడాదికోసారి ఉచిత క్రెడిట్ రిపోర్ట్ తనిఖీ చేయండి.",
                        "क्रेडिट स्कोर बढ़ाने के लिए सभी EMI व बिल समय पर भरें, कार्ड उपयोग 30% से कम रखें, एक साथ कई लोन आवेदन न करें और RBI नियम के तहत वार्षिक निःशुल्क क्रेडिट रिपोर्ट जांचें।",
                        "RBI_GUIDANCE", false, false),

                // === F. DEPOSITS AND SAVINGS ===
                new SeedItem("DEPOSITS", "DEP_FD_OVERVIEW", "Fixed Deposits (FD) & Premature Withdrawal",
                        "fixed deposit,fd,fd rate,fd interest,maturity,premature withdrawal,break fd,fd renewal,auto renewal,ఫిక్స్‌డ్ డిపాజిట్,ఎఫ్‌డి,ఎఫ్‌డీ,మెచ్యూరిటీ,ముందస్తు ఉపసంహరణ,फिक्स्ड डिपॉजिट,एफडी,मैच्योरिटी,समय से पहले निकासी",
                        "A Fixed Deposit (FD) locks a lump sum for a fixed tenure at an agreed interest rate, with payout or cumulative maturity options and optional auto-renewal. Premature withdrawal is usually allowed with a small interest penalty (except tax-saving 5-year FDs). Confirm exact ABC Bank FD rates, senior citizen extra rates, and penalty rules at the branch.",
                        "ఫిక్స్‌డ్ డిపాజిట్ (FD) లో ఒకేసారి మొత్తం డబ్బును నిర్ణీత కాలానికి జమ చేసి వడ్డీ పొందవచ్చు. ఆటో-రెన్యువల్ సౌకర్యం కూడా ఉంటుంది; పన్ను ఆదా 5 ఏళ్ల FD తప్ప మిగిలినవి అవసరమైతే ముందుగా తీసుకోవచ్చు (పెనాల్టీ ఉండవచ్చు). ABC బ్యాంక్ FD రేట్లను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "फिक्स्ड डिपॉजिट (FD) में एकमुश्त राशि निश्चित अवधि के लिए जमा होती है। 5 वर्षीय टैक्स-सेविंग FD को छोड़कर समय से पहले निकासी संभव हो सकती है (दंड लागू हो सकता है)। ABC बैंक की FD दरें शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("DEPOSITS", "DEP_RD_OVERVIEW", "Recurring Deposits (RD) & Savings Interest",
                        "recurring deposit,rd,rd interest,monthly saving,rd maturity,tds,form 15g,15h,రికరింగ్ డిపాజిట్,ఆర్‌డి,ఆర్‌డీ,నెలవారీ పొదుపు,टीडीएस,रिकरिंग डिपॉजिट,आरडी,मासिक बचत",
                        "A Recurring Deposit (RD) lets you deposit a fixed amount every month and earn compound interest until maturity. Deposit interest above statutory thresholds may attract TDS (eligible customers can submit Form 15G/15H where applicable). Exact ABC Bank RD rates and tenures must be confirmed with the branch.",
                        "రికరింగ్ డిపాజిట్ (RD) లో ప్రతినెలా నిర్ణీత మొత్తం జమ చేసి మెచ్యూరిటీ వద్ద వడ్డీతో సహా పొందవచ్చు. పరిమితికి మించిన వడ్డీపై TDS వర్తించవచ్చు (అర్హులు ఫారం 15G/15H ఇవ్వవచ్చు). ABC బ్యాంక్ RD రేట్లను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "रिकरिंग डिपॉजिट (RD) में हर महीने निश्चित राशि जमा करके ब्याज कमाया जा सकता है। सीमा से अधिक ब्याज पर TDS लागू हो सकता है (पात्र ग्राहक फॉर्म 15G/15H दे सकते हैं)। ABC बैंक की RD दरें शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("DEPOSITS", "DEP_DICGC_INSURANCE", "Deposit Insurance (DICGC)",
                        "deposit insurance,dicgc,is my money safe,5 lakh,bank collapse,డిపాజిట్ బీమా,డబ్బు సురక్షితమా,డబ్బు ఎంత,సురక్షితం,డిపాజిట్లు,डिपॉजिट इंश्योरेंस,पैसा सुरक्षित,5 लाख,सुरक्षित हैं,जमा 5 लाख",
                        "Under India's DICGC scheme, eligible bank deposits (principal plus interest) in insured commercial banks are insured up to ₹5 lakh per depositor per bank in the same right and capacity.",
                        "భారతదేశ DICGC పథకం ప్రకారం అర్హత గల బ్యాంక్ డిపాజిట్లు (అసలు + వడ్డీ కలిపి) ఒక డిపాజిటర్‌కు ఒక బ్యాంక్‌లో ₹5 లక్షల వరకు బీమా చేయబడతాయి.",
                        "भारत की DICGC योजना के तहत पात्र बैंक जमा (मूलधन + ब्याज) प्रति जमाकर्ता प्रति बैंक ₹5 लाख तक बीमित होते हैं।",
                        "RBI_GUIDANCE", false, false),

                // === G. TRANSACTIONS ===
                new SeedItem("TRANSACTIONS", "TXN_CHARGES_STATEMENTS", "Bank Statements, Charges & Refund Queries",
                        "bank statement,e-statement,download statement,charges,sms charge,annual fee,penalty charge,refund status,బ్యాంక్ స్టేట్‌మెంట్,ఛార్జీలు,చార్జీలు,రీఫండ్ స్థితి,बैंक स्टेटमेंट,शुल्क,चार्ज,रिफंड स्थिति",
                        "To view your personal account balance, recent transactions, or statement history on a call, please complete secure customer authentication first. Digital e-statements are normally free in official banking apps; confirm ABC Bank specific SMS, cheque bounce, or service charges with your branch.",
                        "మీ ఖాతా బ్యాలెన్స్, తాజా లావాదేవీలు లేదా స్టేట్‌మెంట్ వివరాలు కాల్‌లో పొందడానికి ముందుగా సురక్షిత ధృవీకరణ పూర్తి చేయండి. ABC బ్యాంక్ ప్రత్యేక చార్జీలను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "कॉल पर बैलेंस, हालिया लेन-देन या स्टेटमेंट देखने के लिए पहले सुरक्षित सत्यापन पूरा करें। ABC बैंक के विशिष्ट शुल्क अपनी शाखा से पुष्टि करें।",
                        "STANDARD_BANKING_PROCEDURE", true, true),

                new SeedItem("TRANSACTIONS", "TXN_ACCOUNT_LOAN_STATUS", "Customer-Specific Account, Loan & EMI Status",
                        "my account status,account active,account frozen,my loan status,loan application status,my emi,dormant account,inoperative account,అకౌంట్ స్టేటస్,ఖాతా స్థితి,లోన్ స్టేటస్,నా ఈఎంఐ,अकाउंट स्टेटस,खाता स्थिति,लोन स्टेटस,मेरी ईएमआई",
                        "I can check your demo account status and balance only after secure customer authentication. Note: live loan application tracking and personal EMI due schedules are not connected to this demo core-banking system, so please confirm loan status directly with an ABC Bank officer.",
                        "సురక్షిత ధృవీకరణ పూర్తయిన తర్వాతే నేను మీ డెమో ఖాతా స్థితి మరియు బ్యాలెన్స్ చూడగలను. లైవ్ లోన్ అప్లికేషన్ స్టేటస్ ఈ డెమోలో కనెక్ట్ కాలేదు; దయచేసి బ్యాంక్ అధికారితో నిర్ధారించుకోండి.",
                        "सुरक्षित सत्यापन के बाद ही मैं आपके डेमो खाते की स्थिति और बैलेंस देख सकता हूँ। लाइव लोन आवेदन स्थिति इस डेमो में जुड़ी नहीं है; कृपया बैंक अधिकारी से पुष्टि करें।",
                        "BANK_POLICY_CONFIG", true, true),

                // === H. BANK SERVICES ===
                new SeedItem("BANK_SERVICES", "SRV_CHEQUE_PASSBOOK", "Cheque Book, Passbook & Standing Instructions",
                        "cheque book,checkbook,passbook,standing instruction,ecs,mandate,stop cheque,auto pay,చెక్ బుక్,పాస్ బుక్,పాస్‌బుక్,స్టాండింగ్ ఇన్‌స్ట్రక్షన్,ఆటో పే,चेक बुक,पासबुक,स्टैंडिंग इंस्ट्रक्शन,ऑटो पे",
                        "You can request a cheque book, update a passbook, stop a cheque payment, or manage standing instructions/auto-pay mandates through ABC Bank's official app, internet banking, or branch. Exact free cheque leaves per year and charges should be confirmed at your branch.",
                        "చెక్ బుక్ అభ్యర్థన, పాస్‌బుక్ అప్డేట్, చెక్ స్టాప్ పేమెంట్ మరియు స్టాండింగ్ ఇన్‌స్ట్రక్షన్/ఆటో-పే కోసం ABC బ్యాంక్ అధికారిక యాప్, నెట్ బ్యాంకింగ్ లేదా బ్రాంచ్‌ను సంప్రదించండి.",
                        "चेक बुक अनुरोध, पासबुक अपडेट, चेक स्टॉप पेमेंट और स्टैंडिंग इंस्ट्रक्शन/ऑटो-पे के लिए आधिकारिक ऐप, नेट बैंकिंग या ABC बैंक शाखा से संपर्क करें।",
                        "STANDARD_BANKING_PROCEDURE", false, true),

                new SeedItem("BANK_SERVICES", "SRV_IFSC_MICR_BRANCH", "Branch Details, IFSC, MICR & Working Hours",
                        "ifsc,micr,swift code,branch hours,working hours,timings,saturday holiday,bank holiday,ఐఎఫ్ఎస్సీ,ఎంఐసిఆర్,సమయాలు,బ్రాంచ్ ఎక్కడ,బ్రాంచ్,आईएफएससी,एमआईसीआर,समय,शाखा,ब्रांच",
                        "ABC Bank demo branches are Kukatpally (IFSC: ABCB0001001), Hitech City (IFSC: ABCB0001002), and Banjara Hills (IFSC: ABCB0001003). Demo branch hours are Monday to Saturday, 9:30 AM to 4:30 PM IST (standard Indian bank closures apply on 2nd/4th Saturdays and public holidays). Specific MICR or SWIFT codes must be confirmed at the branch.",
                        "ABC బ్యాంక్ డెమో బ్రాంచ్‌లు: కూకట్‌పల్లి (IFSC: ABCB0001001), హైటెక్ సిటీ (ABCB0001002), బంజారా హిల్స్ (ABCB0001003). సమయాలు: సోమ-శని ఉదయం 9:30 నుండి సాయంత్రం 4:30 వరకు (2వ/4వ శనివారం మరియు సెలవులు మినహా). MICR/SWIFT కోడ్‌లను బ్రాంచ్‌లో నిర్ధారించండి.",
                        "ABC बैंक की डेमो शाखाएं: कुकटपल्ली (IFSC: ABCB0001001), हाईटेक सिटी (ABCB0001002), बंजारा हिल्स (ABCB0001003)। समय: सोम-शनि सुबह 9:30 से शाम 4:30 बजे तक (दूसरे/चौथे शनिवार व अवकाश छोड़कर)। MICR/SWIFT कोड शाखा से पुष्टि करें।",
                        "DATABASE_PRODUCT_INFO", false, false),

                new SeedItem("BANK_SERVICES", "SRV_SUPPORT_OMBUDSMAN", "Customer Support, Grievance Redressal & RBI Ombudsman",
                        "customer care,support,help desk,complaint escalation,not resolved in 30 days,30 days,grievance,rbi ombudsman,ombudsman,nodal officer,30 రోజుల్లో,పరిష్కారం కాకపోతే,కస్టమర్ కేర్,సపోర్ట్,హెల్ప్‌లైన్,ఓంబుడ్స్‌మన్,कस्टमर केयर,सहायता,हेल्पलाइन,लोकपाल",
                        "I can register a banking complaint ticket directly and track its status by ticket number. In India, if a bank does not resolve your written complaint satisfactorily within 30 days, you may escalate it to the Reserve Bank Integrated Ombudsman Scheme (CMS portal: cms.rbi.org.in).",
                        "నేను వెంటనే ఫిర్యాదు టికెట్ నమోదు చేసి దాని స్థితిని చూపించగలను. భారతదేశంలో 30 రోజుల్లో బ్యాంక్ పరిష్కారం ఇవ్వకపోతే మీరు RBI ఇంటిగ్రేటెడ్ ఓంబుడ్స్‌మన్ (cms.rbi.org.in) కు ఫిర్యాదు చేయవచ్చు.",
                        "मैं सीधे शिकायत टिकट दर्ज कर सकता हूँ और स्थिति बता सकता हूँ। भारत में 30 दिनों के भीतर समाधान न मिलने पर आप RBI एकीकृत लोकपाल योजना (cms.rbi.org.in) में शिकायत कर सकते हैं।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("BANK_SERVICES", "SRV_ACCOUNT_ELIGIBILITY_HELP", "General Account & Loan Eligibility Help",
                        "bank details,account info,eligible,eligibility check,can i get,am i eligible,డీటెయిల్స్,బ్యాంక్ డీటెయిల్స్,ఎలిజిబుల్,ఎలిజిబిలిటీ,అర్హత,डिटेल्स,एलिजिबल,पात्रता",
                        "I can explain ABC Bank services, verify demo account balances after authentication, check preliminary loan eligibility (tell me loan type, amount needed, and monthly income), or answer any banking question. Which specific detail would you like to check?",
                        "నేను ABC బ్యాంక్ సేవలు వివరించగలను, ధృవీకరణ తర్వాత డెమో బ్యాలెన్స్ చూపించగలను, లేదా ప్రాథమిక లోన్ అర్హత (లోన్ రకం, అవసరమైన మొత్తం, నెలవారీ ఆదాయం చెప్పండి) తనిఖీ చేయగలను. మీకు ఖచ్చితంగా ఏ వివరాలు కావాలి?",
                        "मैं ABC बैंक सेवाएं समझा सकता हूँ, सत्यापन के बाद डेमो बैलेंस बता सकता हूँ, या प्रारंभिक लोन पात्रता (लोन प्रकार, राशि और मासिक आय बताएं) जांच सकता हूँ। आप किस बारे में जानना चाहते हैं?",
                        "BANK_POLICY_CONFIG", false, false),

                // === I. SECURITY & FRAUD ===
                new SeedItem("SECURITY", "SEC_FRAUD_REPORTING", "Urgent Fraud, Unauthorized Transactions & 1930 Helpline",
                        "fraud,scam,unauthorized,hacked,suspicious transaction,money stolen,cyber crime,1930,zero liability,ఫ్రాడ్,మోసం,హ్యాక్,అనధికార,సైబర్ క్రైమ్,ధోखाधड़ी,फ्रॉड,स्कैम,अनधिकृत,साइबर क्राइम",
                        "For urgent suspected fraud or unauthorized debit: immediately block your card/account via the official ABC Bank app or 24x7 helpline, do NOT share any OTP/PIN/CVV, and report online financial fraud immediately to India's National Cyber Crime Helpline 1930 (cybercrime.gov.in). Under RBI zero-liability rules, prompt reporting (within 3 working days for third-party breaches) protects customers.",
                        "అత్యవసర ఫ్రాడ్ లేదా అనధికార లావాదేవీ జరిగితే: వెంటనే అధికారిక యాప్ లేదా 24x7 హెల్ప్‌లైన్ ద్వారా కార్డ్/ఖాతాను బ్లాక్ చేయండి, OTP/PIN/CVV చెప్పకండి మరియు వెంటనే జాతీయ సైబర్ క్రైమ్ హెల్ప్‌లైన్ 1930 (cybercrime.gov.in) కు ఫిర్యాదు చేయండి. RBI నియమాల ప్రకారం త్వరగా (3 పని దినాలలో) నివేదిస్తే కస్టమర్ రక్షణ ఉంటుంది.",
                        "तत्काल धोखाधड़ी या अनधिकृत लेन-देन होने पर: तुरंत आधिकारिक ऐप या 24x7 हेल्पलाइन से कार्ड/खाता ब्लॉक करें, OTP/PIN/CVV साझा न करें और राष्ट्रीय साइबर क्राइम हेल्पलाइन 1930 (cybercrime.gov.in) पर रिपोर्ट करें। RBI शून्य-देयता नियमों के तहत समय पर रिपोर्ट करने से ग्राहक सुरक्षित रहते हैं।",
                        "RBI_GUIDANCE", false, false),

                new SeedItem("SECURITY", "SEC_PHISHING_SAFE_BANKING", "Phishing, Fake Calls & Safe Banking Practices",
                        "phishing,fake call,fake sms,scam link,apk scam,screen share,anydesk,safe banking,otp scam,ఫిషింగ్,ఫేక్ కాల్,స్కామ్ లింక్,ఓటీపీ స్కామ్,సురక్షిత బ్యాంకింగ్,फिशिंग,फर्जी कॉल,फर्जी लिंक,सुरक्षित बैंकिंग",
                        "Banks never call asking for your OTP, ATM PIN, CVV, password, or to install screen-sharing apps like AnyDesk/TeamViewer. Never click shortened SMS links claiming KYC expiry or account blocking; verify directly through the official bank website, app, or branch.",
                        "బ్యాంకులు ఎప్పుడూ OTP, ATM PIN, CVV, పాస్‌వర్డ్ అడగవు లేదా AnyDesk/TeamViewer వంటి యాప్‌లు ఇన్‌స్టాల్ చేయమని చెప్పవు. KYC గడువు ముగిసిందనే అనుమానాస్పద SMS లింక్‌లను ఎప్పుడూ క్లిక్ చేయకండి.",
                        "बैंक कभी भी OTP, ATM PIN, CVV, पासवर्ड नहीं मांगते और न ही AnyDesk/TeamViewer जैसे ऐप इंस्टॉल करने को कहते हैं। KYC समाप्त होने वाले संदिग्ध SMS लिंक पर कभी क्लिक न करें।",
                        "RBI_GUIDANCE", false, false)
        );
    }
}

