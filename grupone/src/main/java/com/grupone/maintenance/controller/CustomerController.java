package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Clientes propietarios de vehiculos. */
@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public List<Customer> getAll(@RequestParam(required = false) String search) {
        return customerService.findAll(search);
    }

    @GetMapping("/{id}")
    public Customer getById(@PathVariable String id) {
        return customerService.findById(id);
    }

    @GetMapping("/{id}/vehicles")
    public List<Vehicle> getVehicles(@PathVariable String id) {
        return customerService.vehiclesOf(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Customer create(@Valid @RequestBody Customer customer) {
        return customerService.create(customer);
    }

    @PutMapping("/{id}")
    public Customer update(@PathVariable String id, @Valid @RequestBody Customer customer) {
        return customerService.update(id, customer);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        customerService.delete(id);
    }
}
