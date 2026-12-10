package com.kosign.bizweb_lms.configuration;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "calendarific.api")
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CalendarificProperties {
    private String url;
    private String key;
}
