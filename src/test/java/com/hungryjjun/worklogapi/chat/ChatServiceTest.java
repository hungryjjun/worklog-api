package com.hungryjjun.worklogapi.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

import com.anthropic.models.messages.OutputConfig;
import com.hungryjjun.worklogapi.common.ExternalServiceException;

// Spring 없이 Service만 테스트한다. 실제 Claude 대신 가짜 ChatModel을 넣는다.
class ChatServiceTest {

	private static final String QUESTION = "올해 정보보안교육 어디서 했어?";
	private static final String FAILURE_MESSAGE = "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.";

	/**
	 * Claude를 대신하는 가짜 모델.
	 * ChatClient의 prompt().user().call() 체이닝은 결국 ChatModel.call(Prompt) 하나로 모이므로,
	 * 이 메서드만 바꿔 끼우면 네트워크 없이 Service를 테스트할 수 있다.
	 */
	private static class FakeChatModel implements ChatModel {

		private ChatResponse response;
		private RuntimeException error;
		private Prompt lastPrompt;

		@Override
		public ChatResponse call(Prompt prompt) {
			this.lastPrompt = prompt;
			if (error != null) {
				throw error;
			}
			return response;
		}

		// ChatClient는 모델의 기본 옵션 위에 호출별 옵션을 합친다. 운영(AnthropicChatModel)과 같은 타입을 돌려줘야
		// effort 같은 Anthropic 전용 옵션이 Prompt에 남는지 확인할 수 있다.
		@Override
		public ChatOptions getOptions() {
			return AnthropicChatOptions.builder().build();
		}
	}

	private FakeChatModel chatModel;
	private ChatService chatService;

	@BeforeEach
	void setUp() {
		chatModel = new FakeChatModel();
		// 운영에서는 Spring이 자동설정한 ChatClient.Builder를 넣어 주고, 테스트에서는 가짜 모델로 만든 Builder를 넣는다.
		chatService = new ChatService(ChatClient.builder(chatModel));
	}

	private static ChatResponse responseOf(String text) {
		return responseOf(text, "end_turn");
	}

	// finishReason에는 실제 Anthropic 응답의 stop_reason 문자열과 같은 값(end_turn, max_tokens ...)을 넣는다.
	private static ChatResponse responseOf(String text, String finishReason) {
		ChatGenerationMetadata metadata = ChatGenerationMetadata.builder().finishReason(finishReason).build();
		return new ChatResponse(List.of(new Generation(new AssistantMessage(text), metadata)));
	}

	@Test
	@DisplayName("S1 질문을 user 메시지로, 고정 지시문을 system 메시지로 보내고 모델의 답을 그대로 반환한다")
	void chat() {
		chatModel.response = responseOf("가짜 답변");

		String answer = chatService.chat(QUESTION);

		assertThat(answer).isEqualTo("가짜 답변");
		assertThat(chatModel.lastPrompt.getUserMessage().getText()).isEqualTo(QUESTION);
		assertThat(chatModel.lastPrompt.getSystemMessage().getText()).isEqualTo("한국어로 간결하게 답한다.");
	}

	@Test
	@DisplayName("S2 모델 호출이 예외로 실패하면 고정 문구의 ExternalServiceException으로 바꾸고 원인을 보관한다")
	void wrapFailure() {
		RuntimeException external = new RuntimeException("401 invalid x-api-key: authentication_error");
		chatModel.error = external;

		assertThatThrownBy(() -> chatService.chat(QUESTION))
				.isInstanceOf(ExternalServiceException.class)
				.hasMessage(FAILURE_MESSAGE)
				.hasCause(external);
	}

	@Test
	@DisplayName("S3 모델이 빈 답을 주면 ExternalServiceException을 던진다")
	void emptyAnswer() {
		chatModel.response = responseOf("");

		assertThatThrownBy(() -> chatService.chat(QUESTION))
				.isInstanceOf(ExternalServiceException.class)
				.hasMessage(FAILURE_MESSAGE);
	}

	@Test
	@DisplayName("S4 모델 응답에 결과가 없으면(content가 null) ExternalServiceException을 던진다")
	void noResult() {
		chatModel.response = new ChatResponse(List.of());

		assertThatThrownBy(() -> chatService.chat(QUESTION))
				.isInstanceOf(ExternalServiceException.class)
				.hasMessage(FAILURE_MESSAGE);
	}

	@Test
	@DisplayName("S5 thinking이 출력 상한을 다 써서 본문 없이 max_tokens로 끝나면 502로 바꾸고, 원인에 max_tokens를 남긴다")
	void emptyAnswerByMaxTokens() {
		chatModel.response = responseOf("", "max_tokens");

		assertThatThrownBy(() -> chatService.chat(QUESTION))
				.isInstanceOf(ExternalServiceException.class)
				.hasMessage(FAILURE_MESSAGE)
				// 응답 메시지는 고정 문구 그대로 두고, 공통 처리기가 log.error로 남기는 cause에서 원인을 알 수 있어야 한다.
				.cause()
				.hasMessageContaining("max_tokens");
	}

	@Test
	@DisplayName("S6 본문이 비고 종료 이유가 max_tokens가 아니면, 원인에 그 종료 이유를 남긴다")
	void emptyAnswerByOtherReason() {
		chatModel.response = responseOf("", "refusal");

		assertThatThrownBy(() -> chatService.chat(QUESTION))
				.isInstanceOf(ExternalServiceException.class)
				.hasMessage(FAILURE_MESSAGE)
				.cause()
				.hasMessageContaining("refusal");
	}

	@Test
	@DisplayName("S7 출력 상한 1024토큰, effort LOW로 요청한다 (thinking이 상한을 다 쓰지 않도록)")
	void requestOptions() {
		chatModel.response = responseOf("가짜 답변");

		chatService.chat(QUESTION);

		assertThat(chatModel.lastPrompt.getOptions()).isInstanceOf(AnthropicChatOptions.class);
		AnthropicChatOptions options = (AnthropicChatOptions) chatModel.lastPrompt.getOptions();
		assertThat(options.getMaxTokens()).isEqualTo(1024);
		assertThat(options.getOutputConfig()).isNotNull();
		assertThat(options.getOutputConfig().effort()).contains(OutputConfig.Effort.LOW);
	}
}
