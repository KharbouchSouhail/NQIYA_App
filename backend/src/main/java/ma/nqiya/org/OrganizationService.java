package ma.nqiya.org;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ma.nqiya.common.exception.ApiException;
import ma.nqiya.spot.Participation;
import ma.nqiya.spot.ParticipationRepository;
import ma.nqiya.spot.Spot;
import ma.nqiya.spot.SpotRepository;
import ma.nqiya.spot.SpotStatus;
import ma.nqiya.user.User;
import ma.nqiya.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Organisations that bring cohorts of volunteers (NGOs, school clubs, companies). Membership is explicit and
 * role-based; sponsored missions carry a budget and equipment. No payment ever happens in the app.
 */
@Service
public class OrganizationService {

    private static final Duration MAX_HOURS_PER_MISSION = Duration.ofHours(8);

    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final SponsoredMissionRepository missions;
    private final UserRepository users;
    private final SpotRepository spots;
    private final ParticipationRepository participations;

    public OrganizationService(OrganizationRepository organizations, OrganizationMemberRepository members,
                               SponsoredMissionRepository missions, UserRepository users, SpotRepository spots,
                               ParticipationRepository participations) {
        this.organizations = organizations;
        this.members = members;
        this.missions = missions;
        this.users = users;
        this.spots = spots;
        this.participations = participations;
    }

    // ---------------------------------------------------------------- DTOs

    public record OrgSummary(Long id, String name, String slug, String kind, String city, String description,
                             long memberCount, boolean demo) {
    }

    public record MemberDto(Long userId, String displayName, String email, String role, int xp, long missions,
                            Instant joinedAt) {
    }

    public record OrgDetail(OrgSummary organization, String myRole, List<MemberDto> members,
                            List<MissionDto> missions) {
    }

    public record MissionDto(Long id, Long spotId, String zone, String title, String description,
                             String rewardDescription, BigDecimal budgetMad, String equipment, Instant startsAt,
                             Instant endsAt, Instant createdAt) {

        static MissionDto of(SponsoredMission m) {
            return new MissionDto(m.getId(), m.getSpotId(), m.getZone(), m.getTitle(), m.getDescription(),
                    m.getRewardDescription(), m.getBudgetMad(), m.getEquipmentProvided(), m.getStartsAt(),
                    m.getEndsAt(), m.getCreatedAt());
        }
    }

    public record CreateOrgRequest(String name, String kind, String city, String description, String contactEmail) {
    }

    public record InviteRequest(String email, String role) {
    }

    public record RoleChangeRequest(String role) {
    }

    public record MissionRequest(Long spotId, String zone, String title, String description, String rewardDescription,
                                 BigDecimal budgetMad, String equipment, Instant startsAt, Instant endsAt) {
    }

    public record RseReport(Long organizationId, String organizationName, String organizationCity, Instant from,
                            Instant to, long memberCount, long missions, long cleanups, long volunteers,
                            double volunteerHours, double kgLow, double kgHigh, long neighborhoods, Instant generatedAt) {
    }

    // ---------------------------------------------------------------- organisations

