package ma.nqiya.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import ma.nqiya.common.exception.ApiException;
import ma.nqiya.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues and rotates refresh tokens. Every refresh consumes the token and hands out a new one; presenting an already
 * consumed token means it was stolen (or replayed), so every session of that user is revoked.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Two tabs refreshing at the same moment both present the same token: that is not theft. */
    private static final Duration REUSE_GRACE = Duration.ofSeconds(30);

    private final RefreshTokenRepository tokens;
    private final AppProperties props;

    public RefreshTokenService(RefreshTokenRepository tokens, AppProperties props) {
        this.tokens = tokens;
        this.props = props;
    }

    /** @return the raw token, to be sent to the client once and never stored */
    @Transactional(propagation = Propagation.MANDATORY)
    public String issue(Long userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(userId, hash(raw), Instant.now().plus(props.jwt().refreshTtl())));
        return raw;
    }

    /** Consumes {@code raw} and returns the owner's id plus a fresh token. */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String raw) {
        RefreshToken token = tokens.findByTokenHash(hash(raw)).orElseThrow(RefreshTokenService::invalid);
        Instant now = Instant.now();
        if (token.isRevoked()) {
            if (token.getRevokedAt().isBefore(now.minus(REUSE_GRACE))) {
                log.warn("Refresh token reuse for user {}: revoking all their sessions", token.getUserId());
                tokens.revokeAllFor(token.getUserId(), now);
            }
            throw invalid();
        }
        if (token.isExpired(now)) {
            throw invalid();
        }
        token.revoke();
        return new Rotation(token.getUserId(), issue(token.getUserId()));
    }

    /** Logout: revokes the presented token only. Unknown tokens are ignored. */
    @Transactional
    public void revoke(String raw) {
        tokens.findByTokenHash(hash(raw)).ifPresent(RefreshToken::revoke);
    }

    /** Ends every session of a user, e.g. after a role change. */
    @Transactional
    public void revokeAll(Long userId) {
        tokens.revokeAllFor(userId, Instant.now());
    }

    @Scheduled(cron = "0 15 4 * * *")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void purgeExpired() {
        tokens.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
    }

    private static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalid() {
        return ApiException.unauthorized("SESSION_EXPIRED", "Your session has expired, please log in again");
    }

    public record Rotation(Long userId, String refreshToken) {
    }
}
