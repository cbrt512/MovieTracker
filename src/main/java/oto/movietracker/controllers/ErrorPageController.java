package oto.movietracker.controllers;

import jakarta.servlet.RequestDispatcher;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.ErrorResponse;
import oto.movietracker.exceptions.NotFoundException;

import java.time.Instant;
import java.util.Map;

/**
 * Replaces Spring Boot's /error page. Tomcat sends a request here when it failed before reaching a controller,
 * e.g. when Spring Security's firewall refuses a URL with "//". So these errors get our body too.
 */
@RestController
public class ErrorPageController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ErrorResponse> error(
            @RequestAttribute(name = RequestDispatcher.ERROR_STATUS_CODE, required = false) Integer code,
            @RequestAttribute(name = RequestDispatcher.ERROR_REQUEST_URI, required = false) String path) {
        if (code == null) {
            // Nothing failed: somebody opened /error directly
            throw new NotFoundException("No such endpoint");
        }
        HttpStatus status = HttpStatus.valueOf(code);
        String message = status.is5xxServerError() ? "An unexpected error occurred" : "The request was refused";
        ErrorResponse body = new ErrorResponse(status.getReasonPhrase(), message, code, path, Instant.now(), Map.of());
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
