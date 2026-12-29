package com.voiceagent.voice.conversation;

import com.voiceagent.dto.ApiDtos.LanguageDetectResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class LanguageDetectionService {

    private static final List<String> TELUGU_TRANSLIT = List.of(
            "naaku", "naku", "nenu", "kavali", "kavala", "kaavali", "meeru", "miro", "telugu", "namaskaram",
            "ekkada", "entha", "cheppandi", "cheptara", "chestara", "cheyyali", "cheyyandi", "cheyyadaniki",
            "dhara", "badratha", "khatha", "rupayalu", "unnaya", "unnavi", "unnadi", "undhi",
            "chusthunnanu", "chupinchandi", "teesukovali", "ayindi", "poyindi", "kat", "entho", "ela", "naa", "na account"
    );

    private static final List<String> HINDI_TRANSLIT = List.of(
            "mujhe", "chahiye", "mera", "meri", "mere", "namaste", "kya", "hai", "hain", "kripya",
            "hindi", "bataiye", "batao", "kitna", "khata", "karna", "karo", "kaise", "kahan", "kab",
            "shikayat", "dekh raha", "dekh rahi", "dhanyavad", "paise", "kat gaye", "todna", "band", "chalu", "nahi"
    );

    private static final List<String> ENGLISH_HINTS = List.of(
            "i want", "i am looking", "please", "hello", "balance", "apartment", "flat", "loan", "interest", "branch",
            "complaint", "schedule", "site visit", "budget", "kukatpally", "gachibowli", "human", "agent", "english"
    );

    public LanguageDetectResponse detect(String text, String fallbackLanguage) {
        String fallback = normalizeLanguage(fallbackLanguage);
        if (text == null || text.isBlank()) {
            return new LanguageDetectResponse(fallback, getLanguageName(fallback), 0.50, "FALLBACK_EMPTY");
        }

        int teluguChars = 0;
        int devanagariChars = 0;
        int latinChars = 0;
        for (char c : text.toCharArray()) {
            if (c >= '\u0C00' && c <= '\u0C7F') teluguChars++;
            else if (c >= '\u0900' && c <= '\u097F') devanagariChars++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latinChars++;
        }

        if (teluguChars >= 2) {
            return new LanguageDetectResponse("te-IN", "Telugu", 0.98, "UNICODE_SCRIPT");
        }
        if (devanagariChars >= 2) {
            return new LanguageDetectResponse("hi-IN", "Hindi", 0.98, "UNICODE_SCRIPT");
        }

        String lower = text.toLowerCase(Locale.ROOT);

        // Explicit language switch requests
        if (lower.contains("speak in telugu") || lower.contains("telugu lo") || lower.contains("switch to telugu")) {
            return new LanguageDetectResponse("te-IN", "Telugu", 0.95, "EXPLICIT_REQUEST");
        }
        if (lower.contains("speak in hindi") || lower.contains("hindi mein") || lower.contains("switch to hindi")) {
            return new LanguageDetectResponse("hi-IN", "Hindi", 0.95, "EXPLICIT_REQUEST");
        }
        if (lower.contains("speak in english") || lower.contains("switch to english")) {
            return new LanguageDetectResponse("en-IN", "English", 0.95, "EXPLICIT_REQUEST");
        }

        int teScore = countMatches(lower, TELUGU_TRANSLIT);
        int hiScore = countMatches(lower, HINDI_TRANSLIT);
        int enScore = countMatches(lower, ENGLISH_HINTS);

        if (teScore > hiScore && teScore > enScore && teScore > 0) {
            return new LanguageDetectResponse("te-IN", "Telugu", 0.80, "TRANSLITERATION_HEURISTIC");
        }
        if (hiScore > teScore && hiScore > enScore && hiScore > 0) {
            return new LanguageDetectResponse("hi-IN", "Hindi", 0.80, "TRANSLITERATION_HEURISTIC");
        }
        if (latinChars >= 3) {
            return new LanguageDetectResponse("en-IN", "English", enScore > 0 ? 0.90 : 0.72, "LATIN_SCRIPT_HEURISTIC");
        }
        return new LanguageDetectResponse(fallback, getLanguageName(fallback), 0.55, "FALLBACK_PREVIOUS");
    }

    public String normalizeLanguage(String lang) {
        if (lang == null || lang.isBlank()) return "en-IN";
        String l = lang.trim().toLowerCase(Locale.ROOT);
        if (l.startsWith("te") || l.contains("telugu")) return "te-IN";
        if (l.startsWith("hi") || l.contains("hindi")) return "hi-IN";
        return "en-IN";
    }

    public String getLanguageName(String code) {
        return switch (normalizeLanguage(code)) {
            case "te-IN" -> "Telugu";
            case "hi-IN" -> "Hindi";
            default -> "English";
        };
    }

    private int countMatches(String lower, List<String> keywords) {
        int count = 0;
        for (String kw : keywords) {
            if (lower.contains(kw)) count++;
        }
        return count;
    }
}

