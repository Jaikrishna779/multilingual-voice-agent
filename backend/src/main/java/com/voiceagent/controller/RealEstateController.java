package com.voiceagent.controller;

import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.entity.Appointment;
import com.voiceagent.entity.PropertyLead;
import com.voiceagent.realestate.RealEstateService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api")
public class RealEstateController {

    private final RealEstateService realEstateService;

    public RealEstateController(RealEstateService realEstateService) {
        this.realEstateService = realEstateService;
    }

    @GetMapping("/properties")
    public List<PropertyDto> listProperties(
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String propertyType,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) BigDecimal maxPrice) {
        return realEstateService.listProperties(location, propertyType, bedrooms, maxPrice);
    }

    @PostMapping("/properties")
    public PropertyDto createProperty(@Valid @RequestBody PropertyCreateRequest req) {
        return realEstateService.createProperty(req);
    }

    @GetMapping("/properties/{id}")
    public PropertyDto getProperty(@PathVariable Long id) {
        return realEstateService.getProperty(id);
    }

    @GetMapping("/property-leads")
    public List<PropertyLead> listLeads() {
        return realEstateService.listLeads();
    }

    @PostMapping("/property-leads")
    public PropertyLead createLead(@Valid @RequestBody PropertyLeadRequest req) {
        return realEstateService.createLead(req);
    }

    @GetMapping("/appointments")
    public List<Appointment> listAppointments() {
        return realEstateService.listAppointments();
    }

    @PostMapping("/appointments")
    public Appointment createAppointment(@Valid @RequestBody AppointmentRequest req) {
        return realEstateService.createAppointment(req);
    }
}

