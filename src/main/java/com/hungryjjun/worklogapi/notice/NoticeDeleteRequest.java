package com.hungryjjun.worklogapi.notice;

import java.util.List;

// DELETE /api/notices?noticeSeqs=137,136 의 쿼리 파라미터. 쉼표로 이은 번호를 Spring이 List로 나눠 담는다.
// TODO(#12) 껍데기: 입력값 검증이 아직 없다.
public record NoticeDeleteRequest(
		List<Long> noticeSeqs
) {}
