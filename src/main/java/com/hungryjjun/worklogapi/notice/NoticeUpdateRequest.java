package com.hungryjjun.worklogapi.notice;

// TODO(#12) 껍데기: 입력값 검증이 아직 없다.
public record NoticeUpdateRequest(
		String title,
		String content
) {}
// 구분은 바꾸지 않으므로 받지 않는다. 수정자 사번도 받지 않고(보내도 무시된다) 세션의 로그인 사용자 사번을 쓴다.
