package com.mymailman.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** File bytes encoded with standard Base64. */
public record EmailRequestAttachment(
        @NotBlank @Size(max = 255) String filename,
        @NotBlank String contentType,
        @NotBlank String content,
        /** Optional. It is only populated for inline images, such as a QR code.*/
        String contentId
) { }
