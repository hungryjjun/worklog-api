package com.hungryjjun.worklogapi.notice;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

// #9 AI 검색 컨트롤러와 그 테스트를 건드리지 않도록 AI 답변은 컨트롤러를 따로 둔다. URL은 같은 /api/notices 아래다.
@RestController
@RequestMapping("/api/notices")
public class NoticeAiAnswerController {

	private final NoticeAiAnswerService noticeAiAnswerService;

	public NoticeAiAnswerController(NoticeAiAnswerService noticeAiAnswerService) {
		this.noticeAiAnswerService = noticeAiAnswerService;
	}

	@PostMapping("/ai-answer")
	public NoticeAiAnswerResponse answer(@Valid @RequestBody NoticeAiAnswerRequest request) {
		return noticeAiAnswerService.answer(request.question());
	}
}
