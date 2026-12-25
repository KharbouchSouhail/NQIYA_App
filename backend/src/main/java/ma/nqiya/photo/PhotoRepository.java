package ma.nqiya.photo;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PhotoRepository extends JpaRepository<Photo, UUID> {

    /** Hamming distance between 64-bit perceptual hashes, computed by PostgreSQL. */
    @Query(value = """
            select exists (
                select 1 from photo
                where used = true and dhash is not null and id <> :exceptId
                  and bit_count((dhash # :dhash)::bit(64)) <= :maxDistance)
            """, nativeQuery = true)
    boolean existsSimilarUsed(long dhash, int maxDistance, UUID exceptId);

    Optional<Photo> findByIdAndOwnerId(UUID id, Long ownerId);

    Page<Photo> findByReviewStatusOrderByReviewRequestedAtAsc(Photo.ReviewStatus status, Pageable pageable);

    long countByReviewStatus(Photo.ReviewStatus status);

    Page<Photo> findByOwnerIdOrderByCreatedAtDesc(Long ownerId, Pageable pageable);
}
