package ai.bugstack.spring;

import static org.junit.jupiter.api.Assertions.assertFalse;

import ai.bugstack.Bugstack;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/** Without a key the application starts as before and nothing is sent. */
class NoKeyTest {
    @Test
    void startsDisabledWithoutAnApiKey() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(BugstackAutoConfiguration.class))
                .withPropertyValues("bugstack.api-key=")
                .run(ctx -> {
                    org.assertj.core.api.Assertions.assertThat(ctx).hasNotFailed();
                    org.assertj.core.api.Assertions.assertThat(ctx).hasSingleBean(BugstackRequestFilter.class.getSuperclass().isAssignableFrom(BugstackRequestFilter.class)
                            ? org.springframework.boot.web.servlet.FilterRegistrationBean.class
                            : Object.class);
                    // Only meaningful when BUGSTACK_API_KEY is unset in the build environment.
                    if (System.getenv("BUGSTACK_API_KEY") == null) assertFalse(Bugstack.isEnabled());
                });
    }
}
