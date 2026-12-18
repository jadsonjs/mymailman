package com.mymailman.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Data receive from client
 * @param to
 * @param subject
 * @param html
 * @param sender
 */
public record EmailRequest(
        @NotBlank @Email String to,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 50000) String html,
        @NotBlank String sender
)
{ }
