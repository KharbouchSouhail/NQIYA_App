package ma.nqiya.badge;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_badge")
public class UserBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "badge_code", nullable = false)
    private String badgeCode;

    @Column(name = "awarded_at", nullable = false)
    private Instant awardedAt = Instant.now();

    protected UserBadge() {
    }

    public UserBadge(Long userId, String badgeCode) {
        this.userId = userId;
        this.badgeCode = badgeCode;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getBadgeCode() {
        return badgeCode;
    }

    public Instant getAwardedAt() {
        return awardedAt;
    }
}
