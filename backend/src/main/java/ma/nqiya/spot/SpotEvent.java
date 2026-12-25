package ma.nqiya.spot;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One entry in a spot's timeline. Append-only: transitions are never rewritten. */
@Entity
@Table(name = "spot_event")
public class SpotEvent {

    public enum Type {
        CREATED, JOINED, LEFT, CHECKED_IN, CLEANING_STARTED, CLEANED, FINISH_REJECTED,
        CLOSED, REOPENED, CONFIRMED, EXPIRED, REVIEW_REQUESTED, REVIEW_APPROVED, REVIEW_REJECTED,
        ANOMALY_FLAGGED, SPONSORED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "spot_id", nullable = false)
    private Long spotId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_label")
    private String actorLabel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload")
    private Map<String, Object> payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SpotEvent() {
    }

    public SpotEvent(Long spotId, Type type, Long actorId, String actorLabel, Map<String, Object> payload) {
        this.spotId = spotId;
        this.type = type;
        this.actorId = actorId;
        this.actorLabel = actorLabel;
        this.payload = payload == null ? null : new LinkedHashMap<>(payload);
    }

    public Long getId() {
        return id;
    }

    public Long getSpotId() {
        return spotId;
    }

    public Type getType() {
        return type;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorLabel() {
        return actorLabel;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
