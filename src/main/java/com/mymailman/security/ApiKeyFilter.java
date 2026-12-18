package com.mymailman.security;

import com.mymailman.config.MailmanProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Only authenticated clients can enqueue email. The proof lookup endpoint stays public. */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    private final byte[] expected;

    public ApiKeyFilter(MailmanProperties p) {
        if (p.apiKey() == null || p.apiKey().length() < 32) throw new IllegalStateException("MAIL_API_KEY must contain at least 32 characters");
        expected = p.apiKey().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        byte[] actual = request.getHeader("X-API-Key") == null ? new byte[0] : request.getHeader("X-API-Key").getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) { response.sendError(401, "Invalid API key"); return; }
        chain.doFilter(request, response);
    }

    /** validate page should be access */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.equals("/validate") || path.startsWith("/validate/") || path.equals("/actuator/health");
    }
}
