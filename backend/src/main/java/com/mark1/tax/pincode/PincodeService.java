package com.mark1.tax.pincode;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Looks up the district and state of an Indian PIN code from India Post's public directory.
 * Only the PIN is sent. Results are cached because a PIN's district and state almost never change.
 */
@Service
public class PincodeService {

    private static final Pattern PIN = Pattern.compile("[1-9]\\d{5}");
    private static final int CACHE_SIZE = 20_000;
    static final String USER_AGENT = "Finora/1.0 (PIN code lookup)";

    private final RestClient http;
    private final Map<String, Optional<Pincode>> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Optional<Pincode>> eldest) {
                    return size() > CACHE_SIZE;
                }
            });

    @Autowired
    public PincodeService(RestClient.Builder builder,
                          @Value("${mark1.pincode.url:https://api.postalpincode.in/pincode/}") String url,
                          @Value("${mark1.pincode.timeout:5s}") Duration timeout) {
        this(builder.baseUrl(url).requestFactory(timeouts(timeout)));
    }

    /** India Post's server resets connections that carry Java's default User-Agent ("Java/21"). */
    PincodeService(RestClient.Builder builder) {
        this.http = builder
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    private static SimpleClientHttpRequestFactory timeouts(Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return factory;
    }

    public Pincode require(String pin) {
        return lookup(pin).orElseThrow(() -> new PincodeNotFoundException(pin));
    }

    public Optional<Pincode> lookup(String pin) {
        if (pin == null || !PIN.matcher(pin).matches()) {
            throw new InvalidPincodeException();
        }
        Optional<Pincode> cached = cache.get(pin);
        if (cached != null) {
            return cached;
        }
        Optional<Pincode> found = fetch(pin);
        cache.put(pin, found);
        return found;
    }

    private Optional<Pincode> fetch(String pin) {
        Reply[] replies;
        try {
            replies = http.get().uri("{pin}", pin).retrieve().body(Reply[].class);
        } catch (RestClientException exception) {
            throw new PincodeUnavailableException(exception);
        }
        if (replies == null || replies.length == 0 || replies[0].postOffices() == null || replies[0].postOffices().isEmpty()) {
            return Optional.empty();
        }
        List<PostOffice> offices = replies[0].postOffices();
        String district = mostCommon(offices, PostOffice::district);
        String state = mostCommon(offices, PostOffice::state);
        if (district == null || state == null) {
            return Optional.empty();
        }
        List<String> names = offices.stream().map(PostOffice::name).filter(Objects::nonNull).distinct().sorted().toList();
        return Optional.of(new Pincode(pin, district, state, names));
    }

    /** A PIN can span post offices that list slightly different districts; the majority wins. */
    private static String mostCommon(List<PostOffice> offices, Function<PostOffice, String> field) {
        return offices.stream()
                .map(field)
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(String::trim, LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue(Comparator.naturalOrder()))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    public record Pincode(String pincode, String district, String state, List<String> postOffices) {
    }

    record Reply(@JsonProperty("Status") String status, @JsonProperty("PostOffice") List<PostOffice> postOffices) {
    }

    record PostOffice(@JsonProperty("Name") String name, @JsonProperty("District") String district,
                      @JsonProperty("State") String state) {
    }

    public static class InvalidPincodeException extends RuntimeException {
        public InvalidPincodeException() {
            super("A PIN code has 6 digits and does not start with 0.");
        }
    }

    public static class PincodeNotFoundException extends RuntimeException {
        public PincodeNotFoundException(String pin) {
            super("PIN code " + pin + " was not found. Enter the city and state yourself.");
        }
    }

    public static class PincodeUnavailableException extends RuntimeException {
        public PincodeUnavailableException(Throwable cause) {
            super("PIN code lookup is unavailable right now. Enter the city and state yourself.", cause);
        }
    }
}
