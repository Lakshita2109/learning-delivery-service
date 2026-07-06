package com.xebia.lms.learningdelivery.interfaces.filter;

import com.xebia.lms.learningdelivery.util.TraceUtil;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Servlet filter that reads the gateway-injected trace ID and stores it in
 * the SLF4J MDC for structured log correlation (SDD LLD §3.6).
 *
 * <p>Order is set to {@code -100} so this runs before Spring Security filters.
 * The trace ID is cleared from MDC on response to prevent leakage across
 * thread-pooled requests.
 */
@Slf4j
@Component
@Order(-100)
public class TraceContextFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String traceId = TraceUtil.fromRequest(httpRequest);
        TraceUtil.setMdc(traceId);

        // Echo the trace ID back in the response so clients can correlate
        httpResponse.setHeader("X-Trace-Id", traceId);

        try {
            chain.doFilter(request, response);
        } finally {
            TraceUtil.clearMdc();
        }
    }
}
