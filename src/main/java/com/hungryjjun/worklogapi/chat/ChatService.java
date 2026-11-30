package com.hungryjjun.worklogapi.chat;

import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.stereotype.Service;

import com.anthropic.models.messages.OutputConfig;
import com.hungryjjun.worklogapi.common.ExternalServiceException;

@Service
public class ChatService {

	// 매 호출에 함께 보내는 지시문. 출력 상한 안에서 답이 잘리지 않도록 간결하게 답하게 한다.
	static final String SYSTEM_PROMPT = "한국어로 간결하게 답한다.";

	/*
	 * Haiku 5.5는 thinking을 지정하지 않으면 adaptive thinking이 켜지고, thinking 토큰도 출력 상한에 포함된다.
	 * #9 AI 공지 검색에서 thinking이 상한을 다 써서 본문 없이 끝나는 장애가 있었다(2026-11-23). 채팅도 같은 위험이 있다.
	 * effort를 LOW로 낮춰 thinking을 줄이고, 그래도 생각할 때를 대비해 상한에 여유를 둔다.
	 */
	static final int MAX_OUTPUT_TOKENS = 1024;
	static final OutputConfig.Effort EFFORT = OutputConfig.Effort.LOW;

	static final String FAILURE_MESSAGE = "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.";

	// Anthropic 응답의 stop_reason 값. Spring AI가 finish reason에 그대로 넣는다.
	private static final String MAX_TOKENS_REASON = "max_tokens";

	private final ChatClient chatClient;

	// ChatClient.Builder는 Spring AI 자동설정이 application.properties의 모델·키 설정을 담아 만들어 준다.
	public ChatService(ChatClient.Builder chatClientBuilder) {
		this.chatClient = chatClientBuilder
				.defaultSystem(SYSTEM_PROMPT)
				.build();
	}

	/*
	 * content()는 본문만 돌려주므로 본문이 비었을 때 이유를 알 수 없다.
	 * 그래서 응답(ChatResponse)을 그대로 받아 종료 이유(finish reason)를 함께 확인한다.
	 * 실패 원인은 cause에 담고, 공통 처리기(GlobalExceptionHandler)가 log.error로 남긴다. 사용자 응답은 고정 문구다.
	 */
	public String chat(String message) {
		ChatResponse response;
		try {
			response = chatClient.prompt()
					.user(message)
					.options(AnthropicChatOptions.builder()
							.maxTokens(MAX_OUTPUT_TOKENS)
							.effort(EFFORT))
					.call()
					.chatResponse();
		} catch (RuntimeException e) {
			// 키 오류, 시간 초과, 크레딧 소진 등. Spring AI·Anthropic SDK의 예외 종류가 다양하므로 외부 호출 경계에서 모두 감싼다.
			throw new ExternalServiceException(FAILURE_MESSAGE, e);
		}

		Generation result = (response == null) ? null : response.getResult();
		String answer = (result == null) ? null : result.getOutput().getText();
		String finishReason = (result == null) ? null : result.getMetadata().getFinishReason();

		if (answer == null || answer.isBlank()) {
			String reason = MAX_TOKENS_REASON.equals(finishReason)
					? "AI 응답이 출력 상한(max_tokens=" + MAX_OUTPUT_TOKENS + ")에 걸려 본문이 비었습니다."
					: "AI 응답 본문이 비어 있습니다. finishReason=" + finishReason;
			throw new ExternalServiceException(FAILURE_MESSAGE, new IllegalStateException(reason));
		}
		return answer;
	}
}
