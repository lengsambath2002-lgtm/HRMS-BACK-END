package com.kosign.bizweb_lms.configuration;

import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Hibernate settings that every environment needs, kept in code because application.properties is not
 * versioned.
 */
@Configuration
public class JpaPerformanceConfig {

    /**
     * Load related rows (roles, departments, job types, leave types, ...) up to 100 at a time instead of one
     * query per row: employee and leave lists of ~130 people ran 280-420 queries per request.
     * A value set in application.properties still wins.
     */
    @Bean
    public HibernatePropertiesCustomizer batchFetchCustomizer() {
        return props -> props.putIfAbsent("hibernate.default_batch_fetch_size", 100);
    }
}
