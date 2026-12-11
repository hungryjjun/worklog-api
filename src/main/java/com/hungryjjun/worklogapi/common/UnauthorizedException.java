package com.hungryjjun.worklogapi.common;

/**
 * 인증 실패(로그인 실패 등). GlobalExceptionHandler가 401로 바꾼다.
 * 메시지는 사용자에게 그대로 보이므로, 실패 원인을 구분할 수 있는 내용을 넣지 않는다.
 */
public class UnauthorizedException extends RuntimeException {

	public UnauthorizedException(String message) {
		super(message);
	}
}
