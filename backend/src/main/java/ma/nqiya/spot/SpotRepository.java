package ma.nqiya.spot;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SpotRepository extends JpaRepository<Spot, Long> {

    /**
     * Open spots inside a bounding box; the exact radius is refined in memory with the haversine distance.
     * Demo spots are only returned when {@code includeDemo} is true (jury demo mode).
     */
    @EntityGraph(attributePaths = "organizer")
    @Query("""
            select s from Spot s
            where s.closed = false
              and s.status in :statuses
              and s.latitude between :minLat and :maxLat
              and s.longitude between :minLng and :maxLng
              and (:includeDemo = true or s.demo = false)
            """)
    List<Spot> findInBox(Collection<SpotStatus> statuses, double minLat, double maxLat, double minLng,
                         double maxLng, boolean includeDemo);

    @EntityGraph(attributePaths = "organizer")
    @Query("""
            select s from Spot s
            where s.closed = false and s.status in :statuses
              and (:includeDemo = true or s.demo = false)
            order by s.createdAt desc
            """)
    List<Spot> findOpenByStatus(Collection<SpotStatus> statuses, boolean includeDemo, Pageable pageable);

    @EntityGraph(attributePaths = "organizer")
    Page<Spot> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(SpotStatus status);

    long countByStatusAndDemoFalse(SpotStatus status);

    long countByOrganizerIdAndCreatedAtAfter(Long organizerId, Instant after);

    /** Mission accomplished: used for the organiser badge. */
    long countByOrganizerIdAndStatus(Long organizerId, SpotStatus status);

    /** Spots still dirty after a while are expired by the scheduler. */
    List<Spot> findByStatusAndClosedFalseAndCreatedAtBefore(SpotStatus status, Instant before);

    /** Cleaned missions that feed the public impact numbers (never demo data). */
    @Query("""
            select s from Spot s
            where s.status = ma.nqiya.spot.SpotStatus.CLEAN
              and s.demo = false
              and s.cleanedAt is not null
            order by s.cleanedAt desc
            """)
    List<Spot> findCleanedAll();

    @Query("""
            select s from Spot s
            where s.status = ma.nqiya.spot.SpotStatus.CLEAN
              and s.demo = false
              and s.cleanedAt is not null
              and s.city = :city
            order by s.cleanedAt desc
            """)
    List<Spot> findCleanedByCity(String city);

    @Query("""
            select s from Spot s
            where s.status = ma.nqiya.spot.SpotStatus.CLEAN
              and s.demo = false
              and s.cleanedAt >= :from
              and s.cleanedAt < :to
            order by s.cleanedAt desc
            """)
    List<Spot> findCleanedBetween(Instant from, Instant to);

    long countByDemoTrue();

    boolean existsByDemoTrue();
}
