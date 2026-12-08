package com.hungryjjun.worklogapi.auth;

// TODO(#13) 껍데기: 검증 어노테이션은 구현 단계에서 붙인다.
public record LoginRequest(
		String empNo,
		String password
) {
}
