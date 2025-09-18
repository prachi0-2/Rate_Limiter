package dev.simplesolution.Controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class
TestController {
    private final RateLimiter rateLimiter;

    public TestController(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/test")
    public ResponseEntity<String> testRateLimit(@RequestParam String userId) {
        RateLimiterResponse response = rateLimiter.isAllowed(userId);

        if (response.isAllowed()) {
            return ResponseEntity.ok(
                    "✅ Request allowed for user: " + userId +
                            " | Tokens left: " + response.getValue()
            );
        } else {
            return ResponseEntity.status(429) // HTTP 429 Too Many Requests
                    .header("Retry-After", String.valueOf(response.getValue())) // HTTP header
                    .body("⛔ Rate limit exceeded for user: " + userId +
                            " | Retry after: " + response.getValue() + " seconds");
        }
    }
}

//http://localhost:8080/test?userId=john
