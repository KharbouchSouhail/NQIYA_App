package ma.nqiya.org;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A mission financed by an organisation: it can target one spot or a whole zone. */
@Entity
@Table(name = "sponsored_mission")
public class SponsoredMission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Column(name = "spot_id")
    private Long spotId;

    private String zone;

    @Column(nullable = false)
    private String title;

    private String description;

    @Column(name = "reward_description")
    private String rewardDescription;

    @Column(name = "budget_mad")
    private BigDecimal budgetMad;

    @Column(name = "equipment_provided")
    private String equipmentProvided;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SponsoredMission() {
    }

    public SponsoredMission(Organization organization, Long spotId, String zone, String title, String description,
                            String rewardDescription, BigDecimal budgetMad, String equipmentProvided,
                            Instant startsAt, Instant endsAt) {
        this.organization = organization;
        this.spotId = spotId;
        this.zone = zone;
        this.title = title;
        this.description = description;
        this.rewardDescription = rewardDescription;
        this.budgetMad = budgetMad;
        this.equipmentProvided = equipmentProvided;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public Long getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public Long getSpotId() {
        return spotId;
    }

    public String getZone() {
        return zone;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getRewardDescription() {
        return rewardDescription;
    }

    public BigDecimal getBudgetMad() {
        return budgetMad;
    }

    public String getEquipmentProvided() {
        return equipmentProvided;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
