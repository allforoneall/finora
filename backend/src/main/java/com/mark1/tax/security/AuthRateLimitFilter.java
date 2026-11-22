package com.mark1.tax.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.api.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Limits sign-in, sign-up and password reset requests per client IP, against password guessing and code flooding.
 * The limit is generous because mobile carriers put many users behind one IP; per-account limits do the rest.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String PATH_PREFIX = "/api/v1/auth/";
    private static final Duration PERIOD = Duration.ofMinutes(1);

    private final RateLimiter limiter;
    private final ObjectMapper json;
    private final int perMinute;

    public AuthRateLimitFilter(RateLimiter limiter, ObjectMapper json,
                               @Value("${mark1.security.auth-requests-per-minute:30}") int perMinute) {
        this.limiter = limiter;
        this.json = json;
        this.perMinute = perMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Duration wait = limiter.acquire("auth-ip:" + request.getRemoteAddr(), perMinute, PERIOD);
        if (wait.isZero()) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(Math.max(1, wait.toSeconds())));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ApiError("Too many attempts. Wait a minute and try again.", ApiError.RATE_LIMITED));
    }
}
