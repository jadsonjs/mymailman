package com.mymailman.model;

/**
 * Data send in rabbit queue
 * @param id
 * @param encryptedPayload
 */
public record QueuedData(String id, String encryptedPayload) { }
