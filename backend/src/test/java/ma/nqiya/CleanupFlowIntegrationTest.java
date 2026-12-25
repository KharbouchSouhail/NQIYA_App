package ma.nqiya;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.imageio.ImageIO;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * End-to-end happy path on a real PostgreSQL: login → report → publish → join → QR check-in → finish → payout → shop.
 * Uses the stub AI checker.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.ai.provider=stub", "app.auth.dev-mode=true", "app.admin-emails=admin@nqiya.ma",
                "app.jwt.secret=integration-test-secret-0123456789-abcdefghij",
                "app.abuse.min-cleanup-duration=0s",
                // the limiter is unit-tested; here every test logs in from 127.0.0.1
                "app.rate-limit.enabled=false"})
class CleanupFlowIntegrationTest {

    private static final EmbeddedPostgres PG;

    static {
        try {
            PG = EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        PG.close();
    }

    @Value("${local.server.port}")
    int port;

    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void fullCleanupLoop() {
        String organizer = login("organizer@nqiya.ma");
        String volunteer = login("volunteer@nqiya.ma");

        // 1. Spot a mess: AI gate on the BEFORE photo
        Map<String, Object> draft = upload("/api/spots/analyze", organizer, photo(1));
        assertThat(draft.get("accepted")).isEqualTo(true);

        // 2. Publish a public cleanup
        Map<String, Object> spot = http.post().uri("/api/spots").header("Authorization", "Bearer " + organizer)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("photoId", draft.get("photoId"), "title", "Plastic on the beach",
                        "latitude", 33.7166, "longitude", -7.3542, "accuracyMeters", 12,
                        "visibility", "PUBLIC", "anonymous", false,
                        "meetingAt", Instant.now().plus(1, ChronoUnit.DAYS).toString()))
                .retrieve().body(MAP);
        Long spotId = ((Number) spot.get("id")).longValue();
        assertThat(spot.get("status")).isEqualTo("DIRTY");

        // The map shows it to anonymous visitors within 10 km
        List<Map<String, Object>> nearby = http.get()
                .uri("/api/spots?lat=33.72&lng=-7.35&radiusKm=5&status=DIRTY").retrieve().body(LIST);
        assertThat(nearby).extracting(m -> ((Number) m.get("id")).longValue()).contains(spotId);

        // 3. Volunteer joins, organizer scans the volunteer's QR ticket
        post("/api/spots/" + spotId + "/join", volunteer, null);
        String ticket = (String) get("/api/me", volunteer).get("ticketCode");
        Map<String, Object> checkIn = post("/api/spots/" + spotId + "/check-in", organizer, Map.of("ticketCode", ticket));
        assertThat(checkIn.get("spotStatus")).isEqualTo("CLEANING");
        assertThat(((Number) checkIn.get("checkedInCount")).intValue()).isEqualTo(2);

        // Only the organizer may finish
        assertThatThrownBy(() -> upload("/api/spots/" + spotId + "/finish", volunteer, photo(2)))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);

        // 4. Finish with the AFTER photo -> everyone checked in is paid
        Map<String, Object> finish = upload("/api/spots/" + spotId + "/finish", organizer, photo(3));
        assertThat(finish.get("passed")).isEqualTo(true);
        assertThat(finish.get("paidVolunteers")).isEqualTo(2);

        Map<String, Object> organizerMe = get("/api/me", organizer);
        assertThat(organizerMe.get("xp")).isEqualTo(150);
        // 150 coins + 100 coins Silver level-up gift
        assertThat(organizerMe.get("coins")).isEqualTo(250);
        Map<String, Object> volunteerMe = get("/api/me", volunteer);
        assertThat(volunteerMe.get("xp")).isEqualTo(100);
        assertThat(volunteerMe.get("completedCleanups")).isEqualTo(1);

        // 5. Shop: buy an 80-coin voucher and redeem it
        List<Map<String, Object>> vouchers = http.get().uri("/api/shop/vouchers").retrieve().body(LIST);
        Object cheapest = vouchers.getFirst().get("id");
        Map<String, Object> purchase = post("/api/shop/vouchers/" + cheapest + "/buy", volunteer, null);
        assertThat(purchase.get("coinsLeft")).isEqualTo(200 - 80);
        Map<?, ?> item = (Map<?, ?>) purchase.get("item");
        Map<String, Object> redeemed = post("/api/wallet/" + item.get("id") + "/redeem", volunteer, null);
        assertThat(redeemed.get("status")).isEqualTo("USED");
        // another user can't use this voucher
        assertThatThrownBy(() -> post("/api/wallet/" + item.get("id") + "/redeem", organizer, null))
                .isInstanceOf(HttpClientErrorException.NotFound.class);

