package ma.nqiya.impact;

import java.util.List;

import ma.nqiya.impact.ImpactService.Impact;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public impact dashboard. Never shows demo rows; weights are flagged as estimates. */
@RestController
@RequestMapping("/api/impact")
public class ImpactController {

    private final ImpactService impact;

    public ImpactController(ImpactService impact) {
        this.impact = impact;
    }

    @GetMapping
    public Impact overall(@RequestParam(required = false) String city) {
        return impact.overall(city);
    }

    @GetMapping("/cities")
    public List<Impact> byCity() {
        return impact.byCity();
    }
}
