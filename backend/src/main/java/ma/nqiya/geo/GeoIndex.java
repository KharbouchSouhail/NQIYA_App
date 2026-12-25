package ma.nqiya.geo;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/** Resolves the city and neighbourhood of a coordinate using the seeded rectangles. */
@Service
public class GeoIndex {

    public static final String DEFAULT_CITY = "casablanca";

    private final CityRepository cities;
    private final NeighborhoodRepository neighborhoods;

    public GeoIndex(CityRepository cities, NeighborhoodRepository neighborhoods) {
        this.cities = cities;
        this.neighborhoods = neighborhoods;
    }

    public record Location(String citySlug, String cityName, String neighborhood) {
    }

    public List<City> activeCities() {
        return cities.findByActiveTrueOrderByNameAsc();
    }

    public City defaultCity() {
        return cities.findBySlug(DEFAULT_CITY).orElseGet(() -> activeCities().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No city configured")));
    }

    /** Returns the neighbourhood whose rectangle contains the point, or null when none matches. */
    public Location resolve(double lat, double lng) {
        for (Neighborhood n : neighborhoods.findAllWithCity()) {
            if (n.contains(lat, lng)) {
                return new Location(n.getCity().getSlug(), n.getCity().getName(), n.getName());
            }
        }
        City fallback = nearestCity(lat, lng);
        return new Location(fallback.getSlug(), fallback.getName(), null);
    }

    private City nearestCity(double lat, double lng) {
        City best = null;
        double bestDistance = Double.MAX_VALUE;
        for (City c : activeCities()) {
            double d = Math.pow(c.getCenterLat() - lat, 2) + Math.pow(c.getCenterLng() - lng, 2);
            if (d < bestDistance) {
                bestDistance = d;
                best = c;
            }
        }
        return best != null ? best : defaultCity();
    }

    public static String normalizeSlug(String slug) {
        return slug == null || slug.isBlank() ? DEFAULT_CITY : slug.trim().toLowerCase(Locale.ROOT);
    }
}
