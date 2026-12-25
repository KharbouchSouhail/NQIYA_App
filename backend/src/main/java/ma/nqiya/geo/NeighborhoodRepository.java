package ma.nqiya.geo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NeighborhoodRepository extends JpaRepository<Neighborhood, Long> {

    @Query("select n from Neighborhood n join fetch n.city c where c.slug = :citySlug order by n.id")
    List<Neighborhood> findByCitySlug(String citySlug);

    @Query("select n from Neighborhood n join fetch n.city order by n.id")
    List<Neighborhood> findAllWithCity();
}
