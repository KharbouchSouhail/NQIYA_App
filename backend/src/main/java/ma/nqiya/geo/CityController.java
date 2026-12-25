package ma.nqiya.geo;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cities NQIYA operates in, with their map centre. The client never hard-codes them. */
@RestController
@RequestMapping("/api/cities")
public class CityController {

    private final GeoIndex geo;

    public CityController(GeoIndex geo) {
        this.geo = geo;
    }

    public record CityDto(String slug, String name, String country, double centerLat, double centerLng, int zoom) {

        static CityDto of(City city) {
            return new CityDto(city.getSlug(), city.getName(), city.getCountry(), city.getCenterLat(),
                    city.getCenterLng(), city.getZoom());
        }
    }

    @GetMapping
    public List<CityDto> cities() {
        return geo.activeCities().stream().map(CityDto::of).toList();
    }
}
