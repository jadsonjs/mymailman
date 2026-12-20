package com.mymailman.mail;

import com.google.auth.oauth2.UserCredentials;
import com.mymailman.config.MailmanProperties;
import com.mymailman.model.EmailRequest;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.Properties;

/** Uses Google's OAuth refresh token to obtain short-lived SMTP XOAUTH2 credentials. */
@Component
@ConditionalOnProperty(prefix = "mailman", name = "sender-mode", havingValue = "oauth")
public class GmailOAuthSender implements EmailSender {

    private final AccountRegistry accountRegistry;

    public GmailOAuthSender(AccountRegistry accountRegistry) {
        this.accountRegistry = accountRegistry;
    }

    public void send(EmailRequest request, String html) throws Exception {
        MailmanProperties.Account account = accountRegistry.getNext(request.accountId());

        var credentials = UserCredentials.newBuilder()
                .setClientId(account.clientId())
                .setClientSecret(account.clientSecret())
                .setRefreshToken(account.refreshToken())
                .build();
        credentials.refreshIfExpired();
        String accessToken = credentials.getAccessToken().getTokenValue();

        var sender = new JavaMailSenderImpl();
        sender.setHost("smtp.gmail.com");
        sender.setPort(587);
        sender.setProtocol("smtp");
        sender.setUsername(account.email());
        sender.setPassword(accessToken);

        Properties smtp = sender.getJavaMailProperties();
        smtp.put("mail.smtp.auth", "true");
        smtp.put("mail.smtp.auth.mechanisms", "XOAUTH2");
        smtp.put("mail.smtp.starttls.enable", "true");
        smtp.put("mail.smtp.starttls.required", "true");
        smtp.put("mail.smtp.ssl.checkserveridentity", "true");
        smtp.put("mail.smtp.connectiontimeout", "10000");
        smtp.put("mail.smtp.timeout", "20000");
        smtp.put("mail.smtp.writetimeout", "20000");

        MimeMessage message = sender.createMimeMessage();
        var helper = new org.springframework.mail.javamail.MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(account.email(), account.displayName() == null ? account.email() : account.displayName());
        if (request.to() != null && !request.to().isBlank())
            helper.setTo(request.to());
        if (!request.cc().isEmpty())
            helper.setCc(request.cc().toArray(String[]::new));
        if (!request.bcc().isEmpty())
            helper.setBcc(request.bcc().toArray(String[]::new));
        helper.setSubject(request.subject());
        helper.setText(html, true);
        for (var attachment : request.attachments()) {
            helper.addAttachment(attachment.filename(), new org.springframework.core.io.ByteArrayResource(java.util.Base64.getDecoder().decode(attachment.content())), attachment.contentType());
        }
        sender.send(message);
    }
}

