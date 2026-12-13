package com.kosign.bizweb_lms.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kosign.bizweb_lms.notification.dto.WebPushNotificationRequest;
import com.kosign.bizweb_lms.notification.dto.WebPushSubscriptionRequest;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.notification.model.WebPushSubscription;
import com.kosign.bizweb_lms.notification.repository.WebPushSubscriptionRepository;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

@Service
public class WebPushService {
    private static final Logger logger = Logger.getLogger(WebPushService.class.getName());
    private final WebPushSubscriptionRepository subscriptionRepository;
    private final PushService pushService;
    private final ObjectMapper objectMapper;
    private final String publicKeyString;

    public WebPushService(
            WebPushSubscriptionRepository subscriptionRepository,
            @Value("${web.push.vapid.public.key}") String publicKey,
            @Value("${web.push.vapid.private.key}") String privateKey,
            @Value("${web.push.vapid.subject}") String subject
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.publicKeyString = publicKey;
        
        // Add BouncyCastle provider for encryption
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        
        try {
            this.pushService = new PushService(publicKey, privateKey, subject);
        } catch (GeneralSecurityException e) {
            throw new RuntimeException("Failed to initialize Web Push service", e);
        }
        
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Register a web push subscription
     */
    public WebPushSubscription subscribe(Long userId, WebPushSubscriptionRequest request) {
        // Check if subscription already exists
        Optional<WebPushSubscription> existing = subscriptionRepository.findByEndpoint(request.getEndpoint());
        
        if (existing.isPresent()) {
            WebPushSubscription subscription = existing.get();
            if (!java.util.Objects.equals(subscription.getUserId(), userId)) {
                // The browser now belongs to someone else (e.g. another person signed in on it):
                // drop the old registration instead of handing the previous user's record over.
                subscriptionRepository.delete(subscription);
                subscriptionRepository.flush();
                return subscribe(userId, request);
            }
            subscription.setP256dh(request.getKeys().getP256dh());
            subscription.setAuth(request.getKeys().getAuth());
            return subscriptionRepository.save(subscription);
        }
        
        // Create new subscription
        WebPushSubscription subscription = new WebPushSubscription();
        subscription.setUserId(userId);
        subscription.setEndpoint(request.getEndpoint());
        subscription.setP256dh(request.getKeys().getP256dh());
        subscription.setAuth(request.getKeys().getAuth());
        
        return subscriptionRepository.save(subscription);
    }

    /**
     * Unregister a web push subscription
     */
    @Transactional
    public void unsubscribe(String endpoint) {
        subscriptionRepository.deleteByEndpoint(endpoint);
    }

    /**
     * Send web push notification to a specific user
     */
    public void sendNotificationToUser(Long userId, WebPushNotificationRequest request) {
        List<WebPushSubscription> subscriptions = subscriptionRepository.findByUserId(userId);
        sendToSubscriptions(subscriptions, request);
    }

    /**
     * Send web push notification to multiple users
     */
    public void sendNotificationToUsers(List<Long> userIds, WebPushNotificationRequest request) {
        List<WebPushSubscription> subscriptions = new ArrayList<>();
        for (Long userId : userIds) {
            subscriptions.addAll(subscriptionRepository.findByUserId(userId));
        }
        sendToSubscriptions(subscriptions, request);
    }

    /**
     * Send web push notification to all subscribed users of every company.
     * Not used by request handlers; prefer {@link #sendNotificationToOrganization}.
     */
    public void sendNotificationToAll(WebPushNotificationRequest request) {
        List<WebPushSubscription> subscriptions = subscriptionRepository.findAll();
        sendToSubscriptions(subscriptions, request);
    }

    /** Send web push notification to all subscribed employees of one company. */
    public void sendNotificationToOrganization(String orgId, WebPushNotificationRequest request) {
        sendToSubscriptions(subscriptionRepository.findAllByOrganizationId(orgId), request);
    }

    public Optional<WebPushSubscription> findByEndpoint(String endpoint) {
        return subscriptionRepository.findByEndpoint(endpoint);
    }

    /**
     * Send notification to a list of subscriptions
     */
    private void sendToSubscriptions(List<WebPushSubscription> subscriptions, WebPushNotificationRequest request) {
        if (subscriptions.isEmpty()) {
            logger.info("No web push subscriptions found");
            return;
        }

        // Build notification payload
        Map<String, Object> payload = new HashMap<>();
        payload.put("title", request.getTitle());
        payload.put("body", request.getBody());
        if (request.getIcon() != null) {
            payload.put("icon", request.getIcon());
        }
        if (request.getBadge() != null) {
            payload.put("badge", request.getBadge());
        }
        if (request.getImage() != null) {
            payload.put("image", request.getImage());
        }
        if (request.getUrl() != null) {
            payload.put("url", request.getUrl());
        }

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to serialize notification payload: " + e.getMessage());
        }

        int successCount = 0;
        int failureCount = 0;
        List<String> failedEndpoints = new ArrayList<>();

        for (WebPushSubscription subscription : subscriptions) {
            try {
                Subscription pushSubscription = new Subscription(
                        subscription.getEndpoint(),
                        new Subscription.Keys(subscription.getP256dh(), subscription.getAuth())
                );

                Notification notification = new Notification(pushSubscription, payloadJson);
                pushService.send(notification);
                successCount++;
            } catch (Exception e) {
                failureCount++;
                failedEndpoints.add(subscription.getEndpoint());
                logger.warning("Failed to send web push notification to " + subscription.getEndpoint() + ": " + e.getMessage());
                
                // If subscription is invalid, remove it
                if (e.getMessage() != null && 
                    (e.getMessage().contains("410") || 
                     e.getMessage().contains("Gone") ||
                     e.getMessage().contains("expired"))) {
                    try {
                        subscriptionRepository.deleteByEndpoint(subscription.getEndpoint());
                        logger.info("Removed invalid subscription: " + subscription.getEndpoint());
                    } catch (Exception deleteEx) {
                        logger.warning("Failed to remove invalid subscription: " + deleteEx.getMessage());
                    }
                }
            }
        }

        logger.info(String.format("Web push notification sent: %d success, %d failed", successCount, failureCount));
    }

    /**
     * Get public VAPID key for client-side subscription
     * Returns the base64-encoded public key string that browsers need for subscription
     */
    public String getPublicKey() {
        return publicKeyString;
    }
}