    @Transactional
    public OrgDetail create(Long userId, CreateOrgRequest request) {
        User founder = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (request.name() == null || request.name().isBlank()) {
            throw ApiException.badRequest("ORG_NAME", "Give the organisation a name");
        }
        Organization.Kind kind;
        try {
            kind = Organization.Kind.valueOf(request.kind() == null ? "NGO" : request.kind().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("ORG_KIND", "kind must be NGO, CLUB or COMPANY");
        }
        Organization org = organizations.save(new Organization(request.name().trim(), uniqueSlug(request.name()), kind,
                request.city() == null || request.city().isBlank() ? "casablanca" : request.city().trim().toLowerCase(Locale.ROOT),
                trimToNull(request.description()), trimToNull(request.contactEmail()), userId, false));
        members.save(new OrganizationMember(org, founder, OrganizationMember.Role.OWNER));
        return detail(org.getId(), userId);
    }

    @Transactional(readOnly = true)
    public List<OrgSummary> list() {
        return organizations.findAllByOrderByNameAsc().stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<OrgSummary> mine(Long userId) {
        return members.findByUserIdOrderByJoinedAtAsc(userId).stream()
                .map(m -> toSummary(m.getOrganization())).toList();
    }

    @Transactional(readOnly = true)
    public OrgDetail detail(Long orgId, Long viewerId) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        boolean member = viewerId != null && members.existsByOrganizationIdAndUserId(orgId, viewerId);
        String myRole = viewerId == null ? null
                : members.findByOrganizationIdAndUserId(orgId, viewerId).map(m -> m.getRole().name()).orElse(null);
        List<MemberDto> roster = members.findByOrganizationIdOrderByJoinedAtAsc(orgId).stream()
                .map(m -> {
                    User u = m.getUser();
                    return new MemberDto(u.getId(), u.getDisplayName(), member ? u.getEmail() : null,
                            m.getRole().name(), u.getXp(), participations.countCompletedCleanups(u.getId()),
                            m.getJoinedAt());
                })
                .sorted(Comparator.comparingInt(MemberDto::xp).reversed())
                .toList();
        List<MissionDto> sponsored = missions.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(MissionDto::of).toList();
        return new OrgDetail(toSummary(org), myRole, roster, sponsored);
    }

    private OrgSummary toSummary(Organization org) {
        return new OrgSummary(org.getId(), org.getName(), org.getSlug(), org.getKind().name(), org.getCity(),
                org.getDescription(), members.countByOrganizationId(org.getId()), org.isDemo());
    }

    // ---------------------------------------------------------------- members

    @Transactional
    public OrgDetail invite(Long orgId, Long actorId, InviteRequest request) {
        requireManager(orgId, actorId);
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest("NO_ACCOUNT", "This person needs an NQIYA account first"));
        if (members.existsByOrganizationIdAndUserId(orgId, user.getId())) {
            throw ApiException.conflict("ALREADY_MEMBER", "This person already belongs to the organisation");
        }
        members.save(new OrganizationMember(org, user, parseRole(request.role(), OrganizationMember.Role.MEMBER)));
        return detail(orgId, actorId);
    }

    @Transactional
    public OrgDetail changeRole(Long orgId, Long actorId, Long userId, String role) {
        requireManager(orgId, actorId);
        OrganizationMember target = members.findByOrganizationIdAndUserId(orgId, userId)
                .orElseThrow(() -> ApiException.notFound("Member"));
        if (target.getRole() == OrganizationMember.Role.OWNER) {
            throw ApiException.conflict("OWNER_ROLE", "The owner's role can't be changed");
        }
        target.setRole(parseRole(role, OrganizationMember.Role.MEMBER));
        return detail(orgId, actorId);
    }

    @Transactional
    public void removeMember(Long orgId, Long actorId, Long userId) {
        requireManager(orgId, actorId);
        OrganizationMember target = members.findByOrganizationIdAndUserId(orgId, userId)
                .orElseThrow(() -> ApiException.notFound("Member"));
        if (target.getRole() == OrganizationMember.Role.OWNER) {
            throw ApiException.conflict("OWNER_ROLE", "The owner can't be removed");
        }
        members.delete(target);
    }

    // ---------------------------------------------------------------- sponsored missions

    @Transactional
    public OrgDetail addMission(Long orgId, Long actorId, MissionRequest request) {
        requireManager(orgId, actorId);
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        if (request.title() == null || request.title().isBlank()) {
            throw ApiException.badRequest("MISSION_TITLE", "Give the mission a title");
        }
        missions.save(new SponsoredMission(org, request.spotId(), trimToNull(request.zone()), request.title().trim(),
                trimToNull(request.description()), trimToNull(request.rewardDescription()), request.budgetMad(),
                trimToNull(request.equipment()), request.startsAt(), request.endsAt()));
        return detail(orgId, actorId);
    }

    @Transactional(readOnly = true)
    public List<MissionDto> missions(Long orgId) {
        return missions.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream().map(MissionDto::of).toList();
    }

    // ---------------------------------------------------------------- RSE report

