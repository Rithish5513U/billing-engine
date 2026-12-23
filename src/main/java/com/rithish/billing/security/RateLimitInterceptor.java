package com.rithish.billing.security;

import com.rithish.billing.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

  private static final int LIMIT = 20;
  private static final long WINDOW_SECONDS = 60;

  private final StringRedisTemplate redisTemplate;

  public RateLimitInterceptor(StringRedisTemplate redisTemplate) {
    this.redisTemplate = redisTemplate;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    String apiKey = request.getHeader("X-API-Key");
    if (apiKey == null || apiKey.isBlank()) {
      return true;
    }

    String key = "ratelimit:" + apiKey;
    long now = System.currentTimeMillis();
    long windowStart = now - (WINDOW_SECONDS * 1000);

    redisTemplate.opsForZSet().removeRangeByScore(key, 0, windowStart);
    Long count = redisTemplate.opsForZSet().zCard(key);

    if (count != null && count >= LIMIT) {
      throw new RateLimitExceededException(WINDOW_SECONDS);
    }

    String member = now + ":" + UUID.randomUUID();
    redisTemplate.opsForZSet().add(key, member, now);
    redisTemplate.expire(key, WINDOW_SECONDS, TimeUnit.SECONDS);

    return true;
  }
}
