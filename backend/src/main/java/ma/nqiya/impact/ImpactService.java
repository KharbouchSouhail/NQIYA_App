package ma.nqiya.impact;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ma.nqiya.geo.City;
import ma.nqiya.geo.GeoIndex;
import ma.nqiya.spot.Participation;
import ma.nqiya.spot.ParticipationRepository;
import ma.nqiya.spot.Spot;
import ma.nqiya.spot.SpotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public impact numbers. Everything is computed from the database; demo rows are excluded by the queries.
 * Volunteers' time is capped per mission so an abandoned check-in can't inflate the total, and weights are
 * the AI range stored on the BEFORE photo (an estimate, never a measurement).
 */
@Service
public class ImpactService {

    /** A single cleanup never credits more than this many hours per volunteer. */
    private static final Duration MAX_HOURS_PER_MISSION = Duration.ofHours(8);

    private final SpotRepository spots;
    private final ParticipationRepository participations;
    private final GeoIndex geo;

    public ImpactService(SpotRepository spots, ParticipationRepository participations, GeoIndex geo) {
        this.spots = spots;
        this.participations = participations;
        this.geo = geo;
    }

    public record Impact(String city, long missions, double volunteerHours, long volunteers, double kgLow,
                         double kgHigh, long neighborhoods, boolean estimates) {
    }

    @Transactional(readOnly = true)
    public Impact overall(String citySlug) {
        return compute(citySlug == null || citySlug.isBlank() ? null : GeoIndex.normalizeSlug(citySlug));
    }

    @Transactional(readOnly = true)
    public List<Impact> byCity() {
        return geo.activeCities().stream().map(c -> compute(c.getSlug())).toList();
    }

    private Impact compute(String city) {
        List<Spot> cleaned = city == null ? spots.findCleanedAll() : spots.findCleanedByCity(city);
        long missions = cleaned.size();
        double hours = 0;
        double kgLow = 0;
        double kgHigh = 0;
        Set<Long> volunteers = new HashSet<>();
        Set<String> neighborhoods = new HashSet<>();

        for (Spot spot : cleaned) {
            Invitation invitation = statsOf(spot);
            hours += invitation.hours();
            volunteers.addAll(invitation.userIds());
            if (spot.getNeighborhood() != null && !spot.getNeighborhood().isBlank()) {
                neighborhoods.add(spot.getNeighborhood());
            }
            kgLow += spot.getKgEstimateLow() == null ? 0 : spot.getKgEstimateLow();
            kgHigh += spot.getKgEstimateHigh() == null ? 0 : spot.getKgEstimateHigh();
        }
        return new Impact(city, missions, round1(hours), volunteers.size(), round1(kgLow), round1(kgHigh),
                neighborhoods.size(), true);
    }

    private record Invitation(double hours, Set<Long> userIds) {
    }

    private Invitation statsOf(Spot spot) {
        Instant first = participations.firstCheckIn(spot.getId());
        if (first == null || spot.getCleanedAt() == null) {
            return new Invitation(0, Set.of());
        }
        List<Participation> checkedIn = participations.findCheckedIn(spot.getId());
        Duration duration = Duration.between(first, spot.getCleanedAt());
        if (duration.isNegative()) {
            duration = Duration.ZERO;
        }
        if (duration.compareTo(MAX_HOURS_PER_MISSION) > 0) {
            duration = MAX_HOURS_PER_MISSION;
        }
        double hours = duration.toMinutes() / 60.0 * checkedIn.size();
        Set<Long> ids = new HashSet<>();
        checkedIn.forEach(p -> ids.add(p.getUser().getId()));
        return new Invitation(hours, ids);
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    /** Cities configured for the app, so the client never hard-codes them. */
    @Transactional(readOnly = true)
    public List<City> cities() {
        return geo.activeCities();
    }
}
