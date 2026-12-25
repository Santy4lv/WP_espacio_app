package com.espacio.backend.shared.web;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DomainInvariantException.class)
    public ProblemDetail handleDomainInvariant(DomainInvariantException ex, HttpServletRequest request) {
        HttpStatus status = resolveStatus(ex.errorCode());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setType(URI.create("https://api.espacio.ec/errors/" + ex.errorCode().toLowerCase().replace('_', '-')));
        problem.setTitle(status == HttpStatus.CONFLICT
                ? "TimeSlot Already Locked or Booked (INV-03)"
                : "Domain Invariant Violation");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("errorCode", ex.errorCode());
        problem.setProperty("timestamp", Instant.now().toString());
        return problem;
    }

    private static HttpStatus resolveStatus(String errorCode) {
        if (errorCode != null && errorCode.endsWith("_NOT_FOUND")) {
            return HttpStatus.NOT_FOUND;
        }
        if ("PROPERTY_DELETED".equals(errorCode) || "VISIT_DELETED".equals(errorCode)) {
            return HttpStatus.GONE;
        }
        if ("INV_03_SLOT_LOCKED".equals(errorCode) || "USERNAME_ALREADY_EXISTS".equals(errorCode)) {
            return HttpStatus.CONFLICT;
        }
        if ("INVALID_CREDENTIALS".equals(errorCode) || "WEBHOOK_SIGNATURE_INVALID".equals(errorCode)) {
            return HttpStatus.UNAUTHORIZED;
        }
        return HttpStatus.UNPROCESSABLE_ENTITY;
    }
}
