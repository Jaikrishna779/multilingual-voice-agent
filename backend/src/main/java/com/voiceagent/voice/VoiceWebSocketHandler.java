package com.voiceagent.voice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.AIConversationService;
import com.voiceagent.dto.ApiDtos.AiChatRequest;
import com.voiceagent.dto.ApiDtos.AiChatResponse;
import com.voiceagent.entity.Enums;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;

@Component
public class VoiceWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(VoiceWebSocketHandler.class);
    private final AIConversationService conversationService;
    private final ObjectMapper objectMapper;

    public VoiceWebSocketHandler(AIConversationService conversationService, ObjectMapper objectMapper) {
        this.conversationService = conversationService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("Voice WebSocket connected: {}", session.getId());
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                "type", "connected",
                "sessionId", session.getId(),
                "mode", "LOCAL_VOICE_STREAM"
        ))));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        JsonNode node = objectMapper.readTree(message.getPayload());
        String type = node.path("type").asText("transcript");
        if ("ping".equalsIgnoreCase(type)) {
            session.sendMessage(new TextMessage("{\"type\":\"pong\"}"));
            return;
        }
        String text = node.path("text").asText("");
        if (text.isBlank()) {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "error", "message", "Empty transcript received"
            ))));
            return;
        }
        Long callId = node.hasNonNull("callId") ? node.get("callId").asLong() : null;
        Enums.BusinessType biz = "REAL_ESTATE".equalsIgnoreCase(node.path("businessType").asText())
                ? Enums.BusinessType.REAL_ESTATE : Enums.BusinessType.BANKING;
        String lang = node.path("language").asText("en-IN");
        AiChatResponse reply = conversationService.processMessage(
                new AiChatRequest(callId, text, biz, lang, node.path("manualLanguageOverride").asBoolean(false), null, false)
        );
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                "type", "ai_reply",
                "data", reply
        ))));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("Voice WebSocket disconnected: {} ({})", session.getId(), status.getCode());
    }
}

