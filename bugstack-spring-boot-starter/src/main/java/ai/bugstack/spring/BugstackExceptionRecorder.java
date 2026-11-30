// SPDX-License-Identifier: Apache-2.0
package ai.bugstack.spring;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/**
 * First in Spring MVC's resolver chain, and resolves nothing: it only notes the
 * exception the request raised, so {@link BugstackRequestFilter} can report it
 * if the request still ends in a 5xx after the application's own
 * {@code @ExceptionHandler}s ran.
 */
public class BugstackExceptionRecorder implements HandlerExceptionResolver, Ordered {
    static final String ATTRIBUTE = BugstackExceptionRecorder.class.getName() + ".EXCEPTION";

    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        request.setAttribute(ATTRIBUTE, ex);
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
