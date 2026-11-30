package com.hungryjjun.worklogapi.notice;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * 질문 → #9 AI 검색(조건 추출 → 공지 검색) → 최신 3건 본문 → AI가 본문을 근거로 답한다.
 * TODO(#11): 빈 껍데기. 테스트를 먼저 만든 뒤 구현한다.
 */
@Service
public class NoticeAiAnswerService {

	private final ChatClient chatClient;
	private final NoticeAiSearchService noticeAiSearchService;
	private final NoticeMapper noticeMapper;

	public NoticeAiAnswerService(ChatClient.Builder chatClientBuilder, NoticeAiSearchService noticeAiSearchService,
			NoticeMapper noticeMapper) {
		this.chatClient = chatClientBuilder.build();
		this.noticeAiSearchService = noticeAiSearchService;
		this.noticeMapper = noticeMapper;
	}

	public NoticeAiAnswerResponse answer(String question) {
		throw new UnsupportedOperationException("#11 구현 전");
	}
}
