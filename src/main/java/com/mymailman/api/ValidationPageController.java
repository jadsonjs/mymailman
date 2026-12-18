package com.mymailman.api;

import com.mymailman.security.DeliveryProof;
import com.mymailman.security.ProofRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

/**
 * Manages the public validation page accessed by users to verify email authenticity.
 * This controller is public
 */
@Controller
public class ValidationPageController {

    private final DeliveryProof proof;
    private final ProofRateLimiter rateLimiter;

    public ValidationPageController(DeliveryProof proof, ProofRateLimiter rateLimiter) {
        this.proof = proof;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/validate")
    public String page(@RequestParam(required = false) String code, HttpServletRequest request, Model model) {
        // Se o usuário veio pelo link do e-mail (?code=...), valida automaticamente na hora
        if (code != null && !code.isBlank()) {
            evaluateCode(code, request, model);
        }
        return "validate";
    }

    @PostMapping("/validate")
    public String validate(@RequestParam(defaultValue = "") String code, HttpServletRequest request, Model model) {
        evaluateCode(code, request, model);
        return "validate";
    }

    private void evaluateCode(String rawCode, HttpServletRequest request, Model model) {
        String code = rawCode.length() > 160 ? "" : rawCode.trim();
        boolean allowed = rateLimiter.allow(request.getRemoteAddr());
        boolean valid = allowed && proof.verify(code);

        String message;
        if (!allowed) {
            message = "Too many verification attempts. Please wait a minute and try again.";
        } else if (valid) {
            message = "Authentic email: This message was genuinely issued and signed by MyMailMan.";
        } else {
            message = "Invalid or expired code: We could not verify the authenticity of this email.";
        }

        model.addAttribute("result", message);
        model.addAttribute("valid", allowed && valid);
        model.addAttribute("code", code);
    }
}

