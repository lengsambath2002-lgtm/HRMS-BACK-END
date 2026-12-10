package com.kosign.bizweb_lms.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Per-environment settings, read from application.properties or environment variables
 * (e.g. APP_PUBLIC_URL, APP_FRONTEND_URL, APP_STORAGE_ROOT), so one build runs locally,
 * on the dev server and in production without code changes.
 */
@Component
public class AppProperties {

    private final String publicUrl;
    private final String frontendUrl;
    private final Path storageRoot;

    public AppProperties(@Value("${app.public-url:http://localhost:8088/}") String publicUrl,
                         @Value("${app.frontend-url:http://localhost:3000/}") String frontendUrl,
                         @Value("${app.storage.root:${user.home}/cohr-storage}") String storageRoot) {
        this.publicUrl = withTrailingSlash(publicUrl);
        this.frontendUrl = withTrailingSlash(frontendUrl);
        this.storageRoot = Paths.get(storageRoot.trim()).toAbsolutePath().normalize();
    }

    /** Public base URL of this backend (without the servlet context path), e.g. https://hr.example.com/. */
    public String publicUrl() {
        return publicUrl;
    }

    /** URL of the web app, used for links in emails, e.g. https://hr.example.com/. */
    public String frontendUrl() {
        return frontendUrl;
    }

    /** Root folder for uploaded files ({@code storage/image} and {@code storage/temporary} live under it). */
    public Path storageRoot() {
        return storageRoot;
    }

    private static String withTrailingSlash(String url) {
        String u = url == null ? "" : url.trim();
        if (u.isEmpty()) return "";
        return u.endsWith("/") ? u : u + "/";
    }
}
