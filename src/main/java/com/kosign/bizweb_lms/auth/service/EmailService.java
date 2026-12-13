package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.common.config.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final AppProperties appProperties;
    private final ObjectProvider<EmailService> selfProvider;

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    /**
     * Send plain text email.
     */
    public void sendEmail(String to, String subject, String body) {
        if (to == null || to.isBlank()) return; // no address: nothing to send
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }

    /**
     * Sends a plain text email on a background thread once the current database transaction has
     * committed (immediately when there is none), so the caller doesn't wait for the mail server and
     * no email goes out for a change that was rolled back. Failures are logged, not thrown.
     */
    public void sendEmailAfterCommit(String to, String subject, String body) {
        if (to == null || to.isBlank()) return;
        Runnable send = () -> self().sendEmailInBackground(to, subject, body);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    @Async
    public void sendEmailInBackground(String to, String subject, String body) {
        try {
            sendEmail(to, subject, body);
        } catch (Exception e) {
            log.warn("Could not send email \"{}\": {}", subject, e.getMessage());
        }
    }

    /** The Spring proxy of this bean, so that @Async applies to calls made from inside it. */
    private EmailService self() {
        return selfProvider.getObject();
    }

    /**
     * Send HTML email using a Thymeleaf template.
     *
     * @param to          recipient email
     * @param subject     email subject
     * @param templateName template path under templates/ (e.g. "email/device-request-to-hr")
     * @param model       variables for the template
     */
    public void sendHtmlEmail(String to, String subject, String templateName, Map<String, Object> model) {
        if (to == null || to.isBlank()) return; // no address: nothing to send
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setTo(to);
            helper.setSubject(subject);

            Context context = new Context();
            Map<String, Object> mergedModel = model != null ? new HashMap<>(model) : new HashMap<>();
            // Links in emails open the web app (app.frontend-url)
            mergedModel.putIfAbsent("appUrl", appProperties.frontendUrl());
            mergedModel.putIfAbsent("appAdminUrl", mergedModel.get("appUrl"));
            mergedModel.forEach(context::setVariable);
            String htmlBody = templateEngine.process(templateName, context);
            helper.setText(htmlBody, true);

            mailSender.send(mimeMessage);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send HTML email to " + to, e);
        }
    }
}