        // Leaderboard puts the organizer first
        Map<String, Object> board = http.get().uri("/api/leaderboard").retrieve().body(MAP);
        List<?> top = (List<?>) board.get("top");
        assertThat(((Map<?, ?>) top.getFirst()).get("displayName")).isEqualTo("organizer");
    }

    @Test
    void wrongLoginCodeIsRejected() {
        http.post().uri("/api/auth/request-code").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", "someone@nqiya.ma")).retrieve().body(MAP);
        assertThatThrownBy(() -> http.post().uri("/api/auth/verify").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", "someone@nqiya.ma", "code", "000000")).retrieve().body(MAP))
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void adminEndpointsRequireAdminRole() {
        String user = login("plain@nqiya.ma");
        assertThatThrownBy(() -> get("/api/admin/stats", user)).isInstanceOf(HttpClientErrorException.Forbidden.class);
        String admin = login("admin@nqiya.ma");
        assertThat(get("/api/admin/stats", admin)).containsKey("users");
    }

    @Test
    void uploadsAreReEncodedAndStrippedOfMetadata() throws IOException {
        String user = login("photographer@nqiya.ma");
        Map<String, Object> draft = upload("/api/spots/analyze", user, photo(10));
        byte[] stored = http.get().uri("/api/photos/" + draft.get("photoId")).retrieve().body(byte[].class);
        assertThat(stored).isNotEqualTo(photo(10));
        assertThat(ImageIO.read(new ByteArrayInputStream(stored))).isNotNull();
        // the JPEG is rebuilt from pixels only: no EXIF segment survives
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");

        // a file that only claims to be a JPEG is refused
        byte[] fake = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> upload("/api/spots/analyze", user, fake))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    @Test
    void thePictureOfAPublishedReportCannotBeReused() {
        String first = login("first@nqiya.ma");
        Map<String, Object> draft = upload("/api/spots/analyze", first, photo(20));
        publish(first, draft.get("photoId"), 34.0201, -6.8301);

        String copycat = login("copycat@nqiya.ma");
        Map<String, Object> again = upload("/api/spots/analyze", copycat, photo(20));
        assertThat(again.get("accepted")).isEqualTo(false);
        assertThat(again.get("photoId")).isNull();
    }

    @Test
    void secondReportOnTheSameSpotIsRefused() {
        String user = login("reporter@nqiya.ma");
        publish(user, upload("/api/spots/analyze", user, photo(30)).get("photoId"), 35.7595, -5.8340);
        Object other = upload("/api/spots/analyze", user, photo(31)).get("photoId");
        assertThatThrownBy(() -> publish(user, other, 35.75955, -5.83405))
                .isInstanceOf(HttpClientErrorException.Conflict.class);
    }

    @Test
    void cannotPublishSomeoneElsesPhoto() {
        String owner = login("owner@nqiya.ma");
        Object photoId = upload("/api/spots/analyze", owner, photo(40)).get("photoId");
        String thief = login("thief@nqiya.ma");
        assertThatThrownBy(() -> publish(thief, photoId, 31.6295, -7.9811))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    @Test
    void refreshTokenRotatesAndReplayIsRefused() {
        String email = "session@nqiya.ma";
        Map<String, Object> sent = http.post().uri("/api/auth/request-code").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email)).retrieve().body(MAP);
        ResponseEntity<Map<String, Object>> verified = http.post().uri("/api/auth/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "code", sent.get("devCode"))).retrieve().toEntity(MAP);
        String setCookie = verified.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/auth");
        assertThat(verified.getBody()).doesNotContainKey("refreshToken");
        String first = cookieValue(setCookie);

        ResponseEntity<Map<String, Object>> refreshed = refresh(first);
        String second = cookieValue(refreshed.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertThat(second).isNotEqualTo(first);
        assertThat(get("/api/me", (String) refreshed.getBody().get("token"))).containsEntry("email", email);

        // a consumed token is single-use
        assertThatThrownBy(() -> refresh(first)).isInstanceOf(HttpClientErrorException.Unauthorized.class);

        // logout revokes the current one
        http.post().uri("/api/auth/logout").header(HttpHeaders.COOKIE, "nqiya_refresh=" + second)
                .retrieve().toBodilessEntity();
        assertThatThrownBy(() -> refresh(second)).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void unsignedTokensAreRejected() {
        String forged = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxIiwicm9sZXMiOlsiQURNSU4iXX0.";
        assertThatThrownBy(() -> get("/api/admin/stats", forged))
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Object> publish(String token, Object photoId, double lat, double lng) {
        return http.post().uri("/api/spots").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("photoId", photoId, "title", "Litter", "latitude", lat, "longitude", lng,
                        "accuracyMeters", 10, "visibility", "PRIVATE", "anonymous", false))
                .retrieve().body(MAP);
    }

    private ResponseEntity<Map<String, Object>> refresh(String refreshToken) {
        return http.post().uri("/api/auth/refresh").header(HttpHeaders.COOKIE, "nqiya_refresh=" + refreshToken)
                .retrieve().toEntity(MAP);
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    /** A real JPEG of random 8x8 blocks: every seed gives a different picture (and perceptual hash). */
    private static byte[] photo(int seed) {
        Random random = new Random(seed);
        BufferedImage image = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (x % 8 == 0 && y % 8 == 0) {
                    int rgb = random.nextInt(0xFFFFFF);
                    for (int dy = 0; dy < 8; dy++) {
                        for (int dx = 0; dx < 8; dx++) {
                            image.setRGB(x + dx, y + dy, rgb);
                        }
                    }
                }
            }
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpeg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
    };

    private String login(String email) {
        Map<String, Object> sent = http.post().uri("/api/auth/request-code").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email)).retrieve().body(MAP);
        Map<String, Object> auth = http.post().uri("/api/auth/verify").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "code", sent.get("devCode"))).retrieve().body(MAP);
        return (String) auth.get("token");
    }

    private Map<String, Object> get(String uri, String token) {
        return http.get().uri(uri).header("Authorization", "Bearer " + token).retrieve().body(MAP);
    }

    private Map<String, Object> post(String uri, String token, Object body) {
        var req = http.post().uri(uri).header("Authorization", "Bearer " + token);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return req.retrieve().body(MAP);
    }

    private Map<String, Object> upload(String uri, String token, byte[] bytes) {
        LinkedMultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("photo", new org.springframework.http.HttpEntity<>(new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "photo.jpg";
            }
        }, jpegHeaders()));
        return http.post().uri(uri).header("Authorization", "Bearer " + token)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(parts).retrieve().body(MAP);
    }

    private static org.springframework.http.HttpHeaders jpegHeaders() {
        var headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        return headers;
    }
}
