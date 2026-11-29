package com.mandipulse.api;

import com.mandipulse.core.DealException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns problems the user can fix into small JSON errors the screen can show. */
@RestControllerAdvice
public class ApiErrors {

    @ExceptionHandler(DealException.class)
    public ResponseEntity<Map<String, Object>> deal(DealException e) {
        return ResponseEntity.status(e.status).body(Map.of("message", e.getMessage(), "errors", e.errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> unreadable(HttpMessageNotReadableException e) {
        String message = "Request samajh nahi aaya. Fields check karein.";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", message, "errors", List.of(message)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> other(Exception e) {
        String message = "Kuch galat ho gaya. Dobara koshish karein.";
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("message", message, "errors", List.of(message)));
    }
}
