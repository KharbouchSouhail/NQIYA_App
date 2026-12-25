package ma.nqiya.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionSafetyCheckTest {

    private static final String STRONG = "f3Kq9-zR2w8xP0vL7mN4bC6dE1aG5hJ3kT9uY2iO8pQ";

    @Test
    void prodRefusesToStartWithUnsafeSettings() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProductionSafetyCheck check = new ProductionSafetyCheck(
                props("change-me-to-a-long-random-string-of-32-plus-chars", true, "stub"), env);
        assertThatThrownBy(check::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET")
                .hasMessageContaining("AUTH_DEV_MODE")
                .hasMessageContaining("AI_PROVIDER=stub")
                .hasMessageContaining("SMTP");
    }

    @Test
    void safeProdConfigurationPasses() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.mail.host", "smtp.example.com")
                .withProperty("spring.datasource.password", "a-long-random-db-password");
        env.setActiveProfiles("prod");
        ProductionSafetyCheck check = new ProductionSafetyCheck(props(STRONG, false, "groq"), env);
        assertThat(check.problems()).isEmpty();
        check.afterPropertiesSet();
    }

    @Test
    void outsideProdProblemsAreOnlyWarnings() {
        ProductionSafetyCheck check = new ProductionSafetyCheck(props(STRONG, true, "stub"), new MockEnvironment());
        assertThat(check.problems()).isNotEmpty();
        check.afterPropertiesSet();
    }

    private static AppProperties props(String secret, boolean devMode, String ai) {
        return new AppProperties(
                new AppProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(30), "nqiya"),
                new AppProperties.Auth(devMode, Duration.ofMinutes(10), 5, 5, Duration.ofMinutes(15), true),
                null, new AppProperties.Ai(ai, null, null), null, null, List.of(), null, null, null, null);
    }
}
