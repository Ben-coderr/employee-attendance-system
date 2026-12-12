package dz.pointage.common;

import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Every error leaves the API in the same JSON shape. Database rule violations (CHECK, UNIQUE,
 * foreign keys and trigger SIGNALs) are translated into clear 400/409 answers; internal details
 * are logged, never sent to the browser.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> api(ApiException e) {
        return body(e.status(), e.code(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        String first = fields.isEmpty() ? "Invalid request" : fields.entrySet().iterator().next().getKey() + ": "
                + fields.entrySet().iterator().next().getValue();
        return ResponseEntity.badRequest().body(new ErrorResponse(400, "VALIDATION_FAILED", first, fields, Instant.now()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, IllegalArgumentException.class})
    public ResponseEntity<ErrorResponse> badInput(Exception e) {
        String msg = e instanceof MissingServletRequestParameterException m
                ? "Missing parameter: " + m.getParameterName()
                : e instanceof MethodArgumentTypeMismatchException t
                        ? "Invalid value for " + t.getName()
                        : e instanceof IllegalArgumentException ? e.getMessage() : "Malformed request body";
        return body(HttpStatus.BAD_REQUEST, "BAD_REQUEST", msg);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ErrorResponse> duplicate(DuplicateKeyException e) {
        return body(HttpStatus.CONFLICT, "DUPLICATE", "This value already exists: " + constraintHint(e));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> integrity(DataIntegrityViolationException e) {
        String m = rootMessage(e);
        if (m.contains("foreign key constraint")) {
            return body(HttpStatus.CONFLICT, "REFERENCE_ERROR",
                    "The operation refers to a missing record or would break a relationship (" + constraintHint(e) + ")");
        }
        if (m.contains("Check constraint")) {
            return body(HttpStatus.BAD_REQUEST, "RULE_VIOLATION", "Data rule violated: " + constraintHint(e));
        }
        log.warn("Integrity violation: {}", m);
        return body(HttpStatus.BAD_REQUEST, "INVALID_DATA", "The data is not valid for the database");
    }

    /** Trigger SIGNAL SQLSTATE '45000' messages look like "CODE: explanation". */
    @ExceptionHandler(UncategorizedSQLException.class)
    public ResponseEntity<ErrorResponse> sql(UncategorizedSQLException e) {
        SQLException s = e.getSQLException();
        if (s != null && "45000".equals(s.getSQLState())) {
            String text = s.getMessage();
            int colon = text.indexOf(':');
            String code = colon > 0 ? text.substring(0, colon).trim() : "RULE_VIOLATION";
            String message = colon > 0 ? text.substring(colon + 1).trim() : text;
            return body(HttpStatus.CONFLICT, code, message);
        }
        log.error("SQL error", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "DATABASE_ERROR", "Database error");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> denied(AccessDeniedException e) {
        return body(HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have permission to do this");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> unauthenticated(AuthenticationException e) {
        return body(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> tooLarge(MaxUploadSizeExceededException e) {
        return body(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "The file is too large");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> noResource(NoResourceFoundException e) {
        return body(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected server error");
    }

    private static ResponseEntity<ErrorResponse> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(status.value(), code, message));
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null) r = r.getCause();
        return r.getMessage() == null ? "" : r.getMessage();
    }

    /** Extracts the constraint name ("uq_user_username", "chk_rec_...") from the MySQL message. */
    static String constraintHint(Throwable t) {
        String m = rootMessage(t);
        var matcher = java.util.regex.Pattern.compile("'([a-z]+_[a-z_]+)'|`([a-z]+_[a-z_]+)`|key '[^.']*\\.?([a-z_]+)'")
                .matcher(m);
        while (matcher.find()) {
            for (int i = 1; i <= matcher.groupCount(); i++) {
                String g = matcher.group(i);
                if (g != null && (g.startsWith("uq_") || g.startsWith("chk_") || g.startsWith("fk_") || g.equals("PRIMARY"))) {
                    return g;
                }
            }
        }
        return "constraint";
    }
}
