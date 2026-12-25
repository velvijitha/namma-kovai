package com.nammakovai.place;

import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.place.dto.ImageDetails;
import com.nammakovai.place.dto.ImageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: photos")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminImageController {

    private final AdminImageService service;

    public AdminImageController(AdminImageService service) {
        this.service = service;
    }

    @GetMapping("/places/{placeId}/images")
    @Operation(summary = "The photos of any place, also of a draft")
    public List<ImageResponse> list(@PathVariable Long placeId) {
        return service.list(placeId);
    }

    @PostMapping(path = "/places/{placeId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a photo (JPEG or PNG, at most 10 MB). The first one becomes the cover")
    public ImageResponse add(@PathVariable Long placeId, @RequestPart MultipartFile file,
            @Valid @ParameterObject @ModelAttribute ImageDetails details) throws IOException {
        return service.add(placeId, file.getBytes(), details);
    }

    @PutMapping("/images/{id}")
    @Operation(summary = "Edit the description, credit, licence or order of a photo")
    public ImageResponse update(@PathVariable Long id, @Valid @RequestBody ImageDetails details) {
        return service.update(id, details);
    }

    @PostMapping("/images/{id}/cover")
    @Operation(summary = "Use this photo as the cover")
    public ImageResponse makeCover(@PathVariable Long id) {
        return service.makeCover(id);
    }

    @DeleteMapping("/images/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a photo for good")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
