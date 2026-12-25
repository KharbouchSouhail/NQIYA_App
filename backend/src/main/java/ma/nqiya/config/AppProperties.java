package ma.nqiya.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed application settings, bound from the {@code app.*} namespace.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Auth auth,
        Mail mail,
        Ai ai,
        Cors cors,
        Uploads uploads,
        List<String> adminEmails,
        RateLimit rateLimit,
        Abuse abuse,
        Brand brand,
        Demo demo) {

    public AppProperties {
        adminEmails = adminEmails == null ? List.of() : adminEmails;
        rateLimit = rateLimit == null ? new RateLimit(true) : rateLimit;
        abuse = abuse == null ? Abuse.DEFAULTS : abuse;
        brand = brand == null ? Brand.DEFAULTS : brand;
        demo = demo == null ? Demo.DISABLED : demo;
    }

    /**
     * @param ttl        lifetime of an access token (keep it short: it can't be revoked)
     * @param refreshTtl lifetime of a refresh token, which is stored server-side and can be revoked
     */
    public record Jwt(String secret, Duration ttl, Duration refreshTtl, String issuer) {
    }

    /**
     * @param devMode      when true the login code is logged and echoed in the API response (never enable in production)
     * @param secureCookie sets the {@code Secure} flag on the refresh cookie (needs HTTPS, or http://localhost)
     */
    public record Auth(boolean devMode, Duration codeTtl, int maxAttempts, int maxCodesPerWindow, Duration codeWindow,
                       boolean secureCookie) {
    }

    public record Mail(String from) {
    }

    /**
     * @param provider {@code groq} or {@code gemini} for a real model, {@code stub} for an offline checker used in
     *                 development
     */
    public record Ai(String provider, Groq groq, Gemini gemini) {
    }

    public record Groq(String apiKey, String baseUrl, List<String> models, Duration timeout) {
    }

    public record Gemini(String apiKey, String baseUrl, List<String> models, Duration timeout) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Uploads(long maxBytes) {
    }

    /** @param enabled per-IP request limits on sensitive endpoints */
    public record RateLimit(boolean enabled) {
    }

    /**
     * Anti-cheat limits on the reward loop.
     *
     * @param maxReportsPerDay          spots one user may publish per 24 h
     * @param maxAiChecksPerDay         AI photo checks one user may trigger per 24 h (they cost money)
     * @param maxPaidCleanupsPerDay     cleanups one user is paid for per 24 h; extra ones still count but pay nothing
     * @param minCleanupDuration        minimum time between the on-site start and the AFTER photo
     * @param duplicateSpotRadiusMeters no new report this close to an open spot
     * @param duplicatePhotoMaxDistance perceptual-hash distance (0-64) under which two photos are the same picture
     */
    public record Abuse(int maxReportsPerDay, int maxAiChecksPerDay, int maxPaidCleanupsPerDay,
                        Duration minCleanupDuration, int duplicateSpotRadiusMeters, int duplicatePhotoMaxDistance) {

        static final Abuse DEFAULTS = new Abuse(5, 30, 3, Duration.ofMinutes(10), 25, 4);
    }

    /**
     * Public product identity. The domain is configuration, never written into the UI.
     *
     * @param domain the public domain (no scheme), used for share links and e-mail addresses
     */
    public record Brand(String name, String domain, String tagline, String contactEmail) {

        static final Brand DEFAULTS = new Brand("NQIYA", "nqiya.ma",
                "Spot a mess. Clean it together. Level up.", "contact@nqiya.ma");

        public Brand {
            name = isBlank(name) ? DEFAULTS.name : name.trim();
            domain = isBlank(domain) ? DEFAULTS.domain : domain.trim();
            tagline = isBlank(tagline) ? DEFAULTS.tagline : tagline.trim();
            contactEmail = isBlank(contactEmail) ? DEFAULTS.contactEmail : contactEmail.trim();
        }
    }

    /**
     * Jury demonstration mode. Seeded objects are flagged {@code is_demo} and are never listed unless this is on.
     * Forbidden under the {@code prod} profile (see {@link ProductionSafetyCheck}).
     *
     * @param seedAndExit seed the demo dataset at startup, then exit (used by {@code npm run seed:demo})
     */
    public record Demo(boolean enabled, boolean seedAndExit) {

        static final Demo DISABLED = new Demo(false, false);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
