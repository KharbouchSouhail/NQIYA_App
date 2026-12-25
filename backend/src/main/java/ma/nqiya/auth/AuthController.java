package ma.nqiya.auth;

import java.time.Duration;

import jakarta.validation.Valid;
import ma.nqiya.auth.AuthDtos.AuthResponse;
import ma.nqiya.auth.AuthDtos.RequestCodeRequest;
import ma.nqiya.auth.AuthDtos.RequestCodeResponse;
import ma.nqiya.auth.AuthDtos.VerifyCodeRequest;
import ma.nqiya.auth.AuthService.LoginResult;
import ma.nqiya.config.AppProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The access token travels in the response body and lives only in the SPA's memory; the refresh token lives in an
 * HttpOnly cookie scoped to {@code /api/auth}, out of reach of any script.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "nqiya_refresh";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;
    private final AppProperties props;

    public AuthController(AuthService authService, AppProperties props) {
        this.authService = authService;
        this.props = props;
    }

    @PostMapping("/request-code")
    public RequestCodeResponse requestCode(@Valid @RequestBody RequestCodeRequest request) {
        return authService.requestCode(request.email());
    }

    @PostMapping("/verify")
    public ResponseEntity<AuthResponse> verify(@Valid @RequestBody VerifyCodeRequest request) {
        return withCookie(authService.verify(request.email(), request.code()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        return withCookie(authService.refresh(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        authService.logout(token);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .build();
    }

    /** Jury demo login: only available when the server runs with DEMO_MODE=true. */
    @PostMapping("/demo")
    public ResponseEntity<AuthResponse> demo() {
        return withCookie(authService.demoLogin());
    }

    private ResponseEntity<AuthResponse> withCookie(LoginResult result) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(result.refreshToken(), props.jwt().refreshTtl()).toString())
                .body(result.response());
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(props.auth().secureCookie())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
