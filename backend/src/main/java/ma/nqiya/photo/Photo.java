package ma.nqiya.photo;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A sanitized JPEG stored in Postgres, with the AI verdict computed server-side when it was uploaded.
 */
@Entity
@Table(name = "photo")
public class Photo {

    public enum Kind { BEFORE, AFTER }

    public enum ReviewStatus { NONE, PENDING, APPROVED, REJECTED }

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false)
    private byte[] data;

    @Column(name = "ai_accepted", nullable = false)
    private boolean aiAccepted;

    @Column(name = "ai_title")
    private String aiTitle;

    @Column(name = "ai_description")
    private String aiDescription;

    @Column(name = "dirt_level")
    private String dirtLevel;

    @Column(name = "waste_type")
    private String wasteType;

    private boolean used;

    /** Perceptual hash of the stored picture, see {@link ImageSanitizer#dHash}. */
    private Long dhash;

    @Column(name = "anomaly_suspected", nullable = false)
    private boolean anomalySuspected;

    @Column(name = "anomaly_reason")
    private String anomalyReason;

    @Column(name = "anomaly_confidence")
    private Double anomalyConfidence;

    @Column(name = "kg_estimate_low")
    private Integer kgEstimateLow;

    @Column(name = "kg_estimate_high")
    private Integer kgEstimateHigh;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false)
    private ReviewStatus reviewStatus = ReviewStatus.NONE;

    @Column(name = "review_note")
    private String reviewNote;

    @Column(name = "review_requested_at")
    private Instant reviewRequestedAt;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Photo() {
    }

    public Photo(Long ownerId, Kind kind, String contentType, byte[] data, long dhash) {
        this.id = UUID.randomUUID();
        this.ownerId = ownerId;
        this.kind = kind;
        this.contentType = contentType;
        this.data = data;
        this.dhash = dhash;
    }

    public void recordVerdict(boolean accepted, String title, String description, String dirtLevel, String wasteType) {
        this.aiAccepted = accepted;
        this.aiTitle = title;
        this.aiDescription = description;
        this.dirtLevel = dirtLevel;
        this.wasteType = wasteType;
    }

    public void recordAnomaly(boolean suspected, String reason, double confidence) {
        this.anomalySuspected = suspected;
        this.anomalyReason = reason;
        this.anomalyConfidence = confidence;
    }

    public void recordKgEstimate(Integer low, Integer high) {
        this.kgEstimateLow = low;
        this.kgEstimateHigh = high;
    }

    public void markUsed() {
        this.used = true;
    }

    /** The owner contests a rejection: an admin will look at it. */
    public void requestReview() {
        requestReview(null);
    }

    public void requestReview(String note) {
        if (reviewStatus == ReviewStatus.APPROVED) {
            return;
        }
        this.reviewStatus = ReviewStatus.PENDING;
        this.reviewRequestedAt = Instant.now();
        if (note != null && !note.isBlank()) {
            this.reviewNote = note.length() > 300 ? note.substring(0, 300) : note;
        }
    }

    public void decideReview(boolean approved, Long reviewerId, String note) {
        this.reviewStatus = approved ? ReviewStatus.APPROVED : ReviewStatus.REJECTED;
        this.reviewNote = note;
        this.reviewedBy = reviewerId;
        this.reviewedAt = Instant.now();
        if (approved) {
            this.aiAccepted = true;
        }
    }

    public UUID getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public Kind getKind() {
        return kind;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getData() {
        return data;
    }

    public boolean isAiAccepted() {
        return aiAccepted;
    }

    public String getAiTitle() {
        return aiTitle;
    }

    public String getAiDescription() {
        return aiDescription;
    }

    public String getDirtLevel() {
        return dirtLevel;
    }

    public String getWasteType() {
        return wasteType;
    }

    public Long getDhash() {
        return dhash;
    }

    public boolean isUsed() {
        return used;
    }

    public boolean isAnomalySuspected() {
        return anomalySuspected;
    }

    public String getAnomalyReason() {
        return anomalyReason;
    }

    public Double getAnomalyConfidence() {
        return anomalyConfidence;
    }

    public Integer getKgEstimateLow() {
        return kgEstimateLow;
    }

    public Integer getKgEstimateHigh() {
        return kgEstimateHigh;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Instant getReviewRequestedAt() {
        return reviewRequestedAt;
    }

    public Long getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
