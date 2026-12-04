package com.eeum.global.support.error.exception;

/**
 * 외부 API가 타임아웃 안에 응답하지 않았을 때(재시도 포함) 던진다.
 * 내부 버그(500)와 구분해 504로 응답하기 위한 전용 예외.
 */
public class ExternalApiTimeoutException extends RuntimeException {

  public ExternalApiTimeoutException(String message, Throwable cause) {
    super(message, cause);
  }
}
