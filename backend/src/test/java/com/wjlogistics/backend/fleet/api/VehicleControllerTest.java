package com.wjlogistics.backend.fleet.api;

import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.application.dto.CreateVehicleRequest;
import com.wjlogistics.backend.fleet.application.dto.VehicleResponse;
import com.wjlogistics.backend.fleet.application.dto.UpdateMileageRequest;
import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.shared.exception.GlobalExceptionHandler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.wjlogistics.backend.fleet.application.exception.VehicleNotFoundException;
import com.wjlogistics.backend.fleet.application.exception.DuplicateLicensePlateException;
import com.wjlogistics.backend.fleet.domain.exception.InvalidVehicleStateException;
import com.wjlogistics.backend.fleet.domain.exception.InvalidVehicleDataException;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VehicleControllerTest {

    private VehicleService service;
    private MockMvc mockMvc;
    private VehicleResponse vehicle;

    @BeforeEach
    void setUp() {
        service = mock(VehicleService.class);

        mockMvc = MockMvcBuilders
                .standaloneSetup(new VehicleController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        vehicle = VehicleResponse.from(
                new Vehicle(
                        "ABC1D23",
                        "Volvo",
                        "FH 540",
                        2024,
                        VehicleType.TRUCK,
                        new BigDecimal("25000"),
                        10000L
                )
        );
    }

    @Test
    void shouldCreateVehicle() throws Exception {

        when(service.create(any(CreateVehicleRequest.class)))
                .thenReturn(vehicle);

        mockMvc.perform(post("/api/v1/vehicles")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "licensePlate": "ABC1D23",
                        "manufacturer": "Volvo",
                        "model": "FH 540",
                        "manufacturingYear": 2024,
                        "type": "TRUCK",
                        "loadCapacityKg": 25000,
                        "mileage": 10000
                    }
                    """))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location",
                        "/api/v1/vehicles/" + vehicle.id()
                ))
                .andExpect(jsonPath("$.id")
                        .value(vehicle.id().toString()))
                .andExpect(jsonPath("$.licensePlate")
                        .value("ABC1D23"))
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        verify(service).create(any(CreateVehicleRequest.class));
    }

    @Test
    void shouldListVehicles() throws Exception {

        when(service.findAll())
                .thenReturn(List.of(vehicle));

        mockMvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].manufacturer")
                        .value("Volvo"));

        verify(service).findAll();
    }

    @Test
    void shouldFindVehicleById() throws Exception {

        when(service.findById(vehicle.id()))
                .thenReturn(vehicle);

        mockMvc.perform(get(
                        "/api/v1/vehicles/{id}",
                        vehicle.id()
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(vehicle.id().toString()))
                .andExpect(jsonPath("$.model")
                        .value("FH 540"));

        verify(service).findById(vehicle.id());
    }

    @Test
    void shouldCountVehicles() throws Exception {

        when(service.count()).thenReturn(5L);

        mockMvc.perform(get("/api/v1/vehicles/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5));

        verify(service).count();
    }

    @Test
    void shouldReturnEmptyVehicleList() throws Exception {

        when(service.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(service).findAll();
    }

    @Test
    void shouldFilterVehiclesByStatus() throws Exception {

        when(service.findByStatus(VehicleStatus.AVAILABLE))
                .thenReturn(List.of(vehicle));

        mockMvc.perform(get("/api/v1/vehicles")
                .param("status", "AVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status")
                        .value("AVAILABLE"));

        verify(service).findByStatus(VehicleStatus.AVAILABLE);
    }

    @Test
    void shouldFilterVehiclesByType() throws Exception {

        when(service.findByType(VehicleType.TRUCK))
                .thenReturn(List.of(vehicle));

        mockMvc.perform(get("/api/v1/vehicles")
                .param("type", "TRUCK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type")
                        .value("TRUCK"));

        verify(service).findByType(VehicleType.TRUCK);
    }

    @Test
    void shouldFilterVehiclesByStatusAndType() throws Exception {

        VehicleResponse van = VehicleResponse.from(
                new Vehicle(
                        "XYZ9B87",
                        "Mercedes-Benz",
                        "Sprinter",
                        2024,
                        VehicleType.VAN,
                        new BigDecimal("1500"),
                        5000L
                )
        );

        when(service.findByStatus(VehicleStatus.AVAILABLE))
                .thenReturn(List.of(vehicle, van));

        mockMvc.perform(get("/api/v1/vehicles")
                .param("status", "AVAILABLE")
                .param("type", "TRUCK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type")
                        .value("TRUCK"))
                .andExpect(jsonPath("$[0].status")
                        .value("AVAILABLE"));

        verify(service).findByStatus(VehicleStatus.AVAILABLE);
        verify(service, never()).findByType(any());
    }

    @Test
    void shouldReturnEmptyListForCombinedFilters() throws Exception {

        when(service.findByStatus(VehicleStatus.AVAILABLE))
                .thenReturn(List.of(vehicle));

        mockMvc.perform(get("/api/v1/vehicles")
                .param("status", "AVAILABLE")
                .param("type", "MOTORCYCLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(service).findByStatus(VehicleStatus.AVAILABLE);
    }

    private VehicleResponse responseWithStatus(
            VehicleStatus status) {

        return new VehicleResponse(
                vehicle.id(),
                vehicle.licensePlate(),
                vehicle.manufacturer(),
                vehicle.model(),
                vehicle.manufacturingYear(),
                vehicle.type(),
                vehicle.loadCapacityKg(),
                vehicle.mileage(),
                status,
                vehicle.createdAt(),
                vehicle.updatedAt()
        );
    }

    @Test
    void shouldUpdateVehicleMileage() throws Exception {

        VehicleResponse updated = new VehicleResponse(
                vehicle.id(),
                vehicle.licensePlate(),
                vehicle.manufacturer(),
                vehicle.model(),
                vehicle.manufacturingYear(),
                vehicle.type(),
                vehicle.loadCapacityKg(),
                15000L,
                vehicle.status(),
                vehicle.createdAt(),
                vehicle.updatedAt()
        );

        when(service.updateMileage(
                eq(vehicle.id()),
                eq(new UpdateMileageRequest(15000L))
        )).thenReturn(updated);

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/mileage",
                        vehicle.id()
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"mileage": 15000}
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mileage").value(15000));

        verify(service).updateMileage(
                vehicle.id(),
                new UpdateMileageRequest(15000L)
        );
    }

    @Test
    void shouldStartVehicleTrip() throws Exception {

        when(service.startTrip(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.IN_TRANSIT));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/start-trip",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("IN_TRANSIT"));

        verify(service).startTrip(vehicle.id());
    }

    @Test
    void shouldFinishVehicleTrip() throws Exception {

        when(service.finishTrip(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.AVAILABLE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/finish-trip",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        verify(service).finishTrip(vehicle.id());
    }

    @Test
    void shouldStartVehicleMaintenance() throws Exception {

        when(service.startMaintenance(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.IN_MAINTENANCE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/start-maintenance",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("IN_MAINTENANCE"));

        verify(service).startMaintenance(vehicle.id());
    }

    @Test
    void shouldFinishVehicleMaintenance() throws Exception {

        when(service.finishMaintenance(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.AVAILABLE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/finish-maintenance",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        verify(service).finishMaintenance(vehicle.id());
    }

    @Test
    void shouldMarkVehicleOutOfService() throws Exception {

        when(service.markOutOfService(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.OUT_OF_SERVICE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/mark-out-of-service",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("OUT_OF_SERVICE"));

        verify(service).markOutOfService(vehicle.id());
    }

    @Test
    void shouldRestoreVehicleService() throws Exception {

        when(service.restoreService(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.AVAILABLE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/restore-service",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        verify(service).restoreService(vehicle.id());
    }

    @Test
    void shouldDeactivateVehicle() throws Exception {

        when(service.deactivate(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.INACTIVE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/deactivate",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("INACTIVE"));

        verify(service).deactivate(vehicle.id());
    }

    @Test
    void shouldReactivateVehicle() throws Exception {

        when(service.reactivate(vehicle.id()))
                .thenReturn(responseWithStatus(
                        VehicleStatus.AVAILABLE));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/reactivate",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        verify(service).reactivate(vehicle.id());
    }

    @Test
    void shouldReturnNotFoundForUnknownVehicle() throws Exception {

        UUID id = UUID.randomUUID();

        when(service.findById(id))
                .thenThrow(new VehicleNotFoundException(id));

        mockMvc.perform(get("/api/v1/vehicles/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code")
                        .value("VEHICLE_NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void shouldRejectDuplicateLicensePlate() throws Exception {

        when(service.create(any(CreateVehicleRequest.class)))
                .thenThrow(new DuplicateLicensePlateException(
                        "ABC1D23"));

        mockMvc.perform(post("/api/v1/vehicles")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "licensePlate": "ABC1D23",
                        "manufacturer": "Volvo",
                        "model": "FH 540",
                        "manufacturingYear": 2024,
                        "type": "TRUCK",
                        "loadCapacityKg": 25000,
                        "mileage": 10000
                    }
                    """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code")
                        .value("DUPLICATE_LICENSE_PLATE"));
    }

    @Test
    void shouldRejectInvalidVehicleState() throws Exception {

        when(service.startTrip(vehicle.id()))
                .thenThrow(new InvalidVehicleStateException(
                        "Operation not allowed for vehicle status: IN_MAINTENANCE"));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/start-trip",
                        vehicle.id()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_VEHICLE_STATE"));
    }

    @Test
    void shouldRejectMileageDecrease() throws Exception {

        when(service.updateMileage(
                eq(vehicle.id()),
                eq(new UpdateMileageRequest(5000L))
        )).thenThrow(new InvalidVehicleDataException(
                "Mileage cannot decrease"));

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/mileage",
                        vehicle.id())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"mileage": 5000}
                    """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_VEHICLE_DATA"))
                .andExpect(jsonPath("$.detail")
                        .value("Mileage cannot decrease"));
    }

    @Test
    void shouldRejectInvalidVehicleRegistration() throws Exception {

        mockMvc.perform(post("/api/v1/vehicles")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "licensePlate": "",
                        "manufacturer": "",
                        "model": "",
                        "manufacturingYear": 1800,
                        "type": "TRUCK",
                        "loadCapacityKg": -1,
                        "mileage": -1
                    }
                    """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.licensePlate").exists())
                .andExpect(jsonPath("$.errors.manufacturer").exists())
                .andExpect(jsonPath("$.errors.model").exists())
                .andExpect(jsonPath("$.errors.manufacturingYear").exists())
                .andExpect(jsonPath("$.errors.loadCapacityKg").exists())
                .andExpect(jsonPath("$.errors.mileage").exists());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectNegativeMileage() throws Exception {

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/mileage",
                        vehicle.id())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"mileage": -100}
                    """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.mileage").exists());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMissingMileage() throws Exception {

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/mileage",
                        vehicle.id())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.mileage").exists());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {

        mockMvc.perform(post("/api/v1/vehicles")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_REQUEST_BODY"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectInvalidVehicleId() throws Exception {

        mockMvc.perform(get(
                        "/api/v1/vehicles/{id}",
                        "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.parameter")
                        .value("id"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectInvalidVehicleStatus() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.parameter")
                        .value("status"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectInvalidVehicleType() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                .param("type", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.parameter")
                        .value("type"));

        verifyNoInteractions(service);
    }
}



