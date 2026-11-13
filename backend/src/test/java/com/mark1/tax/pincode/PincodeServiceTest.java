package com.mark1.tax.pincode;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PincodeServiceTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://pin.test/pincode/");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PincodeService service = new PincodeService(builder);

    @Test
    void returnsMajorityDistrictAndStateAndCachesTheAnswer() {
        server.expect(once(), requestTo("http://pin.test/pincode/560068"))
                .andExpect(header(HttpHeaders.USER_AGENT, PincodeService.USER_AGENT))
                .andRespond(withSuccess("""
                [{"Status":"Success","PostOffice":[
                  {"Name":"Madivala","District":"Bangalore","State":"Karnataka"},
                  {"Name":"Begur","District":"Bangalore","State":"Karnataka"},
                  {"Name":"Begur","District":"Bengaluru Urban","State":"Karnataka"}
                ]}]""", MediaType.APPLICATION_JSON));

        PincodeService.Pincode first = service.require("560068");
        PincodeService.Pincode second = service.require("560068");

        assertThat(first.district()).isEqualTo("Bangalore");
        assertThat(first.state()).isEqualTo("Karnataka");
        assertThat(first.postOffices()).containsExactly("Begur", "Madivala");
        assertThat(second).isEqualTo(first);
        server.verify();
    }

    @Test
    void unknownPinIsNotFound() {
        server.expect(requestTo("http://pin.test/pincode/999999")).andRespond(withSuccess(
                "[{\"Status\":\"Error\",\"PostOffice\":null}]", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.require("999999")).isInstanceOf(PincodeService.PincodeNotFoundException.class);
    }

    @Test
    void rejectsMalformedPinWithoutCallingIndiaPost() {
        assertThatThrownBy(() -> service.require("05006")).isInstanceOf(PincodeService.InvalidPincodeException.class);
        assertThatThrownBy(() -> service.require("012345")).isInstanceOf(PincodeService.InvalidPincodeException.class);
        server.verify();
    }

    @Test
    void upstreamFailureIsReportedAsUnavailable() {
        server.expect(requestTo("http://pin.test/pincode/110001")).andRespond(withServerError());

        assertThatThrownBy(() -> service.require("110001")).isInstanceOf(PincodeService.PincodeUnavailableException.class);
    }
}
