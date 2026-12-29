package com.voiceagent.telephony.simulator;

import com.voiceagent.entity.Enums;
import com.voiceagent.telephony.TelephonyProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class LocalSimulatorTelephonyAdapter implements TelephonyProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalSimulatorTelephonyAdapter.class);

    @Override
    public Enums.TelephonyProviderType getProviderType() {
        return Enums.TelephonyProviderType.SIMULATOR;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public Map<String, Object> getCapabilities() {
        return Map.of(
                "provider", "SIMULATOR",
                "configured", true,
                "mode", "LOCAL_MOCK_SIMULATOR",
                "supportsIncoming", true,
                "supportsOutgoing", true,
                "supportsWebSocketStreaming", true,
                "supportsHumanTransfer", true,
                "supportedLanguages", List.of("en-IN", "te-IN", "hi-IN"),
                "notes", "Browser-based local voice simulator. Requires no real phone number or paid account. Actual speech recognition/TTS voices depend on browser/OS support or OpenAI API keys."
        );
    }

    @Override
    public String initiateOutgoingCall(String toPhone, String webhookUrl, String language, String purpose) {
        String sid = "SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("SIMULATOR outgoing call initiated: sid={}, to={}, lang={}, purpose={}", sid, toPhone, language, purpose);
        return sid;
    }

    @Override
    public boolean terminateCall(String callSid) {
        log.info("SIMULATOR call terminated: sid={}", callSid);
        return true;
    }

    @Override
    public boolean transferToHuman(String callSid, String targetNumber) {
        log.info("SIMULATOR call transferred to human: sid={}, target={}", callSid, targetNumber);
        return true;
    }
}

