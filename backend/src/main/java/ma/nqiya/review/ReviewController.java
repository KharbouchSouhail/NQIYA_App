package ma.nqiya.review;

import java.util.UUID;

import jakarta.validation.Valid;
import ma.nqiya.security.CurrentUser;
import ma.nqiya.spot.SpotDtos.ReviewRequest;
import ma.nqiya.spot.SpotDtos.ReviewState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Owner-side recourse for a photo the AI refused. Decisions happen in the admin review queue. */
@RestController
@RequestMapping("/api/spots/reviews")
public class ReviewController {

    private final ReviewService reviews;
    private final CurrentUser currentUser;

    public ReviewController(ReviewService reviews, CurrentUser currentUser) {
        this.reviews = reviews;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ReviewState request(@Valid @RequestBody ReviewRequest request) {
        return reviews.request(currentUser.id(), request);
    }

    @GetMapping("/{photoId}")
    public ReviewState state(@PathVariable UUID photoId) {
        return reviews.state(currentUser.id(), photoId);
    }
}
