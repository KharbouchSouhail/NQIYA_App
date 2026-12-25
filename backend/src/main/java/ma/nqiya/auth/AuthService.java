package ma.nqiya.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;

import ma.nqiya.auth.AuthDtos.AuthResponse;
import ma.nqiya.auth.AuthDtos.RequestCodeResponse;
import ma.nqiya.common.exception.ApiException;
import ma.nqiya.config.AppProperties;
import ma.nqiya.security.JwtService;
import ma.nqiya.security.JwtService.IssuedToken;
import ma.nqiya.user.Role;
import ma.nqiya.user.User;
import ma.nqiya.user.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Passwordless login: email a 6-digit code, exchange it for a JWT. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final LoginCodeRepository codes;
    private final UserService userService;
    private final MailService mailService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;
    private final AppProperties props;

    public AuthService(LoginCodeRepository codes, UserService userService, MailService mailService,
                       JwtService jwtService, RefreshTokenService refreshTokens, AppProperties props) {
        this.codes = codes;
        this.userService = userService;
        this.mailService = mailService;
        this.jwtService = jwtService;
        this.refreshTokens = refreshTokens;
        this.props = props;
    }

    @Transactional
    public RequestCodeResponse requestCode(String rawEmail) {
        String email = normalize(rawEmail);
        AppProperties.Auth auth = props.auth();
        Instant windowStart = Instant.now().minus(auth.codeWindow());
        if (codes.countByEmailAndCreatedAtAfter(email, windowStart) >= auth.maxCodesPerWindow()) {
            log.warn("Login code flood for {}", mask(email));
            throw ApiException.tooManyRequests("Too many codes requested, please wait a few minutes");
        }
        codes.consumeAllFor(email);

        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        codes.save(new LoginCode(email, hash(email, code), Instant.now().plus(auth.codeTtl())));
        boolean sent = mailService.sendLoginCode(email, code);
        return new RequestCodeResponse(sent, auth.devMode() ? code : null);
    }

    /**
     * Failed attempts are committed even though the method then throws, so brute-forcing is capped.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult verify(String rawEmail, String code) {
        String email = normalize(rawEmail);
        LoginCode loginCode = codes.findFirstByEmailAndConsumedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> failedLogin(email));
        if (!loginCode.isUsable(Instant.now(), props.auth().maxAttempts())) {
            throw failedLogin(email);
        }
        loginCode.registerAttempt();
        boolean matches = MessageDigest.isEqual(
                loginCode.getCodeHash().getBytes(StandardCharsets.US_ASCII),
                hash(email, code).getBytes(StandardCharsets.US_ASCII));
        if (!matches) {
            throw failedLogin(email);
        }
        loginCode.consume();

        boolean newUser = userService.findByEmail(email).isEmpty();
        User user = userService.findOrCreate(email);
        if (props.adminEmails().stream().anyMatch(email::equalsIgnoreCase) && !user.isAdmin()) {
            user.setRole(Role.ADMIN);
        }
        IssuedToken token = jwtService.issue(user);
        return new LoginResult(new AuthResponse(token.value(), token.expiresAt(), newUser, userService.toMe(user)),
                refreshTokens.issue(user.getId()));
    }

    /** Trades a refresh token for a new access token and a new refresh token (rotation). */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw ApiException.unauthorized("NO_SESSION", "Please log in");
        }
        RefreshTokenService.Rotation rotation = refreshTokens.rotate(rawRefreshToken);
        User user = userService.findById(rotation.userId())
                .orElseThrow(() -> ApiException.unauthorized("SESSION_EXPIRED", "Please log in"));
        IssuedToken token = jwtService.issue(user);
        return new LoginResult(new AuthResponse(token.value(), token.expiresAt(), false, userService.toMe(user)),
                rotation.refreshToken());
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokens.revoke(rawRefreshToken);
        }
    }

    /** Jury demo: logs into the seeded demo account. Refused unless {@code app.demo.enabled} is on. */
    @Transactional
    public LoginResult demoLogin() {
        if (!props.demo().enabled()) {
            throw ApiException.forbidden("DEMO_DISABLED", "Demo mode is off");
        }
        User user = userService.findByEmail("jury@demo.nqiya.ma")
                .orElseThrow(() -> ApiException.conflict("DEMO_NOT_SEEDED",
                        "Demo data is not seeded yet: run `npm run seed:demo`"));
        IssuedToken token = jwtService.issue(user);
        return new LoginResult(new AuthResponse(token.value(), token.expiresAt(), false, userService.toMe(user)),
                refreshTokens.issue(user.getId()));
    }

    @Scheduled(cron = "0 0 4 * * *")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void purgeOldCodes() {
        codes.deleteOlderThan(Instant.now().minus(1, ChronoUnit.DAYS));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String hash(String email, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((email + ':' + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException failedLogin(String email) {
        log.warn("Failed login attempt for {}", mask(email));
        return ApiException.unauthorized("INVALID_CODE", "This code is wrong or expired");
    }

    /** Keeps logs useful without writing full email addresses into them. */
    static String mask(String email) {
        int at = email.indexOf('@');
        return at <= 1 ? "***" + email.substring(Math.max(at, 0)) : email.charAt(0) + "***" + email.substring(at);
    }

    /** @param refreshToken raw value for the HttpOnly cookie, never put in a response body */
    public record LoginResult(AuthResponse response, String refreshToken) {
    }
}
