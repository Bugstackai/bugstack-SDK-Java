// SPDX-License-Identifier: Apache-2.0
package ai.bugstack.spring;

import ai.bugstack.Bugstack;
import ai.bugstack.BugstackOptions;
import ai.bugstack.Transport;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Starts the SDK from {@code bugstack.*} and, in a servlet web app, reports
 * every request that fails with a 5xx, with the route template Spring matched.
 */
@AutoConfiguration
@EnableConfigurationProperties(BugstackProperties.class)
public class BugstackAutoConfiguration {

    /** The SDK itself: initialized with the context, flushed and stopped with it. */
    @Bean(destroyMethod = "destroy")
    public BugstackLifecycle bugstackLifecycle(BugstackProperties properties, ObjectProvider<Transport> transport) {
        BugstackOptions.Builder b = BugstackOptions.builder()
                .enabled(properties.isEnabled())
                .debug(properties.isDebug())
                .captureUncaught(properties.isCaptureUncaught())
                .framework("spring-boot", SpringBootVersion.getVersion());
        if (properties.getApiKey() != null) b.apiKey(properties.getApiKey());
        if (properties.getEndpoint() != null) b.endpoint(properties.getEndpoint());
        if (properties.getEnvironment() != null) b.environment(properties.getEnvironment());
        if (properties.getRelease() != null) b.release(properties.getRelease());
        Transport t = transport.getIfAvailable();
        if (t != null) b.transport(t);
        Bugstack.init(b.build());
        return new BugstackLifecycle();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(HandlerExceptionResolver.class)
    static class WebCapture {
        @Bean
        public BugstackExceptionRecorder bugstackExceptionRecorder() {
            return new BugstackExceptionRecorder();
        }

        @Bean
        public FilterRegistrationBean<BugstackRequestFilter> bugstackRequestFilter() {
            FilterRegistrationBean<BugstackRequestFilter> reg = new FilterRegistrationBean<>(new BugstackRequestFilter());
            reg.setName("bugstackRequestFilter");
            reg.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
            return reg;
        }
    }

    /** Sends what is queued when the application shuts down. */
    public static class BugstackLifecycle implements DisposableBean {
        @Override
        public void destroy() {
            Bugstack.close();
        }
    }
}
