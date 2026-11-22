package com.mark1.tax.profile;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.form16.ExtractedForm16;
import com.mark1.tax.form16.Form16Layout;
import com.mark1.tax.form16.Form16ParseException;
import com.mark1.tax.form16.Form16Parser;
import com.mark1.tax.formats.Form16Formats;
import com.mark1.tax.training.TrainingStore;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/me/years/{year}")
public class ProfileController {

    private final ProfileService profiles;
    private final Form16Parser parser;
    private final TrainingStore training;
    private final Form16Formats formats;

    public ProfileController(ProfileService profiles, Form16Parser parser, TrainingStore training, Form16Formats formats) {
        this.profiles = profiles;
        this.parser = parser;
        this.training = training;
        this.formats = formats;
    }

    @GetMapping("/profile")
    public ProfileService.ProfileView get(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return profiles.get(CurrentUser.id(jwt), year);
    }

    @PutMapping("/profile")
    public ProfileService.ProfileView save(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                           @RequestBody TaxProfile profile) {
        Long userId = CurrentUser.id(jwt);
        ProfileService.ProfileView saved = profiles.saveManual(userId, year, profile);
        training.recordConfirmed(userId, saved.year(), saved.profile());
        return saved;
    }

    @PostMapping(value = "/form16", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Form16Upload uploadForm16(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                     @RequestPart("file") MultipartFile file,
                                     @RequestParam(value = "password", required = false) String password) {
        byte[] pdf;
        try {
            pdf = file.getBytes();
        } catch (IOException exception) {
            throw new Form16ParseException("The PDF could not be read.");
        }
        String text = parser.readText(pdf, password);
        ExtractedForm16 form = parser.parseText(text);
        String formYear = form.financialYear().value();
        if (formYear != null && !formYear.equals(year)) {
            throw new Form16ParseException("This Form 16 is for " + formYear + ", not " + year + ".");
        }
        Long userId = CurrentUser.id(jwt);
        String layout = Form16Layout.fingerprint(text);
        ProfileService.ProfileView saved = profiles.saveFromForm16(userId, year, form.suggestedProfile(),
                form.salarySection17_1().value() != null, form.maskedPan(), form.employerName().value(), layout);
        formats.record(userId, year, form);
        boolean stored = training.storeIfConsented(userId, year, pdf, password, form, layout).isPresent();
        return new Form16Upload(form, saved, stored);
    }

    public record Form16Upload(ExtractedForm16 extracted, ProfileService.ProfileView saved, boolean storedForTraining) {
    }
}
