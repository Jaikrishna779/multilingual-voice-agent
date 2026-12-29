package com.voiceagent.controller;

import com.voiceagent.call.CallService;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.entity.CallConsent;
import com.voiceagent.entity.Enums;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/calls")
public class CallController {

    private final CallService callService;

    public CallController(CallService callService) {
        this.callService = callService;
    }

    @PostMapping("/incoming")
    public CallDetailDto incoming(@Valid @RequestBody IncomingCallRequest req) {
        return callService.startIncomingCall(req);
    }

    @PostMapping("/outgoing")
    public CallDetailDto outgoing(@Valid @RequestBody OutgoingCallRequest req) {
        return callService.startOutgoingCall(req);
    }

    @GetMapping
    public List<CallRecordDto> list(
            @RequestParam(required = false) Enums.BusinessType businessType,
            @RequestParam(required = false) Enums.CallDirection direction,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Enums.CallStatus status,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return callService.listCalls(businessType, direction, language, status, activeOnly);
    }

    @GetMapping("/{id}")
    public CallDetailDto get(@PathVariable Long id) {
        return callService.getCallDetail(id);
    }

    @PostMapping("/{id}/end")
    public CallRecordDto end(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return callService.endCall(id, reason);
    }

    @PostMapping("/{id}/transfer")
    public CallRecordDto transfer(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String target = body != null ? body.get("target") : null;
        return callService.transferCall(id, target);
    }

    @PostMapping("/{id}/verify-auth")
    public CallRecordDto verifyAuth(@PathVariable Long id) {
        return callService.verifyBankingAuthForCall(id);
    }

    @GetMapping("/consents")
    public List<CallConsent> listConsents() {
        return callService.listConsents();
    }

    @PostMapping("/consents")
    public CallConsent upsertConsent(@Valid @RequestBody ConsentUpsertRequest req) {
        return callService.upsertConsent(req);
    }
}