    @Transactional(readOnly = true)
    public RseReport report(Long orgId, Long viewerId, Instant from, Instant to) {
        requireMember(orgId, viewerId);
        Organization org = organizations.findById(orgId).orElseThrow(() -> ApiException.notFound("Organization"));
        Instant start = from == null ? Instant.EPOCH : from;
        Instant end = to == null ? Instant.now() : to;
        if (end.isBefore(start)) {
            throw ApiException.badRequest("BAD_PERIOD", "The end of the period is before its start");
        }

        List<SponsoredMission> orgMissions = missions.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .filter(m -> within(m.getStartsAt() == null ? m.getCreatedAt() : m.getStartsAt(), start, end)
                        || within(m.getCreatedAt(), start, end))
                .toList();
        Set<Long> missionSpotIds = new HashSet<>();
        orgMissions.stream().map(SponsoredMission::getSpotId).filter(id -> id != null).forEach(missionSpotIds::add);

        List<OrganizationMember> roster = members.findByOrganizationIdOrderByJoinedAtAsc(orgId);
        Set<Long> memberIds = new HashSet<>();
        roster.forEach(m -> memberIds.add(m.getUser().getId()));

        long cleanups = 0;
        long volunteersCount = 0;
        double hours = 0;
        double kgLow = 0;
        double kgHigh = 0;
        Set<Long> volunteerIds = new HashSet<>();
        Set<String> neighborhoods = new HashSet<>();
        for (Spot spot : spots.findCleanedBetween(start, end)) {
            boolean sponsoredSpot = missionSpotIds.contains(spot.getId());
            List<Participation> checkedIn = participations.findCheckedIn(spot.getId());
            List<Participation> orgCheckedIn = checkedIn.stream()
                    .filter(p -> memberIds.contains(p.getUser().getId())).toList();
            if (!sponsoredSpot && orgCheckedIn.isEmpty()) {
                continue;
            }
            cleanups++;
            volunteersCount += orgCheckedIn.size();
            orgCheckedIn.forEach(p -> volunteerIds.add(p.getUser().getId()));
            Instant first = participations.firstCheckIn(spot.getId());
            if (first != null && spot.getCleanedAt() != null && !orgCheckedIn.isEmpty()) {
                Duration duration = Duration.between(first, spot.getCleanedAt());
                if (duration.isNegative()) {
                    duration = Duration.ZERO;
                }
                if (duration.compareTo(MAX_HOURS_PER_MISSION) > 0) {
                    duration = MAX_HOURS_PER_MISSION;
                }
                hours += duration.toMinutes() / 60.0 * orgCheckedIn.size();
            }
            kgLow += spot.getKgEstimateLow() == null ? 0 : spot.getKgEstimateLow();
            kgHigh += spot.getKgEstimateHigh() == null ? 0 : spot.getKgEstimateHigh();
            if (spot.getNeighborhood() != null) {
                neighborhoods.add(spot.getNeighborhood());
            }
        }
        return new RseReport(org.getId(), org.getName(), org.getCity(), start, end, roster.size(),
                orgMissions.size(), cleanups, volunteersCount, round1(hours), round1(kgLow), round1(kgHigh),
                neighborhoods.size(), Instant.now());
    }

    // ---------------------------------------------------------------- helpers

    private void requireMember(Long orgId, Long userId) {
        if (userId == null || !members.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw ApiException.forbidden("Only members of this organisation can do this");
        }
    }

    private void requireManager(Long orgId, Long userId) {
        OrganizationMember member = userId == null ? null
                : members.findByOrganizationIdAndUserId(orgId, userId).orElse(null);
        if (member == null || member.getRole() == OrganizationMember.Role.MEMBER) {
            throw ApiException.forbidden("Only an owner or manager can do this");
        }
    }

    private static OrganizationMember.Role parseRole(String role, OrganizationMember.Role fallback) {
        if (role == null || role.isBlank()) {
            return fallback;
        }
        try {
            return OrganizationMember.Role.valueOf(role.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("BAD_ROLE", "role must be OWNER, MANAGER or MEMBER");
        }
    }

    private String uniqueSlug(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isBlank()) {
            base = "org";
        }
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        String slug = base;
        int suffix = 1;
        while (organizations.existsBySlug(slug)) {
            slug = base + "-" + (++suffix);
        }
        return slug;
    }

    private static boolean within(Instant moment, Instant from, Instant to) {
        return !moment.isBefore(from) && !moment.isAfter(to);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
