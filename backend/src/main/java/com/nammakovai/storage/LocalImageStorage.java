package com.nammakovai.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Keeps photos in a folder on this computer (in production: a Docker volume). */
@Component
public class LocalImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalImageStorage.class);

    private final Path directory;

    public LocalImageStorage(StorageProperties properties) throws IOException {
        this.directory = Files.createDirectories(properties.directory());
    }

    @Override
    public String save(ProcessedImage image) {
        // The name is always our own. A name from the user, like "../../app.jar", could
        // overwrite files outside this folder.
        String key = UUID.randomUUID() + ".jpg";
        try {
            Files.write(directory.resolve(key), image.full());
            Files.write(directory.resolve(ImageStorage.thumbnailKey(key)), image.thumbnail());
            return key;
        } catch (IOException e) {
            delete(key);
            throw new UncheckedIOException("Could not save the image", e);
        }
    }

    @Override
    public void delete(String key) {
        for (String name : new String[] {key, ImageStorage.thumbnailKey(key)}) {
            try {
                Files.deleteIfExists(directory.resolve(name));
            } catch (IOException e) {
                // A leftover file only wastes space. Not worth failing the request.
                log.warn("Could not delete image file {}", name, e);
            }
        }
    }
}
