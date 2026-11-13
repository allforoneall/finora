package com.mark1.tax.pincode;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PincodeController {

    private final PincodeService pincodes;

    public PincodeController(PincodeService pincodes) {
        this.pincodes = pincodes;
    }

    @GetMapping("/api/v1/pincodes/{pin}")
    public PincodeService.Pincode lookup(@PathVariable String pin) {
        return pincodes.require(pin);
    }
}
