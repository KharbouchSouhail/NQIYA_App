package ma.nqiya.badge;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BadgeRepository extends JpaRepository<Badge, String> {

    List<Badge> findAllByOrderByCodeAsc();

    Optional<Badge> findByCode(String code);
}
