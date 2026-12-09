package com.specmorrow.infra.configuration.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/** Logs every exception a controller throws, then lets the advices render the response. */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiExceptionLogger implements HandlerExceptionResolver {
    @Override
    public ModelAndView resolveException(final HttpServletRequest request, final HttpServletResponse response,
            final Object handler, final Exception exception) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            // The detail is PII-free by spec; the exception message may not be.
            log.warn("{} {} -> {}: {}", request.getMethod(), request.getRequestURI(), error.getStatusCode().value(),
                    error.getBody().getDetail());
        } else {
            log.error("{} {} failed", request.getMethod(), request.getRequestURI(), exception);
        }
        return null;
    }
}
