package com.wjlogistics.backend.shared.exception;

import com.wjlogistics.backend.identity.application.exception.InvalidCredentialsException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.wjlogistics.backend.fleet.application.exception.VehicleNotFoundException;
import com.wjlogistics.backend.fleet.application.exception.DuplicateLicensePlateException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.wjlogistics.backend.fleet.domain.exception.InvalidVehicleStateException;
import com.wjlogistics.backend.fleet.domain.exception.InvalidVehicleDataException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(VehicleNotFoundException.class)
    public ProblemDetail handleVehicleNotFound(
            VehicleNotFoundException exception) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "Vehicle Not Found",
                exception.getMessage(),
                "VEHICLE_NOT_FOUND"
        );
    }

    @ExceptionHandler(DuplicateLicensePlateException.class)
    public ProblemDetail handleDuplicateLicensePlate(
            DuplicateLicensePlateException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Duplicate License Plate",
                exception.getMessage(),
                "DUPLICATE_LICENSE_PLATE"
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException exception) {

        Map<String, String> errors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage()
                ));

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Validation Error",
                "One or more fields are invalid.",
                "VALIDATION_ERROR"
        );

        problem.setProperty("errors", errors);

        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleInvalidRequestBody(
            HttpMessageNotReadableException exception) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Request Body",
                "The request body is missing or invalid.",
                "INVALID_REQUEST_BODY"
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleInvalidParameter(
            MethodArgumentTypeMismatchException exception) {

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Parameter",
                "A request parameter has an invalid value.",
                "INVALID_PARAMETER"
        );

        problem.setProperty(
                "parameter",
                exception.getName()
        );

        return problem;
    }

    private ProblemDetail createProblem(
            HttpStatus status,
            String title,
            String detail,
            String code) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setTitle(title);
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now().toString());

        return problem;
    }

    @ExceptionHandler(InvalidVehicleStateException.class)
    public ProblemDetail handleInvalidVehicleState(
            InvalidVehicleStateException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Invalid Vehicle State",
                exception.getMessage(),
                "INVALID_VEHICLE_STATE"
        );
    }

    @ExceptionHandler(InvalidVehicleDataException.class)
    public ProblemDetail handleInvalidVehicleData(
            InvalidVehicleDataException exception) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Vehicle Data",
                exception.getMessage(),
                "INVALID_VEHICLE_DATA"
        );
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ProblemDetail> handleInvalidCredentials(
            InvalidCredentialsException exception
    ) {

        ProblemDetail problem = createProblem(
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                "Invalid email or password",
                "INVALID_CREDENTIALS"
        );

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(problem);
    }
}
