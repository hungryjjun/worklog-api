package com.hungryjjun.worklogapi.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
		@NotBlank(message = "사번을 입력해 주세요.")
		@Size(max = 20, message = "사번은 20자 이하로 입력해 주세요.")
		String empNo,

		// 길이 상한은 매우 긴 입력을 막기 위한 것이다. BCrypt는 72바이트까지만 비교한다(decisions.md "로그인" 참고).
		@NotBlank(message = "비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "비밀번호는 100자 이하로 입력해 주세요.")
		String password
) {
}
