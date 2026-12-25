package com.nammakovai.storage;

import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Serves the upload folder at /media/. On a server Nginx does this instead (frontend/nginx/site/pages.conf). */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class MediaConfig implements WebMvcConfigurer {

    private final String folder;

    public MediaConfig(StorageProperties properties) {
        String uri = properties.directory().toUri().toString();
        this.folder = uri.endsWith("/") ? uri : uri + "/"; // Spring needs the slash to see a folder
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(ImageStorage.PUBLIC_PATH + "**")
                .addResourceLocations(folder)
                // A changed photo gets a new name, so browsers may keep each file for a year.
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
