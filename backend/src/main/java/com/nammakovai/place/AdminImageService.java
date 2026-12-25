package com.nammakovai.place;

import com.nammakovai.audit.AuditAction;
import com.nammakovai.audit.AuditEntity;
import com.nammakovai.audit.AuditService;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.place.dto.ImageDetails;
import com.nammakovai.place.dto.ImageResponse;
import com.nammakovai.storage.ImageProcessor;
import com.nammakovai.storage.ImageStorage;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Photos live in two places: the file in a folder, the facts in the database. A database
 * transaction cannot undo a file, so the order matters:
 * adding = file first, then the row (and delete the file again if the row fails);
 * deleting = row first, then the file. At worst a useless file is left over, but a page
 * never shows a photo that does not exist.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminImageService {

    private static final int MAX_IMAGES = 20;

    private final PlaceRepository places;
    private final PlaceImageRepository images;
    private final ImageProcessor processor;
    private final ImageStorage storage;
    private final AuditService audit;
    private final TransactionTemplate transaction;

    AdminImageService(PlaceRepository places, PlaceImageRepository images, ImageProcessor processor,
            ImageStorage storage, AuditService audit, PlatformTransactionManager transactionManager) {
        this.places = places;
        this.images = images;
        this.processor = processor;
        this.storage = storage;
        this.audit = audit;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Also for drafts and archived places, whose public page does not exist. */
    public List<ImageResponse> list(Long placeId) {
        if (!places.existsById(placeId)) {
            throw placeNotFound();
        }
        return images.findByPlace_IdOrderBySortOrderAscIdAsc(placeId).stream().map(ImageResponse::from).toList();
    }

    public ImageResponse add(Long placeId, byte[] file, ImageDetails details) {
        if (!places.existsById(placeId)) {
            throw placeNotFound();
        }
        String key = storage.save(processor.process(file));
        try {
            return transaction.execute(status -> insert(placeId, key, details));
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    private ImageResponse insert(Long placeId, String key, ImageDetails details) {
        // Locked, because two uploads at once could both believe they are the first photo.
        places.lock(placeId).orElseThrow(AdminImageService::placeNotFound);
        long existing = images.countByPlace_Id(placeId);
        if (existing >= MAX_IMAGES) {
            throw new ConflictException("A place can have at most " + MAX_IMAGES + " photos.");
        }
        boolean cover = existing == 0;
        PlaceImage image = images.saveAndFlush(
                new PlaceImage(places.getReferenceById(placeId), key, details, cover));
        ImageResponse after = ImageResponse.from(image);
        audit.record(AuditAction.CREATE, AuditEntity.PLACE_IMAGE, image.getId(), null, after);
        return after;
    }

    public ImageResponse update(Long imageId, ImageDetails details) {
        return transaction.execute(status -> {
            PlaceImage image = find(imageId);
            ImageResponse before = ImageResponse.from(image);
            image.apply(details);
            return recordUpdate(before, image);
        });
    }

    public ImageResponse makeCover(Long imageId) {
        return transaction.execute(status -> {
            PlaceImage found = find(imageId);
            ImageResponse before = ImageResponse.from(found);
            Long placeId = found.getPlace().getId();
            places.lock(placeId);
            // The old cover must go first: the database allows only one at any moment.
            images.removeCover(placeId);
            PlaceImage image = find(imageId); // removeCover made Hibernate forget what it had loaded
            image.makeCover();
            return recordUpdate(before, image);
        });
    }

    public void delete(Long imageId) {
        String key = transaction.execute(status -> {
            PlaceImage image = find(imageId);
            Long placeId = image.getPlace().getId();
            places.lock(placeId);
            images.delete(image);
            images.flush();
            if (image.isCover()) {
                images.findFirstByPlace_IdOrderBySortOrderAscIdAsc(placeId).ifPresent(PlaceImage::makeCover);
            }
            audit.record(AuditAction.DELETE, AuditEntity.PLACE_IMAGE, imageId, ImageResponse.from(image), null);
            return image.getStorageKey();
        });
        storage.delete(key);
    }

    private ImageResponse recordUpdate(ImageResponse before, PlaceImage image) {
        images.flush();
        ImageResponse after = ImageResponse.from(image);
        if (!after.equals(before)) {
            audit.record(AuditAction.UPDATE, AuditEntity.PLACE_IMAGE, image.getId(), before, after);
        }
        return after;
    }

    private PlaceImage find(Long imageId) {
        return images.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("This photo does not exist."));
    }

    private static ResourceNotFoundException placeNotFound() {
        return new ResourceNotFoundException("This place does not exist.");
    }
}
