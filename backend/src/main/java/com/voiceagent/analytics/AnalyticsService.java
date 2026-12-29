package com.voiceagent.analytics;

import com.voiceagent.call.CallService;
import com.voiceagent.dto.ApiDtos.CallRecordDto;
import com.voiceagent.dto.ApiDtos.DashboardOverviewResponse;
import com.voiceagent.entity.CallRecord;
import com.voiceagent.entity.Enums;
import com.voiceagent.repository.*;
import com.voiceagent.util.TenantContextUtil;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private final CallRecordRepository callRecordRepository;
    private final CustomerRepository customerRepository;
    private final ComplaintRepository complaintRepository;
    private final AppointmentRepository appointmentRepository;
    private final PropertyRepository propertyRepository;
    private final CallService callService;
    private final TenantContextUtil tenantContextUtil;

    public AnalyticsService(CallRecordRepository callRecordRepository,
                            CustomerRepository customerRepository,
                            ComplaintRepository complaintRepository,
                            AppointmentRepository appointmentRepository,
                            PropertyRepository propertyRepository,
                            CallService callService,
                            TenantContextUtil tenantContextUtil) {
        this.callRecordRepository = callRecordRepository;
        this.customerRepository = customerRepository;
        this.complaintRepository = complaintRepository;
        this.appointmentRepository = appointmentRepository;
        this.propertyRepository = propertyRepository;
        this.callService = callService;
        this.tenantContextUtil = tenantContextUtil;
    }

    public DashboardOverviewResponse getOverview() {
        Long tenantId = tenantContextUtil.getCurrentTenantId();
        List<CallRecord> allCalls = callRecordRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);

        long totalCalls = allCalls.size();
        long incoming = callRecordRepository.countByTenantIdAndDirection(tenantId, Enums.CallDirection.INCOMING);
        long outgoing = callRecordRepository.countByTenantIdAndDirection(tenantId, Enums.CallDirection.OUTGOING);
        long answered = callRecordRepository.countByTenantIdAndStatusIn(tenantId,
                List.of(Enums.CallStatus.COMPLETED, Enums.CallStatus.IN_PROGRESS, Enums.CallStatus.TRANSFERRED));
        long missed = callRecordRepository.countByTenantIdAndStatusIn(tenantId,
                List.of(Enums.CallStatus.MISSED, Enums.CallStatus.NO_ANSWER, Enums.CallStatus.FAILED));
        long active = callRecordRepository.countByTenantIdAndStatusIn(tenantId,
                List.of(Enums.CallStatus.INITIATED, Enums.CallStatus.RINGING, Enums.CallStatus.IN_PROGRESS));
        long totalCustomers = customerRepository.countByTenantId(tenantId);
        long bankingEnquiries = callRecordRepository.countByTenantIdAndBusinessType(tenantId, Enums.BusinessType.BANKING);
        long realEstateEnquiries = callRecordRepository.countByTenantIdAndBusinessType(tenantId, Enums.BusinessType.REAL_ESTATE);
        long openComplaints = complaintRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .filter(c -> c.getStatus() == Enums.ComplaintStatus.OPEN || c.getStatus() == Enums.ComplaintStatus.IN_PROGRESS)
                .count();
        long scheduledAppts = appointmentRepository.findByTenantIdOrderByAppointmentDateAsc(tenantId).size();
        long totalProps = propertyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).size();

        Map<String, Long> byLang = new LinkedHashMap<>();
        byLang.put("en-IN", 0L);
        byLang.put("te-IN", 0L);
        byLang.put("hi-IN", 0L);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (CallRecord c : allCalls) {
            byLang.merge(c.getLanguage(), 1L, Long::sum);
            byStatus.merge(c.getStatus().name(), 1L, Long::sum);
        }

        List<CallRecordDto> recent = allCalls.stream().limit(6).map(callService::toDto).toList();
        return new DashboardOverviewResponse(
                totalCalls, incoming, outgoing, answered, missed, active,
                totalCustomers, bankingEnquiries, realEstateEnquiries,
                openComplaints, scheduledAppts, totalProps,
                byLang, byStatus, recent
        );
    }
}

