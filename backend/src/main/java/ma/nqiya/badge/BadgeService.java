package ma.nqiya.badge;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import ma.nqiya.spot.ParticipationRepository;
import ma.nqiya.spot.SpotEvent;
import ma.nqiya.spot.SpotEventRepository;
import ma.nqiya.spot.SpotRepository;
import ma.nqiya.spot.SpotStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Awards badges from facts already stored (missions, organising, community confirmations). */
@Service
public class BadgeService {

    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;
    private final ParticipationRepository participations;
    private final SpotRepository spots;
    private final SpotEventRepository events;

    public BadgeService(BadgeRepository badges, UserBadgeRepository userBadges,
                        ParticipationRepository participations, SpotRepository spots, SpotEventRepository events) {
        this.badges = badges;
        this.userBadges = userBadges;
        this.participations = participations;
        this.spots = spots;
        this.events = events;
    }

    public record BadgeDto(String code, String name, String description, String icon, Instant awardedAt) {
    }

    /** Awards every badge the user has earned but does not own yet. Returns the new codes. */
    @Transactional
    public List<String> awardFor(Long userId, boolean sponsoredMission) {
        long completed = participations.countCompletedCleanups(userId);
        long organized = spots.countByOrganizerIdAndStatus(userId, SpotStatus.CLEAN);
        long confirmations = events.countByActorIdAndType(userId, SpotEvent.Type.CONFIRMED);

        Set<String> earned = new LinkedHashSet<>();
        if (completed >= 1) {
            earned.add("FIRST_CLEANUP");
        }
        if (completed >= 10) {
            earned.add("TEN_CLEANUPS");
        }
        if (completed >= 50) {
            earned.add("FIFTY_CLEANUPS");
        }
        if (organized >= 5) {
            earned.add("ORGANIZER_5");
        }
        if (confirmations >= 10) {
            earned.add("COMMUNITY_VOICE");
        }
        if (sponsoredMission) {
            earned.add("SPONSORED_HERO");
        }

        List<String> added = new ArrayList<>();
        for (String code : earned) {
            if (badges.existsById(code) && !userBadges.existsByUserIdAndBadgeCode(userId, code)) {
                userBadges.save(new UserBadge(userId, code));
                added.add(code);
            }
        }
        return added;
    }

    @Transactional(readOnly = true)
    public List<BadgeDto> earned(Long userId) {
        Map<String, Badge> catalogue = badges.findAll().stream()
                .collect(Collectors.toMap(Badge::getCode, Function.identity()));
        return userBadges.findByUserIdOrderByAwardedAtAsc(userId).stream()
                .map(ub -> {
                    Badge b = catalogue.get(ub.getBadgeCode());
                    return b == null ? null : new BadgeDto(b.getCode(), b.getName(), b.getDescription(), b.getIcon(),
                            ub.getAwardedAt());
                })
                .filter(dto -> dto != null)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BadgeDto> catalogue(Long userId) {
        Map<String, Instant> owned = userBadges.findByUserIdOrderByAwardedAtAsc(userId).stream()
                .collect(Collectors.toMap(UserBadge::getBadgeCode, UserBadge::getAwardedAt));
        return badges.findAllByOrderByCodeAsc().stream()
                .map(b -> new BadgeDto(b.getCode(), b.getName(), b.getDescription(), b.getIcon(), owned.get(b.getCode())))
                .toList();
    }
}
