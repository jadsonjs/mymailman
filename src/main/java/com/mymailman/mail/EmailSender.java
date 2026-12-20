package com.mymailman.mail;

import com.mymailman.model.EmailRequest;

/** Provider boundary used by the queue consumer. */
public interface EmailSender {

    void send(EmailRequest request, String renderedHtml) throws Exception;
}
