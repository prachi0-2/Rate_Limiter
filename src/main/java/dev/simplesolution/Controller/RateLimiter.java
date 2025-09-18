//package dev.simplesolution.Controller;
//
//import org.springframework.data.redis.core.RedisTemplate;
//import org.springframework.data.redis.core.script.DefaultRedisScript;
//import org.springframework.stereotype.Component;
//
//import java.time.Instant;
//import java.util.Collections;
//import java.util.List;
//
//@Component
//public class RateLimiter {
//
//    private final RedisTemplate<String, String> redisTemplate;
//
//    private static final int MAX_TOKENS = 2;
//    private static final double REFILL_RATE = 0.1; // tokens/sec
//    private static final int REQUESTED_TOKENS = 1;
//
//    private final DefaultRedisScript<Long> script;
//
//    public RateLimiter(RedisTemplate<String, String> redisTemplate) {
//        this.redisTemplate = redisTemplate;
//
//        String lua = ""
//                + "local max_tokens = tonumber(ARGV[1]) "
//                + "local refill_rate = tonumber(ARGV[2]) "
//                + "local now = tonumber(ARGV[3]) "
//                + "local requested_tokens = tonumber(ARGV[4]) "
//                + "local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'last_refill') "
//                + "local tokens = tonumber(bucket[1]) "
//                + "local last_refill = tonumber(bucket[2]) "
//                + "if tokens == nil then tokens = max_tokens end "
//                + "if last_refill == nil then last_refill = now end "
//                + "local delta = math.max(0, now - last_refill) "
//                + "tokens = math.min(max_tokens, tokens + delta * refill_rate) "
//                + "local allowed = tokens >= requested_tokens "
//                + "if allowed then tokens = tokens - requested_tokens end "
//                + "redis.call('HMSET', KEYS[1], 'tokens', tokens, 'last_refill', now) "
//                + "return allowed and 1 or 0";
//
//        script = new DefaultRedisScript<>();
//        script.setScriptText(lua);
//        script.setResultType(Long.class);
//    }
//
//    public boolean isAllowed(String userId) {
//        String key = "bucket:" + userId;
//        long now = Instant.now().getEpochSecond();
//
//        List<String> args = List.of(
//                String.valueOf(MAX_TOKENS),
//                String.valueOf(REFILL_RATE),
//                String.valueOf(now),
//                String.valueOf(REQUESTED_TOKENS)
//        );
//
//        Long result = redisTemplate.execute(script, Collections.singletonList(key), args.toArray());
//        return result != null && result == 1;
//    }
//}


package dev.simplesolution.Controller;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

@Component
public class RateLimiter {

    private final RedisTemplate<String, String> redisTemplate;

    private static final int MAX_TOKENS = 2;
    private static final double REFILL_RATE = 1.0 / 20.0; // 1 token every 20 seconds
    private static final int REQUESTED_TOKENS = 1;

    private final DefaultRedisScript<List> script;

    public RateLimiter(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;

        // Lua script with retry-after calculation
        String lua = ""
                + "local max_tokens = tonumber(ARGV[1]) "
                + "local refill_rate = tonumber(ARGV[2]) "
                + "local now = tonumber(ARGV[3]) "
                + "local requested_tokens = tonumber(ARGV[4]) "
                + "local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'last_refill') "
                + "local tokens = tonumber(bucket[1]) "
                + "local last_refill = tonumber(bucket[2]) "
                + "if tokens == nil then tokens = max_tokens end "
                + "if last_refill == nil then last_refill = now end "
                + "local delta = math.max(0, now - last_refill) "
                + "tokens = math.min(max_tokens, tokens + delta * refill_rate) "
                + "local allowed = tokens >= requested_tokens "
                + "local retry_after = 0 "
                + "if allowed then "
                + "  tokens = tokens - requested_tokens "
                + "else "
                + "  local needed = requested_tokens - tokens "
                + "  retry_after = math.ceil(needed / refill_rate) "
                + "end "
                + "redis.call('HMSET', KEYS[1], 'tokens', tokens, 'last_refill', now) "
                + "if allowed then "
                + "  return {1, tokens} "
                + "else "
                + "  return {0, retry_after} "
                + "end";

        script = new DefaultRedisScript<>();
        script.setScriptText(lua);
        script.setResultType(List.class);
    }

    public RateLimiterResponse isAllowed(String userId) {
        String key = "bucket:" + userId;
        long now = Instant.now().getEpochSecond();

        List<String> args = List.of(
                String.valueOf(MAX_TOKENS),
                String.valueOf(REFILL_RATE),
                String.valueOf(now),
                String.valueOf(REQUESTED_TOKENS)
        );

        List<?> result = redisTemplate.execute(script, Collections.singletonList(key), args.toArray());
        if (result == null || result.size() < 2) {
            return new RateLimiterResponse(false, 0);
        }

        boolean allowed = Long.parseLong(result.get(0).toString()) == 1;
        long value = Long.parseLong(result.get(1).toString());

        return new RateLimiterResponse(allowed, value);
    }
}

