package ma.nqiya.config;

import java.util.Arrays;
import java.util.List;

import ma.nqiya.reward.RewardService;
import ma.nqiya.spot.Spot;
import ma.nqiya.user.Rank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public, cacheable game rules so the client never hard-codes them. */
@RestController
public class ConfigController {

    private final AppProperties props;

    public ConfigController(AppProperties props) {
        this.props = props;
    }

    public record RankInfo(Rank rank, int minXp, int xpMultiplier, int coinMultiplier, int levelUpGift,
                           String tagline) {
    }

    public record Rewards(int cleanupXp, int cleanupCoins, int organizerXp, int organizerCoins) {
    }

    /** Product identity. The domain is configuration, never written into the client bundle. */
    public record BrandInfo(String name, String domain, String tagline, String contactEmail) {
    }

    public record PublicConfig(List<RankInfo> ranks, Rewards rewards, int maxRadiusKm, int maxGpsAccuracyMeters,
                               String aiProvider, BrandInfo brand, boolean demoMode, List<String> categories) {
    }

    @GetMapping("/api/config")
    public PublicConfig config() {
        List<RankInfo> ranks = Arrays.stream(Rank.values())
                .map(r -> new RankInfo(r, r.minXp(), r.xpMultiplier(), r.coinMultiplier(), r.levelUpGift(), r.tagline()))
                .toList();
        AppProperties.Brand brand = props.brand();
        return new PublicConfig(ranks,
                new Rewards(RewardService.CLEANUP_XP, RewardService.CLEANUP_COINS,
                        RewardService.ORGANIZER_XP, RewardService.ORGANIZER_COINS),
                10, 100, props.ai().provider(),
                new BrandInfo(brand.name(), brand.domain(), brand.tagline(), brand.contactEmail()),
                props.demo().enabled(),
                Arrays.stream(Spot.Category.values()).map(Enum::name).toList());
    }
}
