package ma.nqiya.badge;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserBadgeRepository extends JpaRepository<UserBadge, Long> {

    List<UserBadge> findByUserIdOrderByAwardedAtAsc(Long userId);

    boolean existsByUserIdAndBadgeCode(Long userId, String badgeCode);

    long countByUserId(Long userId);
}
