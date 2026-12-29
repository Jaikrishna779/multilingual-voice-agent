package com.voiceagent.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Post-generation voice-response formatter applied to BOTH Sarvam LLM replies
 * and local fallback replies so Banking answers stay ultra-short (1-2 short sentences,
 * <= 30 words target) without blindly truncating facts or safety/fraud warnings.
 */
@Component
public class VoiceResponseFormatter {

    private static final Pattern MARKDOWN_DECORATION = Pattern.compile("[*_`#]+");
    private static final Pattern BULLET_PREFIX = Pattern.compile("(?m)^\\s*(?:[-•*]|\\d+[.)])\\s+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private static final Pattern REDUNDANT_WELCOME_PREFIX = Pattern.compile(
            "^(?:"
                    + "welcome to abc (?:bank|properties)[.!]?\\s*"
                    + "|abc\\s*బ్యాంక్[‌\\u200C]?కు స్వాగతం[.!]?\\s*"
                    + "|abc\\s*ప్రాపర్టీస్[‌\\u200C]?కు స్వాగతం[.!]?\\s*"
                    + "|abc\\s*बैंक में आपका स्वागत है[।.!]?\\s*"
                    + "|abc\\s*प्रॉपर्टीज़ में आपका स्वागत है[।.!]?\\s*"
                    + "|(?:sure|certainly|of course|great question|thank you for asking|that'?s a great question)[,!.]?\\s*(?:i would be happy to help(?: you with that)?[.!]?\\s*)?"
                    + "|here (?:is|are) (?:some |the )?(?:detailed )?information[^:.]*[:.]\\s*"
                    + ")+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern PROTECT_TOKENS = Pattern.compile(
            "otp|pin|cvv|password|1930|cybercrime|zero[- ]liability|never share|do not share|block|anydesk|teamviewer"
                    + "|not stored|cmp-bank-|rera|ifsc|auth|authentication|verify|verification|cannot check|not connected"
                    + "|cannot fetch|confirm.*branch|confirm.*officer|mock|demo"
                    + "|ఓటీపీ|బ్లాక్|చెప్పకండి|షేర్ చేయకండి|సైబర్|సేవ్ చేయలేదు|టికెట్|ధృవీకరణ|నిర్ధారించండి"
                    + "|ब्लॉक|साझा न करें|न बताएं|सेव नहीं|टिकट|साइबर|सत्यापन|पुष्टि करें",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern TRAILING_FILLER = Pattern.compile(
            "(?:i can also help with|also, i can help with|additionally, i can assist with|i offer services like"
                    + "|we also offer|you can also ask about|feel free to ask about"
                    + "|would you like more information|would you like to know more|do you need anything else"
                    + "|let me know if you need anything else|is there anything else i can help"
                    + "|నేను ఇంకా .* సహాయం చేయగలను|మీరు .* గురించి కూడా అడగవచ్చు|మీకు ఇంకా ఏమైనా వివరాలు కావాలా"
                    + "|मैं .* में भी सहायता कर सकता|आप .* के बारे में भी पूछ सकते|क्या आप और जानकारी चाहते हैं)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    // Split on sentence punctuation (., !, ?, Devanagari danda ।) while preserving decimals, URLs & abbreviations
    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile(
            "(?<=[^\\d\\s][.!?।])\\s+(?=[\\p{L}\\p{N}\\u0C00-\\u0C7F\\u0900-\\u097F\"'])"
    );

    private static final int NORMAL_MAX_SENTENCES = 2;
    private static final int DEFAULT_MAX_WORDS = 30;
    private static final int SAFETY_MAX_SENTENCES = 4;

    public String format(String rawReply, String intent, int turnCount, boolean isFollowUp) {
        if (rawReply == null || rawReply.isBlank()) return "";

        String text = rawReply.trim();
        // 1. Strip markdown & bullet formatting so TTS reads cleanly
        text = BULLET_PREFIX.matcher(text).replaceAll("");
        text = MARKDOWN_DECORATION.matcher(text).replaceAll("");
        text = MULTI_SPACE.matcher(text).replaceAll(" ").trim();

        // 2. Strip repeated welcome messages / generic filler openers
        if (isFollowUp || turnCount > 1 || (intent != null && !intent.startsWith("GREETING"))) {
            String stripped = REDUNDANT_WELCOME_PREFIX.matcher(text).replaceFirst("").trim();
            if (!stripped.isBlank() && stripped.length() >= 8) {
                text = stripped;
            }
        }

        if (intent != null && intent.startsWith("GREETING")) {
            return text;
        }

        boolean isSafetyOrComplex = isSafetyOrComplexIntent(intent, text);
        int maxSentences = isSafetyOrComplex ? SAFETY_MAX_SENTENCES : NORMAL_MAX_SENTENCES;

        List<String> sentences = splitSentences(text);
        if (sentences.isEmpty()) return text;

        // 3. Remove trailing generic menus & "Would you like more information?" filler
        List<String> filtered = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            String s = sentences.get(i).trim();
            if (s.isEmpty()) continue;
            if (i > 0 && TRAILING_FILLER.matcher(s).find() && !PROTECT_TOKENS.matcher(s).find()) {
                continue;
            }
            filtered.add(s);
        }
        if (filtered.isEmpty()) filtered = sentences;

        // 4. Keep direct answer sentences within word/sentence budget + ALL critical safety warnings + max 1 question
        List<String> kept = new ArrayList<>();
        int questionCount = 0;
        int runningWords = 0;
        for (int i = 0; i < filtered.size(); i++) {
            String s = filtered.get(i);
            int sWords = countWords(s);
            boolean isProtected = PROTECT_TOKENS.matcher(s).find();
            boolean isQuestion = s.endsWith("?");

            if (isQuestion) {
                if (questionCount >= 1) continue;
                if (!isProtected && (kept.size() >= maxSentences || (runningWords + sWords > DEFAULT_MAX_WORDS && !kept.isEmpty()))) {
                    continue;
                }
                questionCount++;
                kept.add(s);
                runningWords += sWords;
                continue;
            }

            boolean allowWithinBudget = kept.size() < maxSentences
                    && (kept.isEmpty() || runningWords + sWords <= DEFAULT_MAX_WORDS || isSafetyOrComplex);
            // Special concise 3-short-sentence exception for short non-bloated Telugu/English/Hindi tips (<= 22 words total)
            boolean ultraShortTip = kept.size() == 2 && (runningWords + sWords <= 22);

            if (allowWithinBudget || ultraShortTip || isProtected) {
                kept.add(s);
                runningWords += sWords;
            }
        }

        if (kept.isEmpty()) {
            kept.add(filtered.get(0));
        }

        if (!isSafetyOrComplex && kept.size() > 3) {
            kept = new ArrayList<>(kept.subList(0, 3));
        }

        StringBuilder out = new StringBuilder();
        for (String s : kept) {
            if (!out.isEmpty()) out.append(' ');
            out.append(s);
        }
        return MULTI_SPACE.matcher(out.toString()).replaceAll(" ").trim();
    }

    public List<String> splitSentences(String text) {
        if (text == null || text.isBlank()) return List.of();
        String protectedText = text
                .replace("sq.ft", "sq\u0000ft")
                .replace("p.a.", "p\u0000a\u0000")
                .replace("Rs.", "Rs\u0000")
                .replace("Mr.", "Mr\u0000")
                .replace("Mrs.", "Mrs\u0000")
                .replace("Dr.", "Dr\u0000")
                .replace("e.g.", "e\u0000g\u0000")
                .replace("i.e.", "i\u0000e\u0000");

        String[] parts = SENTENCE_BOUNDARY.split(protectedText);
        List<String> result = new ArrayList<>();
        for (String p : parts) {
            String restored = p.replace("\u0000", ".").trim();
            if (!restored.isEmpty()) {
                result.add(restored);
            }
        }
        return result;
    }

    public int countWords(String text) {
        if (text == null || text.isBlank()) return 0;
        return text.trim().split("\\s+").length;
    }

    public boolean exceedsDefaultWordBudget(String text) {
        return countWords(text) > DEFAULT_MAX_WORDS;
    }

    private boolean isSafetyOrComplexIntent(String intent, String text) {
        if (intent != null) {
            String upper = intent.toUpperCase(Locale.ROOT);
            if (upper.contains("FRAUD") || upper.contains("SECURITY") || upper.contains("CARD_BLOCK")
                    || upper.contains("PHISHING") || upper.contains("COMPLAINT_REGISTERED")
                    || upper.contains("LOAN_ELIGIBILITY_RESULT") || upper.contains("PROPERTY_SEARCH_RESULTS")
                    || upper.contains("SITE_VISIT_SCHEDULED") || upper.contains("TRANSACTION_HISTORY")) {
                return true;
            }
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("1930") || lower.contains("cybercrime") || lower.contains("zero-liability");
    }
}
