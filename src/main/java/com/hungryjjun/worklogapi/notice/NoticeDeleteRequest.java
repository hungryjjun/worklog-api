package com.hungryjjun.worklogapi.notice;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

// DELETE /api/notices?noticeSeqs=137,136 의 쿼리 파라미터. 쉼표로 이은 번호를 Spring이 List로 나눠 담는다.
// 숫자가 아니면 바인딩 실패로 고정 문구 400이 된다. "137,,136"처럼 빈 번호는 null로 담기므로 @NotNull로 막는다.
public record NoticeDeleteRequest(
		@NotEmpty(message = "삭제할 공지 번호는 필수입니다.")
		List<@NotNull(message = "삭제할 공지 번호는 필수입니다.") Long> noticeSeqs
) {}
