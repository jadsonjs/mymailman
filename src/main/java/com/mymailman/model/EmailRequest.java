package com.mymailman.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Email fields submitted as JSON; attachment bytes are represented as Base64 strings. */
public record EmailRequest(
        @Email String to,
        @Size(max = 100) List<@NotBlank @Email String> cc,
        @Size(max = 100) List<@NotBlank @Email String> bcc,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 50000) String body,
        @Size(max = 10) List<@Valid EmailRequestAttachment> attachments,
        @NotBlank String sender,
        @Size(max = 100) String accountId
) {
    public EmailRequest {
        cc = cc == null ? List.of() : List.copyOf(cc);
        bcc = bcc == null ? List.of() : List.copyOf(bcc);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }
}
