package com.mark1.tax.privacy;

import com.mark1.tax.account.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ConsentController {

    private final ConsentService consents;

    public ConsentController(ConsentService consents) {
        this.consents = consents;
    }

    @GetMapping("/api/v1/me/consents")
    public List<ConsentService.ConsentView> list(@AuthenticationPrincipal Jwt jwt) {
        return consents.list(CurrentUser.id(jwt));
    }

    @PutMapping("/api/v1/me/consents/{purpose}")
    public ConsentService.ConsentView set(@AuthenticationPrincipal Jwt jwt, @PathVariable ConsentPurpose purpose,
                                          @Valid @RequestBody Choice choice) {
        return consents.set(CurrentUser.id(jwt), purpose, choice.granted());
    }

    public record Choice(@NotNull Boolean granted) {
    }
}
