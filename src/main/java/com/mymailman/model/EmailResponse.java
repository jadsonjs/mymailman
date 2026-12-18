package com.mymailman.model;

/**
 * REsponse send to client
 * @param status
 * @param messageId
 */
public record EmailResponse(String status, String messageId) { }
