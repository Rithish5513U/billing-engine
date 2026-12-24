package com.rithish.billing.security;

import com.rithish.billing.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitInterceptorTest {

  @Mock
  private StringRedisTemplate redisTemplate;

  @Mock
  private ZSetOperations<String, String> zSetOps;

  @Mock
  private HttpServletRequest request;

  @Mock
  private HttpServletResponse response;

  private RateLimitInterceptor interceptor;

  @BeforeEach
  void setUp() {
    interceptor = new RateLimitInterceptor(redisTemplate);
    lenient().when(redisTemplate.opsForZSet()).thenReturn(zSetOps);
  }

  @Test
  void shouldAllowRequestWhenUnderLimit() throws Exception {
    when(request.getHeader("X-API-Key")).thenReturn("api-key-1");
    when(zSetOps.zCard(anyString())).thenReturn(5L);
    when(zSetOps.add(anyString(), anyString(), anyDouble())).thenReturn(true);

    boolean result = interceptor.preHandle(request, response, null);

    assertThat(result).isTrue();
  }

  @Test
  void shouldThrowRateLimitExceededWhenAtLimit() throws Exception {
    when(request.getHeader("X-API-Key")).thenReturn("api-key-1");
    when(zSetOps.zCard(anyString())).thenReturn(20L);

    assertThatThrownBy(() -> interceptor.preHandle(request, response, null))
        .isInstanceOf(RateLimitExceededException.class)
        .satisfies(ex -> assertThat(((RateLimitExceededException) ex).getRetryAfterSeconds()).isEqualTo(60));
  }

  @Test
  void shouldAllowRequestWhenNoApiKeyHeader() throws Exception {
    when(request.getHeader("X-API-Key")).thenReturn(null);

    boolean result = interceptor.preHandle(request, response, null);

    assertThat(result).isTrue();
  }

  @Test
  void shouldCleanExpiredEntriesBeforeCheckingCount() throws Exception {
    when(request.getHeader("X-API-Key")).thenReturn("api-key-1");
    when(zSetOps.zCard(anyString())).thenReturn(10L);

    interceptor.preHandle(request, response, null);

    verify(zSetOps).removeRangeByScore(anyString(), eq(0D), anyDouble());
    verify(zSetOps).add(anyString(), anyString(), anyDouble());
  }
}
