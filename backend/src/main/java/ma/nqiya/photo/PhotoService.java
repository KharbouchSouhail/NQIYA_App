package ma.nqiya.photo;

import java.io.IOException;
import java.util.UUID;

import ma.nqiya.common.exception.ApiException;
import ma.nqiya.config.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PhotoService {

    /** Stands in for "no photo to exclude" in the duplicate query. */
    private static final UUID NONE = new UUID(0, 0);

    private final PhotoRepository photos;
    private final AppProperties props;

    public PhotoService(PhotoRepository photos, AppProperties props) {
        this.photos = photos;
        this.props = props;
    }

    /** Validates an uploaded image and returns it re-encoded as a metadata-free JPEG. */
    public UploadedImage read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("PHOTO_REQUIRED", "A photo is required");
        }
        if (file.getSize() > props.uploads().maxBytes()) {
            throw ApiException.badRequest("PHOTO_TOO_LARGE", "The photo is too large");
        }
        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("PHOTO_UNREADABLE", "The photo could not be read");
        }
        ImageSanitizer.CleanImage clean = ImageSanitizer.sanitize(raw);
        return new UploadedImage("image/jpeg", clean.jpeg(), clean.dhash());
    }

    /** True when a nearly identical picture was already used in a published report or a finished cleanup. */
    @Transactional(readOnly = true)
    public boolean isDuplicate(long dhash, UUID exceptPhotoId) {
        return photos.existsSimilarUsed(dhash, props.abuse().duplicatePhotoMaxDistance(),
                exceptPhotoId == null ? NONE : exceptPhotoId);
    }

    @Transactional
    public Photo save(Photo photo) {
        return photos.save(photo);
    }

    @Transactional(readOnly = true)
    public Photo get(UUID id) {
        return photos.findById(id).orElseThrow(() -> ApiException.notFound("Photo"));
    }

    public record UploadedImage(String contentType, byte[] data, long dhash) {
    }
}
