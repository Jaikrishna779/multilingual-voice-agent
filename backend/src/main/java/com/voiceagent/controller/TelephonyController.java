package com.voiceagent.controller;

import com.voiceagent.call.CallService;
import com.voiceagent.dto.ApiDtos.CallDetailDto;
import com.voiceagent.dto.ApiDtos.IncomingCallRequest;
import com.voiceagent.dto.ApiDtos.OutgoingCallRequest;
import com.voiceagent.entity.CallRecord;
import com.voiceagent.entity.Enums;
import com.voiceagent.repository.CallRecordRepository;
import com.voiceagent.telephony.TelephonyService;
import com.voiceagent.telephony.twilio.TwilioTelephonyAdapter;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/telephony")
public class TelephonyController {

    private final TelephonyService telephonyService;
    private final TwilioTelephonyAdapter twilioAdapter;
    private final CallService callService;
    private final CallRecordRepository callRecordRepository;

    public TelephonyController(TelephonyService telephonyService,
                               TwilioTelephonyAdapter twilioAdapter,
                               CallService callService,
                               CallRecordRepository callRecordRepository) {
        this.telephonyService = telephonyService;
        this.twilioAdapter = twilioAdapter;
        this.callService = callService;
        this.callRecordRepository = callRecordRepository;
    }

    @GetMapping("/providers")
    public List<Map<String, Object>> providers() {
        return telephonyService.getAllCapabilities();
    }

    @PostMapping("/incoming")
    public ResponseEntity<?> incomingWebhook(@RequestParam Map<String, String> params,
                                             @RequestHeader(value = "Accept", required = false) String accept) {
        String from = params.getOrDefault("From", params.getOrDefault("customerPhone", "+919848000101"));
        String bizRaw = params.getOrDefault("businessType", "BANKING").toUpperCase();
        Enums.BusinessType biz = "REAL_ESTATE".equals(bizRaw) ? Enums.BusinessType.REAL_ESTATE : Enums.BusinessType.BANKING;
        String lang = params.getOrDefault("language", "en-IN");
        Enums.TelephonyProviderType provider = params.containsKey("CallSid")
                ? Enums.TelephonyProviderType.TWILIO
                : (params.containsKey("CallFrom") ? Enums.TelephonyProviderType.EXOTEL : Enums.TelephonyProviderType.SIMULATOR);

        CallDetailDto detail = callService.startIncomingCall(new IncomingCallRequest(from, biz, lang, null, provider, "Webhook Caller"));
        if (accept != null && accept.contains("xml")) {
            String greeting = detail.messages().isEmpty()
                    ? "Welcome. How may I assist you?"
                    : detail.messages().get(0).content();
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_XML)
                    .body(twilioAdapter.buildIncomingTwiml(greeting, lang));
        }
        return ResponseEntity.ok(detail);
    }

    @PostMapping("/outgoing")
    public CallDetailDto outgoing(@Valid @RequestBody OutgoingCallRequest req) {
        return callService.startOutgoingCall(req);
    }

    @PostMapping("/status")
    public Map<String, Object> statusWebhook(@RequestParam Map<String, String> params) {
        String callSid = params.getOrDefault("CallSid", params.getOrDefault("callSid", ""));
        String callStatus = params.getOrDefault("CallStatus", params.getOrDefault("status", "")).toLowerCase();
        if (!callSid.isBlank()) {
            callRecordRepository.findByCallSid(callSid).ifPresent(call -> {
                switch (callStatus) {
                    case "ringing" -> call.setStatus(Enums.CallStatus.RINGING);
                    case "in-progress", "answered" -> call.setStatus(Enums.CallStatus.IN_PROGRESS);
                    case "completed" -> {
                        call.setStatus(Enums.CallStatus.COMPLETED);
                        call.setEndedAt(LocalDateTime.now());
                    }
                    case "no-answer" -> call.setStatus(Enums.CallStatus.NO_ANSWER);
                    case "busy", "failed" -> call.setStatus(Enums.CallStatus.FAILED);
                    default -> {
                    }
                }
                callRecordRepository.save(call);
            });
        }
        return Map.of("received", true, "callSid", callSid, "status", callStatus);
    }
}

