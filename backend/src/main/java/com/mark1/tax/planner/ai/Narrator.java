package com.mark1.tax.planner.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Optionally rewords a computed answer through an OpenAI-compatible model. The model only rephrases: if its text
 * contains any number that wasn't in the computed facts, the original wording is used instead.
 * Off unless {@code mark1.ai.api-key} is set.
 */
@Component
public class Narrator {

    public record Narration(String text, boolean byModel) {
    }

    private static final Logger log = LoggerFactory.getLogger(Narrator.class);
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");
    private static final String SYSTEM = "You rewrite a financial planning result for an Indian retail user in plain, friendly "
            + "English, in at most 120 words. Use only the facts given. Do not add, change or round any number, rate, date or "
            + "rupee amount. Do not recommend specific schemes or promise returns. Keep any warning.";

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public Narrator(@Value("${mark1.ai.base-url:https://api.openai.com/v1}") String baseUrl,
                    @Value("${mark1.ai.api-key:}") String apiKey,
                    @Value("${mark1.ai.model:gpt-4o-mini}") String model,
                    ObjectMapper json) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.json = json;
    }

    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    public Narration narrate(String question, String facts) {
        if (!enabled()) {
            return new Narration(facts, false);
        }
        try {
            String body = json.writeValueAsString(Map.of(
                    "model", model,
                    "temperature", 0.2,
                    "messages", List.of(
                            Map.of("role", "system", "content", SYSTEM),
                            Map.of("role", "user", "content", "Question: " + question + "\n\nFacts:\n" + facts))));
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Narrator model returned {}", response.statusCode());
                return new Narration(facts, false);
            }
            JsonNode content = json.readTree(response.body()).path("choices").path(0).path("message").path("content");
            String text = content.asText("").trim();
            if (text.isEmpty() || !numbersMatch(facts, text)) {
                return new Narration(facts, false);
            }
            return new Narration(text, true);
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Narrator failed: {}", exception.getMessage());
            return new Narration(facts, false);
        }
    }

    /** Every number in {@code text} also appears in {@code facts}. */
    static boolean numbersMatch(String facts, String text) {
        Set<String> allowed = numbers(facts);
        return allowed.containsAll(numbers(text));
    }

    private static Set<String> numbers(String text) {
        Set<String> out = new HashSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            out.add(m.group().replace(",", ""));
        }
        return out;
    }
}
