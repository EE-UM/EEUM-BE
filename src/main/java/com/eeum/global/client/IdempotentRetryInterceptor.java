package com.eeum.global.client;

import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * 멱등한 GET 요청이 I/O 오류(읽기 타임아웃 등)로 실패하면 정해진 횟수만큼 다시 보낸다.
 * 체인의 맨 앞에 등록해 재시도도 아웃바운드 rate limit 토큰을 소모하게 한다.
 */
@Slf4j
public class IdempotentRetryInterceptor implements ClientHttpRequestInterceptor {

  private final int maxRetries;

  public IdempotentRetryInterceptor(int maxRetries) {
    this.maxRetries = maxRetries;
  }

  @Override
  public ClientHttpResponse intercept(HttpRequest request, byte[] body,
      ClientHttpRequestExecution execution) throws IOException {
    if (!HttpMethod.GET.equals(request.getMethod())) {
      return execution.execute(request, body);
    }

    int retries = 0;
    while (true) {
      try {
        return execution.execute(request, body);
      } catch (IOException e) {
        if (retries >= maxRetries || Thread.currentThread().isInterrupted()) {
          throw e;
        }
        retries++;
        log.warn("[IdempotentRetry] {} {} 실패, 재시도 {}/{} cause={}",
            request.getMethod(), request.getURI().getPath(), retries, maxRetries, e.toString());
      }
    }
  }
}
