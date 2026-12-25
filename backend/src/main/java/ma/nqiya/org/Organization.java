package ma.nqiya.org;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "organization")
public class Organization {

    public enum Kind { NGO, CLUB, COMPANY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Column(nullable = false)
    private String city = "casablanca";

    private String description;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Organization() {
    }

    public Organization(String name, String slug, Kind kind, String city, String description, String contactEmail,
                        Long createdBy, boolean demo) {
        this.name = name;
        this.slug = slug;
        this.kind = kind;
        this.city = city;
        this.description = description;
        this.contactEmail = contactEmail;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public Kind getKind() {
        return kind;
    }

    public String getCity() {
        return city;
    }

    public String getDescription() {
        return description;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public boolean isDemo() {
        return demo;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
