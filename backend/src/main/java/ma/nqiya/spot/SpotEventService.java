package ma.nqiya.spot;

import java.util.Map;

import ma.nqiya.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes the spot timeline. Must run in the caller's transaction so an event never outlives its transition. */
@Service
public class SpotEventService {

    private final SpotEventRepository events;

    public SpotEventService(SpotEventRepository events) {
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long spotId, SpotEvent.Type type, User actor, Map<String, Object> payload) {
        events.save(new SpotEvent(spotId, type, actor == null ? null : actor.getId(),
                actor == null ? null : actor.getDisplayName(), payload));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long spotId, SpotEvent.Type type, Long actorId, String actorLabel, Map<String, Object> payload) {
        events.save(new SpotEvent(spotId, type, actorId, actorLabel, payload));
    }

    @Transactional(readOnly = true)
    public java.util.List<SpotEvent> findBySpot(Long spotId) {
        return events.findBySpotIdOrderByCreatedAtAscIdAsc(spotId);
    }

    @Transactional(readOnly = true)
    public boolean exists(Long spotId, SpotEvent.Type type, Long actorId) {
        return events.existsBySpotIdAndTypeAndActorId(spotId, type, actorId);
    }
}
