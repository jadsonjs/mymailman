package com.mymailman.api;

import com.mymailman.security.DeliveryProof;
import com.mymailman.security.ProofRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class ValidationPageController {

    private final DeliveryProof proof;
    private final ProofRateLimiter rateLimiter;

    public ValidationPageController(DeliveryProof proof, ProofRateLimiter rateLimiter) {
        this.proof = proof; this.rateLimiter = rateLimiter;
    }

    @GetMapping("/validate")
    public String page() { return "validate"; }

    @PostMapping("/validate")
    public String validate(@RequestParam(defaultValue = "") String code, HttpServletRequest request, Model model) {
        if (code.length() > 160) code = "";
        boolean allowed = rateLimiter.allow(request.getRemoteAddr());
        boolean valid = allowed && proof.verify(code.trim());
        model.addAttribute("result", allowed ? (valid ? "SUCCESS: email is valid" : "FAIL: email not valid") : "FAIL: too many requests. Try again in a minute.");
        model.addAttribute("valid", allowed && valid);
        model.addAttribute("code", code);
        return "validate";
    }

}
