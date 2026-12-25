package ma.nqiya.review;

import ma.nqiya.common.exception.ApiException;
import ma.nqiya.photo.Photo;
import ma.nqiya.photo.PhotoRepository;
import ma.nqiya.spot.SpotDtos.ReviewRequest;
import ma.nqiya.spot.SpotDtos.ReviewState;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Human recourse for a photo the AI refused. The AI verdict is never bypassed by the client: only the owner can ask,
 * and only an admin can decide.
 */
@Service
public class ReviewService {

    private final PhotoRepository photos;

    public ReviewService(PhotoRepository photos) {
        this.photos = photos;
    }

    @Transactional
    public ReviewState request(Long userId, ReviewRequest request) {
        Photo photo = photos.findByIdAndOwnerId(request.photoId(), userId)
                .orElseThrow(() -> ApiException.notFound("Photo"));
        if (photo.isAiAccepted() && photo.getReviewStatus() == Photo.ReviewStatus.NONE) {
            throw ApiException.conflict("REVIEW_NOT_NEEDED", "This photo was already accepted");
        }
        if (photo.getReviewStatus() == Photo.ReviewStatus.PENDING) {
            return new ReviewState(photo.getId(), photo.getReviewStatus().name(), photo.getReviewNote());
        }
        photo.requestReview(request.note());
        return new ReviewState(photo.getId(), photo.getReviewStatus().name(), photo.getReviewNote());
    }

    @Transactional(readOnly = true)
    public ReviewState state(Long userId, java.util.UUID photoId) {
        Photo photo = photos.findByIdAndOwnerId(photoId, userId)
                .orElseThrow(() -> ApiException.notFound("Photo"));
        return new ReviewState(photo.getId(), photo.getReviewStatus().name(), photo.getReviewNote());
    }
}
