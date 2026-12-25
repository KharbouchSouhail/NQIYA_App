package ma.nqiya.spot;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpotEventRepository extends JpaRepository<SpotEvent, Long> {

    List<SpotEvent> findBySpotIdOrderByCreatedAtAscIdAsc(Long spotId);

    long countBySpotIdAndType(Long spotId, SpotEvent.Type type);

    long countByActorIdAndType(Long actorId, SpotEvent.Type type);

    boolean existsBySpotIdAndTypeAndActorId(Long spotId, SpotEvent.Type type, Long actorId);
}
