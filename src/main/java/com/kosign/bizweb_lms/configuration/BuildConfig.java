package com.kosign.bizweb_lms.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Environment-specific configuration: data source, file storage paths, and application base URL.
 * Storage layout: {@code getFolderPath()/storage/image} and {@code getFolderPath()/storage/temporary}.
 * API base URL is used by clients to build absolute URLs (e.g. attachment links); context path is in application.properties.
 */
@Configuration
public class BuildConfig {

    /** Subfolder for image files under storage root. */
    public static final String IMAGE            = "image";

    /** Subfolder for non-image files under storage root. */
    public static final String TEMPORARY        = "temporary";

    /** Storage root name (storage/image, storage/temporary). */
    public static final String STORAGE          = "storage";

    public enum Env {
        Local,
        Dev,
        Real
    }

    public static final Env mode = Env.Dev;

    /** Data source from configuration only. */
    @Bean
    public DataSource getDataSource(
            @Value("${spring.datasource.url:}") String url,
            @Value("${spring.datasource.username:}") String username,
            @Value("${spring.datasource.password:}") String password) {
        DataSourceBuilder<?> dataSourceBuilder = DataSourceBuilder.create();
        dataSourceBuilder.driverClassName("org.postgresql.Driver");

        // The database always comes from configuration (spring.datasource.* in application.properties,
        // config/application.properties, or the DB_URL/DB_USERNAME/DB_PASSWORD environment variables).
        // Credentials are never kept in code.
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("No database configured: set spring.datasource.url, username and password "
                    + "(see src/main/resources/application.properties.example).");
        }
        dataSourceBuilder.url(url);
        dataSourceBuilder.username(username);
        dataSourceBuilder.password(password);
        return dataSourceBuilder.build();
    }

    /**
     * Root folder path for file storage (based on environment mode).
     * Same root for all uploads (e.g. Announcement); only the subfolder differs:
     * <ul>
     *   <li>Attachments (non-image files): {@code getFolderPath()/storage/temporary} ({@link #TEMPORARY})</li>
     *   <li>Images: {@code getFolderPath()/storage/image} ({@link #IMAGE})</li>
     * </ul>
     */
    public static String getFolderPath(){
         switch (mode){
            case Local -> {
                return "D://wehrms";
            }
            case Dev -> {
                return "/Users/admin/bizweb";
            }
            case Real -> {
                return "/home/b2b/wehrm/wehrm-story";
            }
             default -> {
                 return "";
             }
         }
    }

    /**
     * Application base URL (no trailing path). Used to build absolute attachment URLs;
     * combine with {@code server.servlet.context-path} and {@code /files/{filename}} for the full file URL.
     */
    public static String baseUrl() {
        switch (mode){
            case Local -> {
                return "http://localhost:8088/";
            }
            case Dev -> {
                return "https://wehr.kosign.dev/";
            }
            case Real -> {
                return "https://www.kosign.com.kh/wehrm/";
            }
            default -> {
                return "";
            }
        }
    }
}


