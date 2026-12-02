package com.wjlogistics.backend.fleet.infrastructure.config;

import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.domain.VehicleRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FleetConfiguration {

    @Bean
    public VehicleService vehicleService(
            VehicleRepository vehicleRepository
    ) {
        return new VehicleService(vehicleRepository);
    }
}
