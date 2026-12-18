package com.mymailman.mail;

import com.google.auth.oauth2.UserCredentials;
import com.mymailman.config.MailmanProperties;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.Properties;

/** Uses Google's OAuth refresh token to obtain short-lived SMTP XOAUTH2 credentials. */
@Component
public class GmailOAuthSender {

    private final AccountRegistry accountRegistry;

    public GmailOAuthSender(AccountRegistry accountRegistry) {
        this.accountRegistry = accountRegistry;
    }

    public void send(String recipient, String subject, String html) throws Exception {
        MailmanProperties.Account account = accountRegistry.getDefault();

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
        var helper = new org.springframework.mail.javamail.MimeMessageHelper(message, "UTF-8");
        helper.setFrom(account.email(), account.displayName() == null ? account.email() : account.displayName());
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(html, true);
        sender.send(message);
    }
}

