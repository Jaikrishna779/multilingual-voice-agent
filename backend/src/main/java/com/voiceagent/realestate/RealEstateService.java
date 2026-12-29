package com.voiceagent.realestate;

import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.entity.*;
import com.voiceagent.exception.ResourceNotFoundException;
import com.voiceagent.repository.*;
import com.voiceagent.service.AuditService;
import com.voiceagent.util.TenantContextUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class RealEstateService {

    private final PropertyRepository propertyRepository;
    private final PropertyLeadRepository propertyLeadRepository;
    private final AppointmentRepository appointmentRepository;
    private final CustomerRepository customerRepository;
    private final CallRecordRepository callRecordRepository;
    private final TenantContextUtil tenantContextUtil;
    private final AuditService auditService;

    public RealEstateService(PropertyRepository propertyRepository,
                             PropertyLeadRepository propertyLeadRepository,
                             AppointmentRepository appointmentRepository,
                             CustomerRepository customerRepository,
                             CallRecordRepository callRecordRepository,
                             TenantContextUtil tenantContextUtil,
                             AuditService auditService) {
        this.propertyRepository = propertyRepository;
        this.propertyLeadRepository = propertyLeadRepository;
        this.appointmentRepository = appointmentRepository;
        this.customerRepository = customerRepository;
        this.callRecordRepository = callRecordRepository;
        this.tenantContextUtil = tenantContextUtil;
        this.auditService = auditService;
    }

    public List<PropertyDto> listProperties(String location, String propertyType, Integer bedrooms, BigDecimal maxPrice) {
        Long tenantId = tenantContextUtil.getCurrentTenantId();
        boolean noFilter = (location == null || location.isBlank())
                && (propertyType == null || propertyType.isBlank())
                && bedrooms == null
                && maxPrice == null;
        List<Property> list = noFilter
                ? propertyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId)
                : propertyRepository.searchProperties(
                        tenantId,
                        (location != null && !location.isBlank()) ? location.trim() : null,
                        (propertyType != null && !propertyType.isBlank()) ? propertyType.trim().toUpperCase() : null,
                        bedrooms,
                        maxPrice
                );
        return list.stream().map(this::toDto).toList();
    }

    public List<Property> searchEntities(Long tenantId, String location, String propertyType, Integer bedrooms, BigDecimal maxPrice) {
        return propertyRepository.searchProperties(tenantId, location, propertyType, bedrooms, maxPrice);
    }

    public PropertyDto getProperty(Long id) {
        Property p = propertyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Property not found: " + id));
        return toDto(p);
    }

    @Transactional
    public PropertyDto createProperty(PropertyCreateRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        Property p = new Property();
        p.setTenant(tenant);
        p.setPropertyCode("PROP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        p.setTitle(req.title());
        p.setPropertyType(req.propertyType().trim().toUpperCase());
        p.setBedrooms(req.bedrooms());
        p.setBathrooms(req.bathrooms() != null ? req.bathrooms() : req.bedrooms());
        p.setAreaSqft(req.areaSqft());
        p.setLocation(req.location());
        p.setCity(req.city() != null && !req.city().isBlank() ? req.city() : "Hyderabad");
        p.setPriceInr(req.priceInr());
        p.setPriceDisplay(req.priceDisplay() != null && !req.priceDisplay().isBlank()
                ? req.priceDisplay() : formatInrDisplay(req.priceInr()));
        p.setAvailabilityStatus(req.availabilityStatus() != null ? req.availabilityStatus() : Enums.AvailabilityStatus.AVAILABLE);
        p.setUnitsAvailable(req.unitsAvailable() != null ? req.unitsAvailable() : 1);
        p.setAmenities(req.amenities());
        p.setSpecifications(req.specifications());
        p.setReraId(req.reraId());
        p.setPossessionDate(req.possessionDate());
        p = propertyRepository.save(p);
        auditService.log("PROPERTY_CREATED", "PROPERTY", p.getPropertyCode(), "REAL_ESTATE", "Created property: " + p.getTitle());
        return toDto(p);
    }

    public List<PropertyLead> listLeads() {
        return propertyLeadRepository.findByTenantIdOrderByCreatedAtDesc(tenantContextUtil.getCurrentTenantId());
    }

    @Transactional
    public PropertyLead createLead(PropertyLeadRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        Customer customer = customerRepository
                .findByTenantIdAndPhoneNumberAndBusinessCategory(tenant.getId(), req.phoneNumber(), Enums.BusinessType.REAL_ESTATE)
                .orElseGet(() -> {
                    Customer c = new Customer();
                    c.setTenant(tenant);
                    c.setFullName(req.customerName());
                    c.setPhoneNumber(req.phoneNumber());
                    c.setBusinessCategory(Enums.BusinessType.REAL_ESTATE);
                    c.setPreferredLanguage("en-IN");
                    c.setRequirements(req.requirements());
                    c.setLeadStatus(req.leadStatus() != null ? req.leadStatus() : Enums.LeadStatus.NEW);
                    return customerRepository.save(c);
                });

        PropertyLead lead = new PropertyLead();
        lead.setTenant(tenant);
        lead.setCustomer(customer);
        if (req.callId() != null) {
            callRecordRepository.findById(req.callId()).ifPresent(lead::setCallRecord);
        }
        lead.setCustomerName(req.customerName());
        lead.setPhoneNumber(req.phoneNumber());
        lead.setPreferredLocation(req.preferredLocation());
        lead.setPropertyType(req.propertyType());
        lead.setBudgetMinInr(req.budgetMinInr());
        lead.setBudgetMaxInr(req.budgetMaxInr());
        lead.setBedrooms(req.bedrooms());
        lead.setPreferredSiteVisitDate(req.preferredSiteVisitDate());
        lead.setRequirements(req.requirements());
        lead.setLeadStatus(req.leadStatus() != null ? req.leadStatus() : Enums.LeadStatus.QUALIFIED);
        lead = propertyLeadRepository.save(lead);
        auditService.log("PROPERTY_LEAD_SAVED", "PROPERTY_LEAD", String.valueOf(lead.getId()), "REAL_ESTATE",
                "Lead saved for " + lead.getCustomerName() + " (" + lead.getPreferredLocation() + ", " + lead.getPropertyType() + ")");
        return lead;
    }

    public List<Appointment> listAppointments() {
        return appointmentRepository.findByTenantIdOrderByAppointmentDateAsc(tenantContextUtil.getCurrentTenantId());
    }

    public List<Appointment> listAppointmentsByPhone(Long tenantId, String phoneNumber) {
        return appointmentRepository.findByTenantIdOrderByAppointmentDateAsc(tenantId).stream()
                .filter(a -> phoneNumber.equals(a.getPhoneNumber()))
                .toList();
    }

    @Transactional
    public Appointment createAppointment(AppointmentRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        Appointment appt = new Appointment();
        appt.setTenant(tenant);
        if (req.propertyId() != null) {
            propertyRepository.findById(req.propertyId()).ifPresent(appt::setProperty);
        }
        if (req.leadId() != null) {
            propertyLeadRepository.findById(req.leadId()).ifPresent(appt::setLead);
        }
        if (req.callId() != null) {
            callRecordRepository.findById(req.callId()).ifPresent(appt::setCallRecord);
        }
        appt.setBusinessType(req.businessType() != null ? req.businessType() : Enums.BusinessType.REAL_ESTATE);
        appt.setCustomerName(req.customerName());
        appt.setPhoneNumber(req.phoneNumber());
        appt.setAppointmentDate(req.appointmentDate());
        appt.setAppointmentTime(req.appointmentTime());
        appt.setLocation(req.location());
        appt.setNotes(req.notes());
        appt.setStatus(Enums.AppointmentStatus.SCHEDULED);
        appt = appointmentRepository.save(appt);
        auditService.log("APPOINTMENT_SCHEDULED", "APPOINTMENT", String.valueOf(appt.getId()), appt.getBusinessType().name(),
                "Scheduled appointment for " + appt.getCustomerName() + " on " + appt.getAppointmentDate() + " " + appt.getAppointmentTime());
        return appt;
    }

    public PropertyDto toDto(Property p) {
        return new PropertyDto(
                p.getId(), p.getPropertyCode(), p.getTitle(), p.getPropertyType(),
                p.getBedrooms(), p.getBathrooms(), p.getAreaSqft(), p.getLocation(),
                p.getCity(), p.getPriceInr(), p.getPriceDisplay(), p.getAvailabilityStatus(),
                p.getUnitsAvailable(), p.getAmenities(), p.getSpecifications(), p.getReraId(), p.getPossessionDate()
        );
    }

    private String formatInrDisplay(BigDecimal amount) {
        BigDecimal crore = new BigDecimal("10000000");
        BigDecimal lakh = new BigDecimal("100000");
        if (amount.compareTo(crore) >= 0) {
            return amount.divide(crore, 2, RoundingMode.HALF_UP) + " Crore";
        }
        return amount.divide(lakh, 1, RoundingMode.HALF_UP) + " Lakhs";
    }
}

