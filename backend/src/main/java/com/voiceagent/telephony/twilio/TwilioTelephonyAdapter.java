package com.voiceagent.telephony.twilio;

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
public class TwilioTelephonyAdapter implements TelephonyProvider {

    private static final Logger log = LoggerFactory.getLogger(TwilioTelephonyAdapter.class);

    private final RestClient.Builder restClientBuilder;

    @Value("${app.telephony.twilio.account-sid:}")
    private String accountSid;

    @Value("${app.telephony.twilio.auth-token:}")
    private String authToken;

    @Value("${app.telephony.twilio.phone-number:}")
    private String fromPhone;

    @Value("${app.telephony.twilio.webhook-base-url:http://localhost:8080}")
    private String webhookBaseUrl;

    public TwilioTelephonyAdapter(RestClient.Builder restClientBuilder) {
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public Enums.TelephonyProviderType getProviderType() {
        return Enums.TelephonyProviderType.TWILIO;
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(accountSid) && StringUtils.hasText(authToken) && StringUtils.hasText(fromPhone);
    }

    @Override
    public Map<String, Object> getCapabilities() {
        return Map.of(
                "provider", "TWILIO",
                "configured", isConfigured(),
                "mode", isConfigured() ? "CONFIGURED_LIVE_ADAPTER" : "UNCONFIGURED_CREDENTIALS_MISSING",
                "supportsIncoming", true,
                "supportsOutgoing", true,
                "supportsWebSocketStreaming", true,
                "supportsHumanTransfer", true,
                "supportedLanguages", List.of("en-IN", "hi-IN", "te-IN (via OpenAI STT/TTS Media Streams)"),
                "notes", "Twilio native <Gather>/<Say> has limited te-IN voice support. Use Twilio Media Streams + WebSocket with OpenAI/external STT & TTS for reliable Telugu voice."
        );
    }

    @Override
    public String initiateOutgoingCall(String toPhone, String webhookUrl, String language, String purpose) {
        if (!isConfigured()) {
            throw new IllegalStateException("Twilio credentials (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_PHONE_NUMBER) are not configured. Cannot place real Twilio call.");
        }
        String basicAuth = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
        RestClient client = restClientBuilder.baseUrl("https://api.twilio.com/2010-04-01").build();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", toPhone);
        form.add("From", fromPhone);
        form.add("Url", StringUtils.hasText(webhookUrl) ? webhookUrl : webhookBaseUrl + "/api/telephony/incoming");
        form.add("StatusCallback", webhookBaseUrl + "/api/telephony/status");

        @SuppressWarnings("unchecked")
        Map<String, Object> resp = client.post()
                .uri("/Accounts/" + accountSid + "/Calls.json")
                .header("Authorization", "Basic " + basicAuth)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

        String sid = resp != null && resp.get("sid") != null ? resp.get("sid").toString() : "TWILIO-UNKNOWN";
        log.info("Twilio outgoing call placed: sid={}, to={}", sid, toPhone);
        return sid;
    }

    @Override
    public boolean terminateCall(String callSid) {
        if (!isConfigured()) return false;
        try {
            String basicAuth = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("Status", "completed");
            restClientBuilder.baseUrl("https://api.twilio.com/2010-04-01").build()
                    .post()
                    .uri("/Accounts/" + accountSid + "/Calls/" + callSid + ".json")
                    .header("Authorization", "Basic " + basicAuth)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("Failed to terminate Twilio call {}: {}", callSid, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean transferToHuman(String callSid, String targetNumber) {
        if (!isConfigured()) return false;
        try {
            String basicAuth = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
            String twiml = "<Response><Dial>" + targetNumber + "</Dial></Response>";
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("Twiml", twiml);
            restClientBuilder.baseUrl("https://api.twilio.com/2010-04-01").build()
                    .post()
                    .uri("/Accounts/" + accountSid + "/Calls/" + callSid + ".json")
                    .header("Authorization", "Basic " + basicAuth)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("Failed to transfer Twilio call {}: {}", callSid, e.getMessage());
            return false;
        }
    }

    public String buildIncomingTwiml(String greeting, String language) {
        String langAttr = "hi-IN".equals(language) ? "hi-IN" : "en-IN";
        String safeGreeting = greeting.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Response><Say language=\"" + langAttr + "\">" + safeGreeting + "</Say>" +
                "<Pause length=\"1\"/><Gather input=\"speech\" language=\"" + langAttr + "\" action=\"/api/telephony/incoming\" method=\"POST\"/></Response>";
    }
}

