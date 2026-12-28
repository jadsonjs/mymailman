package com.mymailman.mail;

import com.mymailman.config.MailmanProperties;
import com.mymailman.model.EmailRequest;
import jakarta.mail.internet.MimeMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.Properties;

/** Standard SMTP username/password transport, for providers that support it. */
@Component
@ConditionalOnProperty(prefix = "mailman", name = "sender-mode", havingValue = "smtp")
public class SmtpEmailSender implements EmailSender {

    private final AccountRegistry accounts;

    public SmtpEmailSender(AccountRegistry accounts) { this.accounts = accounts; }

    @Override public void send(EmailRequest request, String html) throws Exception {
        var account = accounts.getNext(request.accountId());
        var mail = new JavaMailSenderImpl();
        mail.setHost(account.smtpHost());
        mail.setPort(account.smtpPort() == null ? 587 : account.smtpPort());
        mail.setProtocol("smtp");
        mail.setUsername(account.smtpUsername() == null ? account.email() : account.smtpUsername());
        mail.setPassword(account.smtpPassword());
        Properties props = mail.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "20000");
        props.put("mail.smtp.writetimeout", "20000");
        MimeMessage message = mail.createMimeMessage();
        var helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
        helper.setFrom(account.email(), account.displayName() == null ? account.email() : account.displayName());
        if (request.to() != null && !request.to().isBlank())
            helper.setTo(request.to());
        if (!request.cc().isEmpty())
            helper.setCc(request.cc().toArray(String[]::new));
        if (!request.bcc().isEmpty())
            helper.setBcc(request.bcc().toArray(String[]::new));
        helper.setSubject(request.subject());
        helper.setText(html, true);

        // A CID (Content-ID) is a unique identifier given to a file embedded in a MIME e-mail,
        // so that the HTML body can reference it with "cid:<contentId>", e.g. <img src="cid:receipt-qr">.
        // - contentId != null: the file is added inline and displayed inside the body where it is referenced.
        // - contentId == null: the file is added as a regular attachment, listed for the user to open or download.
        for (var attachment : request.attachments()) {
            var content = new ByteArrayResource(Base64.getDecoder().decode(attachment.content()));
            if (attachment.contentId() != null) {
                helper.addInline(attachment.contentId(), content, attachment.contentType()); // aparece no corpo
            } else {
                helper.addAttachment(attachment.filename(), content, attachment.contentType());  // anexo comum
            }
        }

        mail.send(message);
    }
}
