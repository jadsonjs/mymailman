package com.mymailman.api;

import com.mymailman.security.DeliveryProof;
import com.mymailman.security.ProofRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1/proofs")
public class ProofController {

    private final DeliveryProof proof;
    private final ProofRateLimiter rateLimiter;
    public ProofController(DeliveryProof proof, ProofRateLimiter rateLimiter) {
        this.proof = proof;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/{token}")
    public ProofResult verify(@PathVariable String token, HttpServletRequest request) {
        if (!rateLimiter.allow(request.getRemoteAddr()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many proof checks");
        boolean valid = proof.verify(token);
        return new ProofResult(valid, valid ? "Signed by Mymailman" : "Invalid proof");
    }

    public record ProofResult(boolean valid, String message) { }
}
