package com.nammakovai.security;

import com.nammakovai.common.exception.TooManyRequestsException;
import com.nammakovai.storage.ImageStorage;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Stops one visitor from keeping the whole server busy. Logged-in users are counted by account,
 * so they do not suffer from others behind the same address. Administrators are not limited: the
 * import scripts send thousands of requests.
 */
class RequestLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final HandlerExceptionResolver errors;

    RequestLimitFilter(RateLimiter limiter, HandlerExceptionResolver errors) {
        this.limiter = limiter;
        this.errors = errors;
    }

    /**
     * Everything counts except photos. The other way round, "only what starts with /api/", would let
     * the same address in another spelling, like /%61pi/, slip past the limit.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + ImageStorage.PUBLIC_PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication user = SecurityContextHolder.getContext().getAuthentication();
        boolean visitor = user == null || user instanceof AnonymousAuthenticationToken;
        boolean admin = !visitor && user.getAuthorities().stream()
                .anyMatch(role -> "ROLE_ADMIN".equals(role.getAuthority()));
        if (!admin) {
            try {
                limiter.check(Limit.REQUESTS, visitor ? ClientAddress.of(request) : "user " + user.getName());
            } catch (TooManyRequestsException ex) {
                // A filter runs before the controllers, so the error page has to be asked for by hand.
                errors.resolveException(request, response, null, ex);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
