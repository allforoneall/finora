package com.mark1.tax.allowance;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.engine.Allowances;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/years/{year}/allowances")
public class AllowanceController {

    private final AllowanceService allowances;

    public AllowanceController(AllowanceService allowances) {
        this.allowances = allowances;
    }

    @GetMapping
    public AllowanceService.Report get(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return allowances.report(CurrentUser.id(jwt), year);
    }

    @PutMapping
    public AllowanceService.Report save(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                        @RequestBody Allowances body) {
        return allowances.save(CurrentUser.id(jwt), year, body);
    }
}
