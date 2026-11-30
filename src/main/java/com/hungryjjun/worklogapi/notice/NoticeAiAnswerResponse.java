package com.hungryjjun.worklogapi.notice;

import java.util.List;

/**
 * AI 공지 답변 응답.
 * - answer: 공지 본문을 근거로 만든 AI 답. 안내 문구로 끝났으면 null
 * - sources: AI에 보낸 공지(근거). 안내 문구로 끝났으면 빈 배열
 * - message: 안내 문구. 필요할 때만 값이 있다. (#9 AI 검색 문구 그대로)
 */
public record NoticeAiAnswerResponse(
		String answer,
		List<Source> sources,
		String message
) {

	public NoticeAiAnswerResponse {
		sources = (sources == null) ? List.of() : List.copyOf(sources);
	}

	public static NoticeAiAnswerResponse ofMessage(String message) {
		return new NoticeAiAnswerResponse(null, List.of(), message);
	}

	public record Source(
			Long noticeSeq,
			String title
	) {
	}
}
