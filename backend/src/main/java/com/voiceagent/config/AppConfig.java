package com.voiceagent.config;

import com.voiceagent.voice.tts.SarvamSpeechTtsClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class AppConfig {

    @Bean
    public RestClient.Builder restClientBuilder(
            @Value("${app.ai.sarvam.connect-timeout-ms:5000}") int connectMs,
            @Value("${app.ai.sarvam.read-timeout-ms:20000}") int readMs) {
        return RestClient.builder()
                .requestFactory(SarvamSpeechTtsClient.timeoutRequestFactory(connectMs, readMs));
    }
}

