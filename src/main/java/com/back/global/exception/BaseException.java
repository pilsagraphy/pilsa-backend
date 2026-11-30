package com.back.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BaseException extends RuntimeException {
  private final HttpStatus status;
  // message 옆에 함께 내려줄 필드 (없으면 null) — 예: 게시판 403 의 redirectBoardId
  private final java.util.Map<String, Object> details;

  public BaseException(String message, HttpStatus status) {
    this(message, status, null);
  }

  public BaseException(String message, HttpStatus status, java.util.Map<String, Object> details) {
    super(message);
    this.status = status;
    this.details = details;
  }
}
