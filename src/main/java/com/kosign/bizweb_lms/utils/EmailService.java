package com.kosign.bizweb_lms.utils;

import com.kosign.bizweb_lms.configuration.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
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
