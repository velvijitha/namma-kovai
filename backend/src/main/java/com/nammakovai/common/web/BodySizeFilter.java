package com.nammakovai.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Refuses huge requests before anybody reads them. Our largest form, a place with all its texts,
 * is about 20 KB, but without a limit a stranger could send 30 MB to the login page. Photos are
 * sent as "multipart" and have their own limit in application.yaml.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class BodySizeFilter extends OncePerRequestFilter {

    static final long MOST_BYTES = 256 * 1024;

    private final HandlerExceptionResolver errors;

    public BodySizeFilter(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String type = request.getContentType();
        return type != null && type.toLowerCase().startsWith(MediaType.MULTIPART_FORM_DATA_VALUE);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MOST_BYTES) {
            refuse(request, response, HttpStatus.CONTENT_TOO_LARGE, "This request is too large.");
        } else if (request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
            // Sent in pieces without saying how much will come. Browsers never do that for a form.
            refuse(request, response, HttpStatus.LENGTH_REQUIRED, "The request must say how long it is.");
        } else {
            chain.doFilter(request, response);
        }
    }

    private void refuse(HttpServletRequest request, HttpServletResponse response, HttpStatusCode status, String why) {
        // Do not read the rest: close the connection instead.
        response.setHeader(HttpHeaders.CONNECTION, "close");
        errors.resolveException(request, response, null,
                new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, why), null));
    }
}
