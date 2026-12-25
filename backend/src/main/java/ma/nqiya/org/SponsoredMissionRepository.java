package ma.nqiya.org;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SponsoredMissionRepository extends JpaRepository<SponsoredMission, Long> {

    List<SponsoredMission> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId);

    boolean existsBySpotId(Long spotId);

    List<SponsoredMission> findBySpotId(Long spotId);

    List<SponsoredMission> findByOrganizationIdAndCreatedAtBetween(Long organizationId, Instant from, Instant to);
}
