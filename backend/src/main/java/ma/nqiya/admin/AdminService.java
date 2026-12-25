package ma.nqiya.admin;

import java.time.Instant;
import java.util.UUID;

import ma.nqiya.auth.RefreshTokenService;
import ma.nqiya.common.exception.ApiException;
import ma.nqiya.common.web.PageResponse;
import ma.nqiya.photo.Photo;
import ma.nqiya.photo.PhotoRepository;
import ma.nqiya.spot.Spot;
import ma.nqiya.spot.SpotRepository;
import ma.nqiya.spot.SpotStatus;
import ma.nqiya.spot.Visibility;
import ma.nqiya.user.Rank;
import ma.nqiya.user.Role;
import ma.nqiya.user.User;
import ma.nqiya.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Moderation: close / reopen / delete spots, manage admins. Every action is written to the audit log. */
@Service
public class AdminService {

    private static final int PAGE_SIZE = 30;

    private final SpotRepository spots;
    private final UserRepository users;
    private final AdminActionRepository actions;
    private final RefreshTokenService refreshTokens;
    private final PhotoRepository photos;

    public AdminService(SpotRepository spots, UserRepository users, AdminActionRepository actions,
                        RefreshTokenService refreshTokens, PhotoRepository photos) {
        this.refreshTokens = refreshTokens;
        this.spots = spots;
        this.users = users;
        this.actions = actions;
        this.photos = photos;
    }

    public record AdminSpot(Long id, String title, SpotStatus status, Visibility visibility, boolean closed,
                            String organizerEmail, int participantCount, Instant createdAt) {
    }

    public record AdminUser(Long id, String email, String displayName, Role role, Rank rank, int xp, int coins,
                            Instant createdAt) {
    }

    public record ActionLog(Long id, String adminEmail, String action, String targetType, Long targetId,
                            String details, Instant createdAt) {
    }

    public record Stats(long users, long dirty, long cleaning, long clean) {
    }

    /** A rejected photo waiting for a human decision. */
    public record ReviewItem(UUID photoId, Long ownerId, String ownerEmail, String ownerName, Instant requestedAt,
                             String anomalyReason, Double anomalyConfidence, String photoUrl, String note) {
    }

    @Transactional(readOnly = true)
    public Stats stats() {
        return new Stats(users.count(), spots.countByStatus(SpotStatus.DIRTY),
                spots.countByStatus(SpotStatus.CLEANING), spots.countByStatus(SpotStatus.CLEAN));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminSpot> spots(int page) {
        return PageResponse.of(spots.findAllByOrderByCreatedAtDesc(PageRequest.of(page, PAGE_SIZE)),
                s -> new AdminSpot(s.getId(), s.getTitle(), s.getStatus(), s.getVisibility(), s.isClosed(),
                        s.getOrganizer().getEmail(), s.getParticipantCount(), s.getCreatedAt()));
    }

    @Transactional
    public void setSpotClosed(Long adminId, Long spotId, boolean closed, String reason) {
        Spot spot = spots.findById(spotId).orElseThrow(() -> ApiException.notFound("Spot"));
        spot.setClosed(closed);
        log(adminId, closed ? "CLOSE_SPOT" : "REOPEN_SPOT", "SPOT", spotId, reasonOr(reason, spot.getTitle()));
    }

    @Transactional
    public void deleteSpot(Long adminId, Long spotId, String reason) {
        Spot spot = spots.findById(spotId).orElseThrow(() -> ApiException.notFound("Spot"));
        log(adminId, "DELETE_SPOT", "SPOT", spotId, reasonOr(reason, spot.getTitle()));
        spots.delete(spot);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUser> users(String query, int page) {
        PageRequest pageable = PageRequest.of(page, PAGE_SIZE);
        var result = query == null || query.isBlank()
                ? users.findAll(pageable)
                : users.findByEmailContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(query, query, pageable);
        return PageResponse.of(result, u -> new AdminUser(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole(),
                u.rank(), u.getXp(), u.getCoins(), u.getCreatedAt()));
    }

    @Transactional
    public void setRole(Long adminId, Long userId, Role role) {
        if (adminId.equals(userId) && role != Role.ADMIN) {
            throw ApiException.conflict("SELF_DEMOTION", "You can't remove your own admin rights");
        }
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        user.setRole(role);
        // tokens carry the role: force a fresh login so the change applies everywhere at once
        refreshTokens.revokeAll(userId);
        log(adminId, role == Role.ADMIN ? "GRANT_ADMIN" : "REVOKE_ADMIN", "USER", userId, user.getEmail());
    }

    @Transactional(readOnly = true)
    public PageResponse<ActionLog> log(int page) {
        return PageResponse.of(actions.findAllByOrderByCreatedAtDesc(PageRequest.of(page, PAGE_SIZE)),
                a -> new ActionLog(a.getId(), a.getAdminEmail(), a.getAction(), a.getTargetType(), a.getTargetId(),
                        a.getDetails(), a.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewItem> reviews(int page) {
        var pending = photos.findByReviewStatusOrderByReviewRequestedAtAsc(Photo.ReviewStatus.PENDING,
                PageRequest.of(page, PAGE_SIZE));
        return PageResponse.of(pending, p -> {
            User owner = users.findById(p.getOwnerId()).orElse(null);
            return new ReviewItem(p.getId(), p.getOwnerId(), owner == null ? "?" : owner.getEmail(),
                    owner == null ? "?" : owner.getDisplayName(), p.getReviewRequestedAt(), p.getAnomalyReason(),
                    p.getAnomalyConfidence(), "/api/photos/" + p.getId(), p.getReviewNote());
        });
    }

    @Transactional
    public void decideReview(Long adminId, UUID photoId, boolean approved, String note) {
        Photo photo = photos.findById(photoId).orElseThrow(() -> ApiException.notFound("Photo"));
        if (photo.getReviewStatus() != Photo.ReviewStatus.PENDING) {
            throw ApiException.conflict("NOT_PENDING", "This photo is not waiting for a review");
        }
        photo.decideReview(approved, adminId, note);
        log(adminId, approved ? "REVIEW_APPROVED" : "REVIEW_REJECTED", "PHOTO", 0L,
                "photo=" + photoId + (note == null || note.isBlank() ? "" : " | " + note));
    }

    @Transactional(readOnly = true)
    public long pendingReviews() {
        return photos.countByReviewStatus(Photo.ReviewStatus.PENDING);
    }

    private void log(Long adminId, String action, String targetType, Long targetId, String details) {
        User admin = users.findById(adminId).orElseThrow(() -> ApiException.notFound("User"));
        actions.save(new AdminAction(adminId, admin.getEmail(), action, targetType, targetId,
                details.length() > 300 ? details.substring(0, 300) : details));
    }

    private static String reasonOr(String reason, String fallback) {
        return reason == null || reason.isBlank() ? fallback : reason.trim();
    }
}
