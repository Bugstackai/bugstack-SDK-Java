// SPDX-License-Identifier: Apache-2.0
package ai.bugstack.spring;

import ai.bugstack.Bugstack;
import ai.bugstack.RequestInfo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Reports a request that failed: an exception escaped the application, or the
 * response ended with a 5xx and the request had raised an exception. An
 * exception the application answered with a 4xx (validation, not found) is not
 * a bug report. The route is Spring's matched template, never the URL.
 */
public class BugstackRequestFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException | Error e) {
            report(request, unwrap(e), 500);
            throw e;
        }
        int status = response.getStatus();
        if (status >= 500) {
            Object recorded = request.getAttribute(BugstackExceptionRecorder.ATTRIBUTE);
            if (recorded instanceof Throwable) report(request, (Throwable) recorded, status);
        }
    }

    private static void report(HttpServletRequest request, Throwable error, int status) {
        try {
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            String route = pattern instanceof String ? (String) pattern : null;
            Bugstack.captureException(error, new RequestInfo(route, request.getMethod(), status));
        } catch (RuntimeException ignored) {
            // Reporting must never change the response.
        }
    }

    /** The application's exception, not the container's wrapper around it. */
    private static Throwable unwrap(Throwable e) {
        Throwable t = e;
        while (t instanceof ServletException && t.getCause() != null) t = t.getCause();
        return t;
    }
}
