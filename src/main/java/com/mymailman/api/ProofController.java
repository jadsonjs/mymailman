package com.mymailman.api;

import com.mymailman.security.DeliveryProof;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/proofs")
public class ProofController {
    private final DeliveryProof proof;
    public ProofController(DeliveryProof proof) { this.proof = proof; }
    @GetMapping("/{token}")
    public ProofResult verify(@PathVariable String token) {
        boolean valid = proof.verify(token);
        return new ProofResult(valid, valid ? "Signed by Mymailman" : "Invalid proof");
    }
    public record ProofResult(boolean valid, String message) { }
}
