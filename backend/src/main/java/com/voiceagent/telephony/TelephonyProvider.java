package com.voiceagent.telephony;

import com.voiceagent.entity.Enums;
import java.util.Map;

public interface TelephonyProvider {

    Enums.TelephonyProviderType getProviderType();

    boolean isConfigured();

    Map<String, Object> getCapabilities();

    String initiateOutgoingCall(String toPhone, String webhookUrl, String language, String purpose);

    boolean terminateCall(String callSid);

    boolean transferToHuman(String callSid, String targetNumber);
}

