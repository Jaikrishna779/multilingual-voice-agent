package com.voiceagent.telephony;

import com.voiceagent.entity.Enums;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class TelephonyService {

    private final Map<Enums.TelephonyProviderType, TelephonyProvider> providers = new EnumMap<>(Enums.TelephonyProviderType.class);

    @Value("${app.telephony.active-provider:SIMULATOR}")
    private String activeProvider;

    @Value("${app.telephony.allow-real-calls:false}")
    private boolean allowRealCalls;

    public TelephonyService(List<TelephonyProvider> providerList) {
        for (TelephonyProvider p : providerList) {
            providers.put(p.getProviderType(), p);
        }
    }

    public TelephonyProvider getProvider(Enums.TelephonyProviderType type) {
        return providers.getOrDefault(type, providers.get(Enums.TelephonyProviderType.SIMULATOR));
    }

    public Enums.TelephonyProviderType getActiveProviderType() {
        try {
            return Enums.TelephonyProviderType.valueOf(activeProvider.trim().toUpperCase());
        } catch (Exception e) {
            return Enums.TelephonyProviderType.SIMULATOR;
        }
    }

    public boolean isAllowRealCalls() {
        return allowRealCalls;
    }

    public List<Map<String, Object>> getAllCapabilities() {
        return providers.values().stream().map(TelephonyProvider::getCapabilities).toList();
    }
}

