package com.kosign.bizweb_lms.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Data source and storage folder names. Per-environment values (public URL, web app URL, storage
 * root) are in {@link AppProperties}. Storage layout: {@code <storage root>/storage/image} and
 * {@code <storage root>/storage/temporary}.
 */
@Configuration
public class BuildConfig {

    /** Subfolder for image files under storage root. */
    public static final String IMAGE            = "image";

    /** Subfolder for non-image files under storage root. */
    public static final String TEMPORARY        = "temporary";

    /** Storage root name (storage/image, storage/temporary). */
    public static final String STORAGE          = "storage";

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
        DataSource dataSource = dataSourceBuilder.build();
        renameLegacyColumns(dataSource);
        return dataSource;
    }

    /**
     * One-time, idempotent schema rename for databases created by older versions: the login ID column
     * used to be called bizplay_id. It runs here, before Hibernate's ddl-auto=update, so Hibernate finds
     * the renamed column (with its data) instead of adding a new, empty login_id column.
     */
    private static void renameLegacyColumns(DataSource dataSource) {
        String sql = """
                DO $$
                DECLARE t text;
                BEGIN
                  FOREACH t IN ARRAY ARRAY['users', 'overtime_balance'] LOOP
                    IF EXISTS (SELECT 1 FROM information_schema.columns
                               WHERE table_schema = current_schema() AND table_name = t AND column_name = 'bizplay_id')
                       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
                               WHERE table_schema = current_schema() AND table_name = t AND column_name = 'login_id') THEN
                      EXECUTE format('ALTER TABLE %I RENAME COLUMN bizplay_id TO login_id', t);
                    END IF;
                  END LOOP;
                  -- Job types used to be a fixed SW / NON_SW list; companies now define their own codes.
                  ALTER TABLE IF EXISTS users DROP CONSTRAINT IF EXISTS users_job_type_check;
                  ALTER TABLE IF EXISTS overtime_balance DROP CONSTRAINT IF EXISTS overtime_balance_job_type_check;
                  -- A company may now name several kinds of schedule on the same base (full time / part time).
                  ALTER TABLE IF EXISTS work_hour_set DROP CONSTRAINT IF EXISTS uk5iaww4v0lid09hr9wg5ex69ju;
                  -- Kinds may now be based on FLEXIBLE too; the old check allowed only FULL_TIME / PART_TIME.
                  ALTER TABLE IF EXISTS work_hour_set DROP CONSTRAINT IF EXISTS work_hour_set_work_type_check;
                END $$;
                """;
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not rename bizplay_id columns to login_id: " + e.getMessage(), e);
        }
    }
}
