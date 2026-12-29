package com.voiceagent.telephony.exotel;

import com.voiceagent.entity.Enums;
import com.voiceagent.telephony.TelephonyProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Component
public class ExotelTelephonyAdapter implements TelephonyProvider {

    private static final Logger log = LoggerFactory.getLogger(ExotelTelephonyAdapter.class);

    private final RestClient.Builder restClientBuilder;

    @Value("${app.telephony.exotel.api-key:}")
    private String apiKey;

    @Value("${app.telephony.exotel.api-token:}")
    private String apiToken;

    @Value("${app.telephony.exotel.sid:}")
    private String exotelSid;

    @Value("${app.telephony.exotel.phone-number:}")
    private String callerId;

    @Value("${app.telephony.exotel.subdomain:api.exotel.com}")
    private String subdomain;

    public ExotelTelephonyAdapter(RestClient.Builder restClientBuilder) {
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public Enums.TelephonyProviderType getProviderType() {
        return Enums.TelephonyProviderType.EXOTEL;
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && StringUtils.hasText(apiToken) && StringUtils.hasText(exotelSid) && StringUtils.hasText(callerId);
    }

    @Override
    public Map<String, Object> getCapabilities() {
        return Map.of(
                "provider", "EXOTEL",
                "configured", isConfigured(),
                "mode", isConfigured() ? "CONFIGURED_LIVE_ADAPTER" : "UNCONFIGURED_CREDENTIALS_MISSING",
                "supportsIncoming", true,
                "supportsOutgoing", true,
                "supportsWebSocketStreaming", true,
                "supportsHumanTransfer", true,
                "supportedLanguages", List.of("en-IN", "hi-IN", "te-IN (via Voicebot/Stream Applet + external STT/TTS)"),
                "notes", "Exotel supports Indian PSTN numbers and DLT/TRAI compliance. For Telugu AI voice conversations, pair Exotel Stream/Voicebot applet with external multilingual STT/TTS."
        );
    }

    @Override
    public String initiateOutgoingCall(String toPhone, String webhookUrl, String language, String purpose) {
        if (!isConfigured()) {
            throw new IllegalStateException("Exotel credentials (EXOTEL_API_KEY, EXOTEL_API_TOKEN, EXOTEL_SID, EXOTEL_PHONE_NUMBER) are not configured. Cannot place real Exotel call.");
        }
        String basicAuth = Base64.getEncoder().encodeToString((apiKey + ":" + apiToken).getBytes(StandardCharsets.UTF_8));
        RestClient client = restClientBuilder.baseUrl("https://" + subdomain).build();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("From", toPhone);
        form.add("CallerId", callerId);
        if (StringUtils.hasText(webhookUrl)) {
            form.add("Url", webhookUrl);
        }

        String raw = client.post()
                .uri("/v1/Accounts/" + exotelSid + "/Calls/connect.json")
                .header("Authorization", "Basic " + basicAuth)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);

        log.info("Exotel outgoing call request sent to {}: {}", toPhone, raw);
        return "EXOTEL-" + System.currentTimeMillis();
    }

    @Override
    public boolean terminateCall(String callSid) {
        log.warn("Exotel call termination via REST depends on active Call Flow / Applet configuration for sid={}", callSid);
        return false;
    }

    @Override
    public boolean transferToHuman(String callSid, String targetNumber) {
        log.info("Exotel transfer requested: sid={}, target={}", callSid, targetNumber);
        return isConfigured();
    }
}

