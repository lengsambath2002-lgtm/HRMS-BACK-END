package com.kosign.bizweb_lms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableCaching
@EnableAsync
public class BizwebLmsApplication extends SpringBootServletInitializer {

	@Override
	protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
		return application.sources(BizwebLmsApplication.class).properties(DEFAULTS);
	}

	/**
	 * Defaults for every environment (application.properties is not versioned; a value set there wins).
	 * Database structure comes from Flyway migrations in db/migration: a database that already has tables but
	 * no migration history is marked as being at V1 (the baseline) instead of being rebuilt.
	 */
	static final java.util.Map<String, Object> DEFAULTS = java.util.Map.of(
			"spring.flyway.baseline-on-migrate", "true",
			"spring.flyway.baseline-version", "1",
			"spring.jpa.hibernate.ddl-auto", "validate",
			"spring.jpa.show-sql", "false");

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(BizwebLmsApplication.class);
		app.setDefaultProperties(DEFAULTS);
		app.run(args);
	}

//	@Bean
//	CommandLineRunner init(StorageService storageService) {
//		return (args) -> {
//			storageService.deleteAll();
//			storageService.init();
//		};
//	}
}
