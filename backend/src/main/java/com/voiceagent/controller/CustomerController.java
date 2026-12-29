package com.voiceagent.controller;

import com.voiceagent.customer.CustomerService;
import com.voiceagent.dto.ApiDtos.CustomerCreateRequest;
import com.voiceagent.dto.ApiDtos.CustomerDto;
import com.voiceagent.entity.Enums;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping
    public CustomerDto create(@Valid @RequestBody CustomerCreateRequest req) {
        return customerService.createCustomer(req);
    }

    @GetMapping
    public List<CustomerDto> list(@RequestParam(required = false) Enums.BusinessType businessCategory) {
        return customerService.listCustomers(businessCategory);
    }

    @GetMapping("/{id}")
    public CustomerDto get(@PathVariable Long id) {
        return customerService.getCustomer(id);
    }
}

