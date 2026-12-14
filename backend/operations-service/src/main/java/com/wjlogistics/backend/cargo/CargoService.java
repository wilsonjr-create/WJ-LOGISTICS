package com.wjlogistics.backend.cargo;

import com.wjlogistics.backend.customers.Customer;
import com.wjlogistics.backend.customers.CustomerRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CargoService {

    private final CustomerRepository customers;
    private final CargoRepository cargo;

    public CargoService(CustomerRepository customers, CargoRepository cargo) {
        this.customers = customers;
        this.cargo = cargo;
    }

    public sealed interface Creation permits Created, Rejected {}

    public record Created(Cargo cargo) implements Creation {}

    public enum Rejected implements Creation {
        CUSTOMER_NOT_FOUND,
        CUSTOMER_INACTIVE,
        DUPLICATE_REFERENCE
    }

    @Transactional
    public Creation register(CargoRegistration request) {
        var customer = customers.lockById(request.customerId());

        if (customer.isEmpty()) {
            return Rejected.CUSTOMER_NOT_FOUND;
        }

        if (customer.get().status() != Customer.Status.ACTIVE) {
            return Rejected.CUSTOMER_INACTIVE;
        }

        return cargo.create(request)
                .<Creation>map(Created::new)
                .orElse(Rejected.DUPLICATE_REFERENCE);
    }
}
