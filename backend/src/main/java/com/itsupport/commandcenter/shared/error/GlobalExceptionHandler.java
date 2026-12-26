package com.itsupport.commandcenter.shared.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error raised while handling a request into an RFC 9457 problem
 * ({@code application/problem+json}) with {@code type}, {@code title}, {@code status},
 * {@code detail}, {@code instance}, {@code traceId} and, for invalid input, {@code errors[]}
 * (BACKEND_ARCHITECTURE.md §7).
 *
 * <p>Responses never carry stack traces, exception class names, SQL or file paths. Unexpected
 * errors get a generic detail; the full exception is logged on the server with the same
 * {@code traceId} the client receives, so a report can be matched to the log.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String TYPE_PREFIX = "urn:itsupport:problem:";
    static final String INTERNAL_DETAIL = Messages.get("error.internal");
    static final String ACCESS_DENIED_DETAIL = Messages.get("error.access-denied");

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Problem type and title per status; other statuses keep Spring's defaults. */
    private static final Map<Integer, String[]> TYPES = Map.ofEntries(
            Map.entry(400, new String[] {"bad-request", "Bad request"}),
            Map.entry(403, new String[] {"forbidden", "Forbidden"}),
            Map.entry(404, new String[] {"not-found", "Not found"}),
            Map.entry(405, new String[] {"method-not-allowed", "Method not allowed"}),
            Map.entry(406, new String[] {"not-acceptable", "Not acceptable"}),
            Map.entry(409, new String[] {"conflict", "Conflict"}),
            Map.entry(413, new String[] {"payload-too-large", "Payload too large"}),
            Map.entry(415, new String[] {"unsupported-media-type", "Unsupported media type"}),
            Map.entry(422, new String[] {"business-rule-violation", "Business rule violated"}),
            Map.entry(500, new String[] {"internal-error", "Internal error"}),
            Map.entry(503, new String[] {"service-unavailable", "Service unavailable"}));

    @ExceptionHandler(ApplicationException.class)
    ResponseEntity<Object> handleApplicationException(ApplicationException ex, WebRequest request) {
        HttpStatus status = switch (ex) {
            case NotFoundException e -> HttpStatus.NOT_FOUND;
            case ConflictException e -> HttpStatus.CONFLICT;
            case DomainRuleViolationException e -> HttpStatus.UNPROCESSABLE_ENTITY;
            case ForbiddenOperationException e -> HttpStatus.FORBIDDEN;
            case InvalidRequestException e -> HttpStatus.BAD_REQUEST;
        };
        return problem(ex, status, ex.getMessage(), request);
    }

    /**
     * Method security ({@code @PreAuthorize}) refuses inside the handler call, so the refusal reaches
     * this advice instead of the filter chain's 403 handler; it must not fall into the 500 catch-all.
     * Same detail as the filter chain's 403.
     */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        return problem(ex, HttpStatus.FORBIDDEN, ACCESS_DENIED_DETAIL, request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleOptimisticLock(OptimisticLockingFailureException ex, WebRequest request) {
        return problem(ex, HttpStatus.CONFLICT, Messages.get("error.concurrent-change"), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex, WebRequest request) {
        return problem(ex, HttpStatus.CONFLICT, Messages.get("error.data-conflict"), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException ex, WebRequest request) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(lastNode(v.getPropertyPath().toString()), v.getMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                Messages.get("error.invalid-values"));
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        return problem(ex, HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_DETAIL, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = ex.getBody();
        body.setDetail(Messages.get("error.invalid-fields"));
        body.setProperty("errors", fieldErrors(ex.getBindingResult()));
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList();
        ProblemDetail body = ex.getBody();
        body.setDetail(Messages.get("error.invalid-values"));
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    /** Single exit for every problem: adds type, title, instance and traceId, and logs. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            complete(problem, ex, statusCode, request);
        }
        return response;
    }

    private ResponseEntity<Object> problem(Exception ex, HttpStatus status, String detail, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        return handleExceptionInternal(ex, body, new HttpHeaders(), status, request);
    }

    private void complete(ProblemDetail problem, Exception ex, HttpStatusCode statusCode, WebRequest request) {
        String[] type = TYPES.get(statusCode.value());
        if (type != null) {
            problem.setType(URI.create(TYPE_PREFIX + type[0]));
            problem.setTitle(type[1]);
        }
        if (problem.getInstance() == null) {
            String path = requestPath(request);
            if (path != null) {
                problem.setInstance(URI.create(path));
            }
        }
        String traceId = UUID.randomUUID().toString();
        problem.setProperty("traceId", traceId);
        if (statusCode.is5xxServerError()) {
            LOG.error("Request failed with status {} (traceId={})", statusCode.value(), traceId, ex);
        } else {
            LOG.debug("Request rejected with status {} (traceId={}): {}", statusCode.value(), traceId,
                    ex.getClass().getSimpleName());
        }
    }

    private static List<FieldViolation> fieldErrors(BindingResult result) {
        return result.getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message))
                .toList();
    }

    private static String lastNode(String propertyPath) {
        int dot = propertyPath.lastIndexOf('.');
        return dot < 0 ? propertyPath : propertyPath.substring(dot + 1);
    }

    @Nullable
    private static String requestPath(WebRequest request) {
        if (request instanceof NativeWebRequest nativeRequest) {
            HttpServletRequest servletRequest = nativeRequest.getNativeRequest(HttpServletRequest.class);
            if (servletRequest != null) {
                return servletRequest.getRequestURI();
            }
        }
        return null;
    }
}
