package ma.nqiya.config;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Refuses to start the {@code prod} profile with a configuration that would be unsafe on the internet,
 * and warns about the same problems everywhere else.
 */
@Component
public class ProductionSafetyCheck implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ProductionSafetyCheck.class);

    /** Secrets that are public because they appear in this repository. */
    private static final Set<String> KNOWN_SECRETS = Set.of(
            "change-me-to-a-long-random-string-of-32-plus-chars",
            "dev-only-secret-change-me-please-32bytes-min!",
            "local-dev-secret-not-for-production-use-0123456789");

    private final AppProperties props;
    private final Environment env;

    public ProductionSafetyCheck(AppProperties props, Environment env) {
        this.props = props;
        this.env = env;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> problems = problems();
        if (problems.isEmpty()) {
            return;
        }
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("Unsafe production configuration:\n - " + String.join("\n - ", problems));
        }
        problems.forEach(p -> log.warn("Not production-ready: {}", p));
    }

    List<String> problems() {
        List<String> problems = new ArrayList<>();
        String secret = props.jwt().secret();
        if (secret == null || KNOWN_SECRETS.contains(secret)) {
            problems.add("JWT_SECRET is a public example value: generate one with `openssl rand -base64 48`");
        } else if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            problems.add("JWT_SECRET must be at least 32 bytes long");
        }
        if (props.auth().devMode()) {
            problems.add("AUTH_DEV_MODE=true returns login codes in API responses");
        }
        if (!props.auth().secureCookie()) {
            problems.add("AUTH_COOKIE_SECURE=false sends the session cookie over plain HTTP");
        }
        if ("stub".equalsIgnoreCase(props.ai().provider())) {
            problems.add("AI_PROVIDER=stub accepts every photo without checking it");
        }
        if (env.getProperty("spring.mail.host", "").isBlank()) {
            problems.add("No SMTP server (SMTP_HOST): users can't receive their login codes");
        }
        if (!props.rateLimit().enabled()) {
            problems.add("RATE_LIMIT_ENABLED=false leaves login and AI endpoints open to abuse");
        }
        if (props.demo().enabled()) {
            problems.add("DEMO_MODE=true exposes seeded demo data and the demo login");
        }
        if ("nqiya".equals(env.getProperty("spring.datasource.password"))) {
            problems.add("DB_PASSWORD is the default 'nqiya'");
        }
        return problems;
    }
}
