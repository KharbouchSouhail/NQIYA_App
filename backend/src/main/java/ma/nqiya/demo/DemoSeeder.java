package ma.nqiya.demo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import javax.imageio.ImageIO;

import ma.nqiya.config.AppProperties;
import ma.nqiya.geo.GeoIndex;
import ma.nqiya.photo.ImageSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Jury demo dataset: 20 Casablanca spots in the three states, demo accounts at different ranks, an organisation and
 * a sponsored mission. Every row is flagged {@code is_demo} so it never appears in a real production feed.
 * Idempotent: running it twice does nothing.
 */
@Component
@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    static final String JURY_EMAIL = "jury@demo.nqiya.ma";
    static final String DEMO_ADMIN_EMAIL = "moderateur@demo.nqiya.ma";
    private static final String ORGANIZER_EMAIL = "salma@demo.nqiya.ma";
    private static final String ORGANIZER2_EMAIL = "youssef@demo.nqiya.ma";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final GeoIndex geo;
    private final AppProperties props;
    private final ConfigurableApplicationContext context;

    public DemoSeeder(JdbcTemplate jdbc, TransactionTemplate tx, GeoIndex geo, AppProperties props,
                      ConfigurableApplicationContext context) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.geo = geo;
        this.props = props;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.demo().enabled()) {
            return;
        }
        try {
            seedIfEmpty();
        } catch (RuntimeException e) {
            log.error("Demo seeding failed: {}", e.getMessage(), e);
            if (props.demo().seedAndExit()) {
                System.exit(1);
            }
            return;
        }
        if (props.demo().seedAndExit()) {
            log.info("Demo dataset ready, exiting (app.demo.seed-and-exit=true)");
            System.exit(SpringApplication.exit(context, () -> 0));
        }
    }

    private void seedIfEmpty() {
        Long existing = jdbc.queryForObject("select count(*) from spot where is_demo = true", Long.class);
        if (existing != null && existing > 0) {
            ensurePendingReview();
            log.info("Demo dataset already present ({} demo spots), nothing to do", existing);
            return;
        }
        tx.executeWithoutResult(status -> seed());
        log.info("Seeded demo dataset: 20 spots, demo accounts, one organisation and one pending review");
    }

    /**
     * Older demo databases predate the review queue. Add the example pending photo once, but never
     * again after an admin has decided it (any non-NONE review status means the flow was exercised).
     */
    private void ensurePendingReview() {
        Long reviews = jdbc.queryForObject("select count(*) from photo where review_status <> 'NONE'", Long.class);
        if (reviews != null && reviews > 0) {
            return;
        }
        List<Long> owner = jdbc.queryForList("select id from app_user where email = 'amine@demo.nqiya.ma'", Long.class);
        if (owner.isEmpty()) {
            return;
        }
        pendingReviewPhoto(owner.getFirst(), "C'etait bien un tas de dechets au coin de la rue.",
                "Photo floue et cadrage trop large", 0.72);
        log.info("Added the demo photo waiting for human review");
    }

    private void seed() {
        long jury = user(JURY_EMAIL, "Jury NQIYA", "USER", 420, 900, "DMOJURY1");
        user(DEMO_ADMIN_EMAIL, "Moderateur demo", "ADMIN", 180, 300, "DMOADMIN");
        long salma = user(ORGANIZER_EMAIL, "Salma", "USER", 680, 1250, "DMOORG01");
        long youssef = user(ORGANIZER2_EMAIL, "Youssef", "USER", 1520, 2100, "DMOORG02");
        long amine = user("amine@demo.nqiya.ma", "Amine", "USER", 260, 400, "DMOVOL01");
        long khadija = user("khadija@demo.nqiya.ma", "Khadija", "USER", 340, 520, "DMOVOL02");
        long mehdi = user("mehdi@demo.nqiya.ma", "Mehdi", "USER", 90, 120, "DMOVOL03");
        long imane = user("imane@demo.nqiya.ma", "Imane", "USER", 45, 60, "DMOVOL04");
        long[] volunteers = {amine, khadija, mehdi, imane};
        long[] organizers = {salma, youssef};

        long orgId = organization(salma);
        Long sponsoredSpotId = null;

        Object[][] definitions = {
                {"Depot sauvage pres de la Corniche", "Plastique et cartons abandonnes le long du chemin.", 33.5900, -7.6800, "WASTE", "DIRTY", 20, 40, 3},
                {"Sable propre a Ain Diab", "Zone nettoyee par les voisins le week-end dernier.", 33.5920, -7.6300, "WASTE", "CLEAN", 15, 30, 4},
                {"Detritus au marche Anfa", "Sacs eclates autour des etals.", 33.5850, -7.6300, "WASTE", "CLEANING", 30, 55, 5},
                {"Papiers dans le parc Gauthier", "Journal et emballages sous les arbres.", 33.5900, -7.6200, "WASTE", "DIRTY", 10, 25, 2},
                {"Front de mer propre", "Grand nettoyage citoyen termine.", 33.6000, -7.6100, "WASTE", "CLEAN", 40, 70, 6},
                {"Gravois a Roches Noires", "Depot de gravats sur le trottoir.", 33.6050, -7.5800, "WASTE", "DIRTY", 50, 90, 3},
                {"Plastique a Hay Mohammadi", "Bouteilles accumulees au coin de la rue.", 33.5900, -7.5400, "WASTE", "CLEANING", 25, 45, 4},
                {"Decharge sauvage Ain Sebaa", "Dechets menagers sur un terrain vague.", 33.6200, -7.5300, "WASTE", "DIRTY", 60, 110, 5},
                {"Terrain propre a Sidi Moumen", "Terrain nettoye avec une association locale.", 33.6000, -7.5000, "WASTE", "CLEAN", 70, 120, 7},
                {"Ordures a Hay Hassani", "Poubelles renversees devant l'ecole.", 33.5650, -7.6600, "WASTE", "DIRTY", 20, 35, 2},
                {"Cour d'ecole a nettoyer", "Feuilles et dechets dans la cour.", 33.5550, -7.6400, "SCHOOL", "DIRTY", 5, 15, 2},
                {"Ecole propre au CIL", "Cour nettoyee par les eleves.", 33.5650, -7.6600, "SCHOOL", "CLEAN", 10, 20, 5},
                {"Acces handicape obstru", "Encombrants bloquant la rampe.", 33.5900, -7.6250, "ACCESSIBILITY", "CLEANING", 8, 18, 3},
                {"Trottoir propre a Mers Sultan", "Nettoyage termine par les riverains.", 33.5750, -7.6150, "WASTE", "CLEAN", 12, 24, 4},
                {"Jardin du Belvedere propre", "Dechets verts ramasses.", 33.5850, -7.5900, "OTHER", "CLEAN", 5, 12, 3},
                {"Sacs a Derb Sultan", "Sacs poubelle eclates sur la chaussee.", 33.5700, -7.6000, "WASTE", "DIRTY", 30, 60, 3},
                {"Nettoyage a Sidi Maarouf", "Zone industrielle nettoyee.", 33.5200, -7.6400, "WASTE", "CLEAN", 45, 80, 6},
                {"Californie en cours", "Equipe sur place, collecte en cours.", 33.5350, -7.6200, "WASTE", "CLEANING", 35, 65, 4},
                {"Ain Chock propre", "Nettoyage de printemps termine.", 33.5450, -7.5800, "WASTE", "CLEAN", 25, 50, 5},
                {"Depot a Ben M'Sik", "Dechets verts et plastique melanges.", 33.5600, -7.5500, "WASTE", "DIRTY", 40, 75, 3},
        };

        Instant now = Instant.now();
        int index = 0;
        for (Object[] d : definitions) {
            index++;
            String title = (String) d[0];
            String description = (String) d[1];
            double lat = (double) d[2];
            double lng = (double) d[3];
            String category = (String) d[4];
            String state = (String) d[5];
            int kgLow = (int) d[6];
            int kgHigh = (int) d[7];
            int helpers = Math.min((int) d[8], 4);

            long organizer = organizers[index % organizers.length];
            GeoIndex.Location location = geo.resolve(lat, lng);
            UUID beforePhoto = photo(organizer, "BEFORE", index, kgLow, kgHigh);
            UUID afterPhoto = "CLEAN".equals(state) ? photo(organizer, "AFTER", index + 100, kgLow, kgHigh) : null;

            Instant createdAt = "CLEAN".equals(state)
                    ? now.minus(index * 9L, ChronoUnit.DAYS).minus(2, ChronoUnit.DAYS)
                    : now.minus(index * 7L, ChronoUnit.HOURS);
            Instant startedAt = "DIRTY".equals(state) ? null : now.minus(index * 9L, ChronoUnit.DAYS).minus(2, ChronoUnit.HOURS);
            Instant cleanedAt = "CLEAN".equals(state) ? now.minus(index * 9L, ChronoUnit.DAYS) : null;

            Long spotId = jdbc.queryForObject("""
                    insert into spot (title, description, latitude, longitude, status, visibility, anonymous, closed,
                        meeting_at, organizer_id, before_photo_id, after_photo_id, dirt_level, waste_type,
                        participant_count, created_at, started_at, cleaned_at, category, is_demo, city, neighborhood,
                        confirmations, last_confirmed_at, kg_estimate_low, kg_estimate_high)
                    values (?, ?, ?, ?, ?, 'PUBLIC', false, false, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, true, ?, ?, ?, ?, ?, ?)
                    returning id
                    """, Long.class, title, description, lat, lng, state,
                    "CLEAN".equals(state) ? null : Timestamp.from(now.plus(2, ChronoUnit.DAYS)),
                    organizer, beforePhoto, afterPhoto, kgHigh > 60 ? "HIGH" : "MEDIUM", "Mixed",
                    1 + helpers, Timestamp.from(createdAt), startedAt == null ? null : Timestamp.from(startedAt),
                    cleanedAt == null ? null : Timestamp.from(cleanedAt), category, location.citySlug(),
                    location.neighborhood(), "CLEAN".equals(state) ? 0 : index % 6, Timestamp.from(createdAt),
                    kgLow, kgHigh);

            event(spotId, "CREATED", organizer, "Salma", createdAt);
            if (startedAt != null) {
                event(spotId, "CLEANING_STARTED", organizer, "Salma", startedAt);
            }
            if (cleanedAt != null) {
                event(spotId, "CLEANED", organizer, "Salma", cleanedAt);
            }

            participation(spotId, organizer, createdAt, startedAt);
            for (int h = 0; h < helpers; h++) {
                long volunteer = volunteers[(index + h) % volunteers.length];
                participation(spotId, volunteer, createdAt.plus(h, ChronoUnit.MINUTES), startedAt);
            }
            if ("CLEAN".equals(state) && sponsoredSpotId == null && index == 5) {
                sponsoredSpotId = spotId;
            }
        }

        sponsoredMission(orgId, sponsoredSpotId);
        badges(jury, "FIRST_CLEANUP");
        badges(salma, "FIRST_CLEANUP", "TEN_CLEANUPS", "ORGANIZER_5");
        badges(youssef, "FIRST_CLEANUP", "TEN_CLEANUPS", "FIFTY_CLEANUPS", "ORGANIZER_5", "COMMUNITY_VOICE");
        badges(amine, "FIRST_CLEANUP");
        badges(khadija, "FIRST_CLEANUP", "COMMUNITY_VOICE");

        // One rejected upload already asking for a human look, so the admin review queue is not empty.
        pendingReviewPhoto(amine, "C'etait bien un tas de dechets au coin de la rue.",
                "Photo floue et cadrage trop large", 0.72);
    }

    private long user(String email, String name, String role, int xp, int coins, String ticket) {
        List<Long> ids = jdbc.queryForList("select id from app_user where email = ?", Long.class, email);
        if (!ids.isEmpty()) {
            return ids.getFirst();
        }
        return jdbc.queryForObject("""
                insert into app_user (email, display_name, role, xp, coins, ticket_code, created_at)
                values (?, ?, ?, ?, ?, ?, now()) returning id
                """, Long.class, email, name, role, xp, coins, ticket);
    }

    private long organization(long ownerId) {
        List<Long> existing = jdbc.queryForList("select id from organization where slug = 'atlas-cleanup-club'",
                Long.class);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        long orgId = jdbc.queryForObject("""
                insert into organization (name, slug, kind, city, description, contact_email, is_demo, created_by, created_at)
                values ('Atlas Cleanup Club', 'atlas-cleanup-club', 'CLUB', 'casablanca',
                        'Club de benevoles casablancais qui nettoie les quartiers le samedi matin.',
                        'contact@atlas-demo.ma', true, ?, now())
                returning id
                """, Long.class, ownerId);
        jdbc.update("insert into organization_member (organization_id, user_id, role, joined_at) values (?, ?, 'OWNER', now())",
                orgId, ownerId);
        jdbc.update("""
                insert into organization_member (organization_id, user_id, role, joined_at)
                select ?, id, 'MEMBER', now() from app_user
                where email in ('amine@demo.nqiya.ma', 'khadija@demo.nqiya.ma', 'mehdi@demo.nqiya.ma')
                on conflict do nothing
                """, orgId);
        return orgId;
    }

    private void sponsoredMission(long orgId, Long spotId) {
        List<Long> existing = jdbc.queryForList(
                "select id from sponsored_mission where organization_id = ?", Long.class, orgId);
        if (!existing.isEmpty()) {
            return;
        }
        jdbc.update("""
                insert into sponsored_mission (organization_id, spot_id, zone, title, description, reward_description,
                    budget_mad, equipment_provided, starts_at, ends_at, created_at)
                values (?, ?, 'Corniche', 'Nettoyage de la Corniche', 'Missions sponsorisees par le club.',
                        'Gourde reusable offerte', 2500.00, 'Gants, sacs, pinces', ?, ?, now())
                """, orgId, spotId, Timestamp.from(Instant.now().minus(20, ChronoUnit.DAYS)),
                Timestamp.from(Instant.now().minus(10, ChronoUnit.DAYS)));
    }

    private void participation(long spotId, long userId, Instant joinedAt, Instant checkedInAt) {
        jdbc.update("""
                insert into participation (spot_id, user_id, joined_at, checked_in_at)
                values (?, ?, ?, ?) on conflict do nothing
                """, spotId, userId, Timestamp.from(joinedAt),
                checkedInAt == null ? null : Timestamp.from(checkedInAt));
    }

    private void event(long spotId, String type, long actorId, String actorLabel, Instant at) {
        jdbc.update("""
                insert into spot_event (spot_id, type, actor_id, actor_label, payload, created_at)
                values (?, ?, ?, ?, null, ?)
                """, spotId, type, actorId, actorLabel, Timestamp.from(at));
    }

    private void badges(long userId, String... codes) {
        for (String code : codes) {
            jdbc.update("""
                    insert into user_badge (user_id, badge_code, awarded_at)
                    values (?, ?, now()) on conflict do nothing
                    """, userId, code);
        }
    }

    /** A photo the AI refused whose owner asked for a human decision. */
    private void pendingReviewPhoto(long ownerId, String ownerNote, String anomalyReason, double confidence) {
        ImageSanitizer.CleanImage image = ImageSanitizer.sanitize(jpeg(77));
        jdbc.update("""
                insert into photo (id, owner_id, kind, content_type, data, ai_accepted, ai_title, ai_description,
                    dirt_level, waste_type, used, dhash, created_at, kg_estimate_low, kg_estimate_high,
                    anomaly_suspected, anomaly_reason, anomaly_confidence, review_status, review_note,
                    review_requested_at)
                values (?, ?, 'BEFORE', 'image/jpeg', ?, false, ?, ?, 'MEDIUM', 'Mixed', false, ?, now(), 10, 20,
                    true, ?, ?, 'PENDING', ?, now())
                """, UUID.randomUUID(), ownerId, image.jpeg(), "Photo de demonstration refusee",
                "Image generee pour la file de verification humaine.", image.dhash(), anomalyReason, confidence,
                ownerNote);
    }

    private UUID photo(long ownerId, String kind, int seed, int kgLow, int kgHigh) {        ImageSanitizer.CleanImage image = ImageSanitizer.sanitize(jpeg(seed));
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into photo (id, owner_id, kind, content_type, data, ai_accepted, ai_title, ai_description,
                    dirt_level, waste_type, used, dhash, created_at, kg_estimate_low, kg_estimate_high, review_status)
                values (?, ?, ?, 'image/jpeg', ?, true, ?, ?, 'MEDIUM', 'Mixed', true, ?, now(), ?, ?, 'NONE')
                """, id, ownerId, kind, image.jpeg(), "Photo de demonstration", "Image generee pour la demo du jury.",
                image.dhash(), kgLow, kgHigh);
        return id;
    }

    /** Deterministic mosaics: each seed gives a distinct perceptual hash. */
    static byte[] jpeg(int seed) {
        Random random = new Random(seed * 31L);
        BufferedImage image = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(230, 240, 232));
            g.fillRect(0, 0, 160, 120);
            for (int i = 0; i < 24; i++) {
                g.setColor(new Color(random.nextInt(0xFFFFFF)));
                int x = random.nextInt(140);
                int y = random.nextInt(100);
                g.fillRect(x, y, 6 + random.nextInt(24), 6 + random.nextInt(24));
            }
        } finally {
            g.dispose();
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpeg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
