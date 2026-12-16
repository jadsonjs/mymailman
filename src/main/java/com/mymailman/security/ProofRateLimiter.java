package com.mymailman.security;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Small fixed-window limiter: at most 20 checks per IP and 300 checks overall per minute. */
@Component
public class ProofRateLimiter {

    private static final int PER_IP_LIMIT = 20;
    private static final int GLOBAL_LIMIT = 300;
    private static final long WINDOW_MS = 60_000;
    private final ConcurrentHashMap<String, Window> clients = new ConcurrentHashMap<>();
    private volatile Window global = new Window(System.currentTimeMillis());

    public synchronized boolean allow(String ip) {
        long now = System.currentTimeMillis();
        if (global.expired(now)) global = new Window(now);
        if (global.count.incrementAndGet() > GLOBAL_LIMIT) return false;
        if (!clients.containsKey(ip) && clients.size() >= 10_000) return false;
        Window client = clients.compute(ip, (key, current) -> current == null || current.expired(now) ? new Window(now) : current);
        if (client.count.incrementAndGet() > PER_IP_LIMIT) return false;
        // Opportunistically remove stale keys so the map remains bounded after clients disappear.
        if (clients.size() > 5_000 && now % 32 < 2) clients.entrySet().removeIf(entry -> entry.getValue().expired(now));
        return true;
    }

    private static final class Window {
        private final long startedAt;
        private final AtomicInteger count = new AtomicInteger();
        private Window(long startedAt) { this.startedAt = startedAt; }
        private boolean expired(long now) { return now - startedAt >= WINDOW_MS; }
    }
}
