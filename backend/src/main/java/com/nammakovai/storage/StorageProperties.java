package com.nammakovai.storage;

import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param directory the folder for uploaded photos */
@Validated
@ConfigurationProperties("app.storage")
public record StorageProperties(@NotNull Path directory) {

    public StorageProperties {
        directory = directory == null ? null : directory.toAbsolutePath().normalize();
    }
}
