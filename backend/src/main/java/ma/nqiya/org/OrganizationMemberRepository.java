package ma.nqiya.org;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    @EntityGraph(attributePaths = "user")
    List<OrganizationMember> findByOrganizationIdOrderByJoinedAtAsc(Long organizationId);

    @EntityGraph(attributePaths = {"organization", "user"})
    List<OrganizationMember> findByUserIdOrderByJoinedAtAsc(Long userId);

    @EntityGraph(attributePaths = "user")
    Optional<OrganizationMember> findByOrganizationIdAndUserId(Long organizationId, Long userId);

    boolean existsByOrganizationIdAndUserId(Long organizationId, Long userId);

    long countByOrganizationId(Long organizationId);
}
