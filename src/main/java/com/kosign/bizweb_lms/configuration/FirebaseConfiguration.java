package com.kosign.bizweb_lms.configuration;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Firebase Admin SDK (push notifications) for the project set in {@code firebase.project-id}.
 * The service-account key is loaded from {@code firebase.service-account}: either
 * {@code classpath:<file>} or {@code file:<absolute path>} (keep real keys out of git and
 * point FIREBASE_SERVICE_ACCOUNT at them in each environment).
 */
@Configuration("FirebaseConfiguration")
public class FirebaseConfiguration {

    @Value("${firebase.service-account}")
    private String serviceAccountLocation;

    @Value("${firebase.project-id}")
    private String projectId;

    @Bean
    @Primary
    public FirebaseApp firebaseApp() throws IOException {
        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance();
        }

        Resource resource = new DefaultResourceLoader().getResource(serviceAccountLocation);
        if (!resource.exists()) {
            throw new IllegalStateException("Firebase service account key not found at " + serviceAccountLocation
                    + ". Download it from Firebase console > Project settings > Service accounts (project "
                    + projectId + ") and set FIREBASE_SERVICE_ACCOUNT.");
        }

        try (InputStream serviceAccount = resource.getInputStream()) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                    .setProjectId(projectId)
                    .build();
            return FirebaseApp.initializeApp(options);
        }
    }

    @Bean
    public FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }
}
