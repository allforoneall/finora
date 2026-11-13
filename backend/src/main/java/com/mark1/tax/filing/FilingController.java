package com.mark1.tax.filing;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.engine.ReturnFacts;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/years/{year}")
public class FilingController {

    private final FilingService filing;

    public FilingController(FilingService filing) {
        this.filing = filing;
    }

    @GetMapping("/itr-form")
    public ItrAdvisor.Suggestion itrForm(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return filing.itrForm(CurrentUser.id(jwt), year);
    }

    @PutMapping("/return-facts")
    public ItrAdvisor.Suggestion returnFacts(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                             @RequestBody ReturnFacts facts) {
        return filing.saveReturnFacts(CurrentUser.id(jwt), year, facts);
    }

    @PostMapping("/arrears-relief")
    public ArrearsRelief.Result arrearsRelief(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                              @Valid @RequestBody ArrearsRelief.Request request) {
        return filing.arrearsRelief(CurrentUser.id(jwt), year, request);
    }
}
