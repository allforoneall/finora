package com.mark1.tax.formats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/form16")
public class AdminFormatController {

    private static final Logger audit = LoggerFactory.getLogger("mark1.audit");

    private final Form16Formats formats;

    public AdminFormatController(Form16Formats formats) {
        this.formats = formats;
    }

    /** Learned layouts with the captions each figure is read from. */
    @GetMapping("/formats")
    public List<Form16Formats.FormatView> formats(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : list Form 16 formats", jwt.getId());
        return formats.list();
    }

    /** How many uploads are in each case. */
    @GetMapping("/cases")
    public Map<String, Long> cases(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : count Form 16 cases", jwt.getId());
        return formats.countsByCase();
    }

    /** Runs the startup learning now, without a restart. */
    @PostMapping("/formats/learn")
    public Form16Formats.LearnReport learn(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : learn Form 16 formats", jwt.getId());
        return formats.learn();
    }
}
