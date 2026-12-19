package com.itsupport.commandcenter.audit.infrastructure;

import com.itsupport.commandcenter.audit.application.ClientAddressPort;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Client address of the HTTP request handled by the current thread. Uses the socket peer address
 * only: {@code X-Forwarded-For} is never read here, because a client can forge it. Behind the
 * reverse proxy the real address arrives once the server trusts the proxy's forwarded headers
 * (Spring Boot {@code server.forward-headers-strategy}), which rewrites the remote address.
 */
@Component
public class RequestClientAddressAdapter implements ClientAddressPort {

    @Override
    public Optional<String> currentClientAddress() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            String address = servlet.getRequest().getRemoteAddr();
            return address == null || address.isBlank() ? Optional.empty() : Optional.of(address);
        }
        return Optional.empty();
    }
}
