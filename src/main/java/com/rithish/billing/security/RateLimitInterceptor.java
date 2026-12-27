package com.rithish.billing.security;

import com.rithish.billing.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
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
    String path = request.getRequestURI();
    String method = request.getMethod();

    boolean isSetupRoute = ("POST".equals(method) && (path.equals("/api/v1/customers") || path.equals("/api/v1/plans")));

    String rateLimitKey;
    if (isSetupRoute) {
      String adminKey = request.getHeader("X-Admin-Key");
      if (adminKey != null && !adminKey.isBlank()) {
        rateLimitKey = "ratelimit:admin:" + sha256(adminKey) + ":" + path;
      } else {
        String remoteAddr = request.getRemoteAddr();
        rateLimitKey = "ratelimit:admin:ip:" + (remoteAddr != null ? remoteAddr : "unknown") + ":" + path;
      }
    } else {
      String apiKey = request.getHeader("X-API-Key");
      if (apiKey == null || apiKey.isBlank()) {
        return true;
      }
      rateLimitKey = "ratelimit:" + apiKey;
    }

    long now = System.currentTimeMillis();
    long windowStart = now - (WINDOW_SECONDS * 1000);

    redisTemplate.opsForZSet().removeRangeByScore(rateLimitKey, 0, windowStart);
    Long count = redisTemplate.opsForZSet().zCard(rateLimitKey);

    if (count != null && count >= LIMIT) {
      throw new RateLimitExceededException(WINDOW_SECONDS);
    }

    String member = now + ":" + UUID.randomUUID();
    redisTemplate.opsForZSet().add(rateLimitKey, member, now);
    redisTemplate.expire(rateLimitKey, WINDOW_SECONDS, TimeUnit.SECONDS);

    return true;
  }

  private String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("SHA-256 unavailable", e);
    }
  }
}