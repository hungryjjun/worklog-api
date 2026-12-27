package com.hungryjjun.worklogapi.notice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 제목·내용의 검증 규칙과 문구는 등록(NoticeCreateRequest)과 같다.
public record NoticeUpdateRequest(
		@NotBlank(message = "제목은 필수입니다.")
		@Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
		String title,

		@NotBlank(message = "내용은 필수입니다.")
		String content
) {}
// 구분은 바꾸지 않으므로 받지 않는다. 수정자 사번도 받지 않고(보내도 무시된다) 세션의 로그인 사용자 사번을 쓴다.
