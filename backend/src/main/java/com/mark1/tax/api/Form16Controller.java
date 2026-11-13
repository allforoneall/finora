package com.mark1.tax.api;

import com.mark1.tax.form16.ExtractedForm16;
import com.mark1.tax.form16.Form16ParseException;
import com.mark1.tax.form16.Form16Parser;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/form16")
public class Form16Controller {

    private final Form16Parser parser;

    public Form16Controller(Form16Parser parser) {
        this.parser = parser;
    }

    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ExtractedForm16 parse(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "password", required = false) String password
    ) {
        if (file == null || file.isEmpty()) {
            throw new Form16ParseException("Choose a Form 16 PDF.");
        }
        try {
            return parser.parse(file.getBytes(), password);
        } catch (IOException exception) {
            throw new Form16ParseException("The PDF could not be read.");
        }
    }
}
