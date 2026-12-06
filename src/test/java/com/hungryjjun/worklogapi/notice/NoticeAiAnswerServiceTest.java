package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
import com.hungryjjun.worklogapi.common.PageResponse;

// Spring 없이 Service만 테스트한다. #9 AI 검색과 Mapper는 mock, 답변용 AI는 가짜 ChatModel이다.
class NoticeAiAnswerServiceTest {

	private static final String QUESTION = "올해 정보보안교육 장소";
	private static final String FAILURE_MESSAGE = "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.";
	private static final String NO_CONDITION_MESSAGE = "검색 조건을 찾지 못했습니다.";
	private static final String NO_RESULT_MESSAGE = "일치하는 검색결과가 없습니다.";

	private static final NoticeAiSearchResponse.Condition CONDITION = new NoticeAiSearchResponse.Condition(
			"정보보안", "ALL", null, "THIS_YEAR", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

	// ChatServiceTest, NoticeAiSearchServiceTest와 같은 방식의 가짜 모델.
	private static class FakeChatModel implements ChatModel {

		private String text = "대회의실";
		// 실제 Anthropic 응답의 stop_reason 문자열과 같은 값(end_turn, max_tokens ...)을 넣는다.
		private String finishReason = "end_turn";
		private Prompt lastPrompt;

		@Override
		public ChatResponse call(Prompt prompt) {
			this.lastPrompt = prompt;
			ChatGenerationMetadata metadata = ChatGenerationMetadata.builder().finishReason(finishReason).build();
			return new ChatResponse(List.of(new Generation(new AssistantMessage(text), metadata)));
		}

		// 운영(AnthropicChatModel)과 같은 타입을 돌려줘야 effort 같은 Anthropic 전용 옵션이 Prompt에 남는지 확인할 수 있다.
		@Override
		public ChatOptions getOptions() {
			return AnthropicChatOptions.builder().build();
		}
	}

	private FakeChatModel chatModel;
	private NoticeAiSearchService noticeAiSearchService;
	private NoticeMapper noticeMapper;
	private NoticeAiAnswerService service;

	@BeforeEach
	void setUp() {
		chatModel = new FakeChatModel();
		noticeAiSearchService = mock(NoticeAiSearchService.class);
		noticeMapper = mock(NoticeMapper.class);
		service = new NoticeAiAnswerService(ChatClient.builder(chatModel), noticeAiSearchService, noticeMapper);
	}

	/**
	 * #9 검색 결과가 count건 나오도록 한다. 번호는 최신순(내림차순)으로 100, 99, 98 ...
	 * 각 공지의 본문은 selectNotice로 조회되며, 제목은 "제목-번호", 본문은 "본문-번호"다.
	 */
	private void searchReturns(int count) {
		searchReturns(count, CONDITION);
	}

	// 검색에 쓴 조건을 바꿔 가며 확인할 때 쓴다.
	private void searchReturns(int count, NoticeAiSearchResponse.Condition condition) {
		List<NoticeSummary> items = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			long seq = 100 - i;
			items.add(new NoticeSummary(seq, "GENERAL", "제목-" + seq, 0, "E001", LocalDateTime.of(2026, 6, 15, 9, 0)));
			given(noticeMapper.selectNotice(seq)).willReturn(notice(seq, "제목-" + seq, "본문-" + seq));
		}
		given(noticeAiSearchService.search(QUESTION))
				.willReturn(new NoticeAiSearchResponse(condition, PageResponse.of(items, count, 1, 20), null));
	}

	private static Notice notice(long seq, String title, String content) {
		Notice notice = new Notice();
		notice.setNoticeSeq(seq);
		notice.setCategory("GENERAL");
		notice.setTitle(title);
		notice.setContent(content);
		notice.setViewCnt(0);
		notice.setCreateEmpNo("E001");
		notice.setCreateAt(LocalDateTime.of(2026, 6, 15, 9, 0));
		return notice;
	}

	private String sentUserText() {
		assertThat(chatModel.lastPrompt).as("답변용 AI가 호출되어야 한다").isNotNull();
		return chatModel.lastPrompt.getUserMessage().getText();
	}

	@Nested
	@DisplayName("답변용 AI를 부르지 않는 경우")
	class NoAnswerCall {

		@Test
		@DisplayName("B1 #9가 조건을 못 뽑으면 #9 문구를 그대로 돌려주고, 본문 조회와 답변용 AI 호출을 하지 않는다")
		void noCondition() {
			given(noticeAiSearchService.search(QUESTION))
					.willReturn(new NoticeAiSearchResponse(null, null, NO_CONDITION_MESSAGE));

			NoticeAiAnswerResponse response = service.answer(QUESTION);

			assertThat(response.answer()).isNull();
			assertThat(response.sources()).isEmpty();
			assertThat(response.message()).isEqualTo(NO_CONDITION_MESSAGE);
			assertThat(chatModel.lastPrompt).isNull();
			verifyNoInteractions(noticeMapper);
		}

		@Test
		@DisplayName("B2 검색 결과가 0건이면 #9 문구를 그대로 돌려주고, 답변용 AI를 호출하지 않는다")
		void noResult() {
			given(noticeAiSearchService.search(QUESTION))
					.willReturn(new NoticeAiSearchResponse(CONDITION, PageResponse.of(List.of(), 0, 1, 20),
							NO_RESULT_MESSAGE));

			NoticeAiAnswerResponse response = service.answer(QUESTION);

			assertThat(response.answer()).isNull();
			assertThat(response.sources()).isEmpty();
			assertThat(response.message()).isEqualTo(NO_RESULT_MESSAGE);
			assertThat(chatModel.lastPrompt).isNull();
			verifyNoInteractions(noticeMapper);
		}
	}

	@Nested
	@DisplayName("AI에 보내는 내용")
	class SentToAi {

		@Test
		@DisplayName("B3 결과가 5건이어도 최신순 상위 3건만 본문을 조회해 AI에 보낸다")
		void topThree() {
			searchReturns(5);

			service.answer(QUESTION);

			String userText = sentUserText();
			assertThat(userText).contains("제목-100", "제목-99", "제목-98", "본문-100", "본문-99", "본문-98");
			assertThat(userText).doesNotContain("제목-97", "제목-96", "본문-97", "본문-96");
			assertThat(userText).contains(QUESTION);
			verify(noticeMapper, never()).selectNotice(97L);
			verify(noticeMapper, never()).selectNotice(96L);
		}

		@Test
		@DisplayName("B4 2000자를 넘는 본문은 2000자까지만 잘라서 보낸다")
		void truncateContent() {
			searchReturns(1);
			given(noticeMapper.selectNotice(100L))
					.willReturn(notice(100L, "제목-100", "가".repeat(2000) + "★".repeat(500)));

			service.answer(QUESTION);

			// 2001번째 글자부터(★)는 AI에 가지 않는다. ★는 지시문·질문에 쓰지 않는 글자라 잘렸는지만 본다.
			String userText = sentUserText();
			assertThat(userText).contains("가".repeat(2000));
			assertThat(userText).doesNotContain("★");
		}

		@Test
		@DisplayName("B5 지시문에 '공지 내용만 근거'로 답하고, 답이 없으면 '공지에서 찾을 수 없습니다.'라고 답하라는 규칙이 있다")
		void systemPrompt() {
			searchReturns(1);

			service.answer(QUESTION);

			String systemText = chatModel.lastPrompt.getSystemMessage().getText();
			assertThat(systemText).contains("공지 내용만 근거", "공지에서 찾을 수 없습니다.", "한국어");
		}

		@Test
		@DisplayName("B10 검색에 쓴 조건(기간, 구분)과 '이 조건으로 이미 찾은 공지'라는 문장을 공지보다 먼저 보낸다")
		void searchConditionInUserMessage() {
			// 사례(#11): "올해 정보보안 교육 장소"에서 답변용 AI가 "올해"가 이미 검색 기간에 반영된 줄 모르고
			// "공지에서 찾을 수 없습니다."로 답했다. 검색 조건을 함께 알려 줘야 한다.
			searchReturns(1);   // CONDITION: 기간 2026-01-01 ~ 2026-12-31, 구분 없음(null)

			service.answer(QUESTION);

			String userText = sentUserText();
			assertThat(userText)
					.contains("[검색 조건]")
					// 날짜와 함께 질문의 어떤 표현이 이 기간이 됐는지 한글로 적는다.
					.contains("기간: 2026-01-01 ~ 2026-12-31 (질문의 \"올해\")")
					.contains("구분: 전체")
					.contains("아래 공지들은 이 조건으로 이미 찾은 것이다.");
			// AI가 공지를 읽기 전에 조건을 먼저 보도록 순서도 확인한다.
			assertThat(userText.indexOf("[검색 조건]")).isLessThan(userText.indexOf("[공지]"));
		}

		@Test
		@DisplayName("B10-2 구분은 코드와 한글을 함께 적고, 기간이 없으면 '지정 안 함'으로 적는다")
		void categoryLabelAndNoPeriod() {
			searchReturns(1, new NoticeAiSearchResponse.Condition("보안", "ALL", "IMPORTANT", null, null, null));

			service.answer(QUESTION);

			assertThat(sentUserText())
					.contains("기간: 지정 안 함")
					.contains("구분: IMPORTANT(중요)");
		}

		@Test
		@DisplayName("B11 지시문에 '기간·구분 표현은 검색에 이미 반영됐다, 주제가 맞으면 답한다' 규칙을 넣고, '찾을 수 없습니다' 규칙은 그대로 둔다")
		void conditionRuleInSystemPrompt() {
			searchReturns(1);

			service.answer(QUESTION);

			String systemText = chatModel.lastPrompt.getSystemMessage().getText();
			assertThat(systemText)
					.contains("질문의 기간·구분 표현은 검색에 이미 반영됐다.")
					.contains("공지가 질문의 주제와 맞으면 그 내용으로 답한다.")
					// 기존 규칙: 지어내지 않도록 남겨 둔다.
					.contains("공지에 답이 없으면 다른 말 없이 \"공지에서 찾을 수 없습니다.\"라고만 답한다.");
		}

		@Test
		@DisplayName("B9 이 호출은 출력 상한 1024토큰, effort LOW로 요청한다 (thinking이 상한을 다 쓰지 않도록)")
		void requestOptions() {
			searchReturns(1);

			service.answer(QUESTION);

			assertThat(chatModel.lastPrompt.getOptions()).isInstanceOf(AnthropicChatOptions.class);
			AnthropicChatOptions options = (AnthropicChatOptions) chatModel.lastPrompt.getOptions();
			assertThat(options.getMaxTokens()).isEqualTo(1024);
			assertThat(options.getOutputConfig()).isNotNull();
			assertThat(options.getOutputConfig().effort()).contains(OutputConfig.Effort.LOW);
		}
	}

	@Nested
	@DisplayName("응답")
	class Response {

		@Test
		@DisplayName("B6 AI 답을 answer로, AI에 보낸 공지의 번호와 제목을 sources로 돌려준다")
		void answerWithSources() {
			searchReturns(5);
			chatModel.text = "대회의실";

			NoticeAiAnswerResponse response = service.answer(QUESTION);

			assertThat(response.answer()).isEqualTo("대회의실");
			assertThat(response.sources()).containsExactly(
					new NoticeAiAnswerResponse.Source(100L, "제목-100"),
					new NoticeAiAnswerResponse.Source(99L, "제목-99"),
					new NoticeAiAnswerResponse.Source(98L, "제목-98"));
			assertThat(response.message()).isNull();
		}

		@Test
		@DisplayName("B8 본문을 읽어도 조회수는 올리지 않는다 (상세 조회가 아니므로)")
		void noViewCount() {
			searchReturns(3);

			service.answer(QUESTION);

			verify(noticeMapper, never()).updateViewCnt(any());
		}
	}

	@Nested
	@DisplayName("답변용 AI 실패")
	class AiFailure {

		@Test
		@DisplayName("B7 답 본문이 비고 종료 이유가 max_tokens면 502로 바꾸고, 원인에 max_tokens를 남긴다")
		void emptyAnswerByMaxTokens() {
			searchReturns(1);
			chatModel.text = "";
			chatModel.finishReason = "max_tokens";

			assertThatThrownBy(() -> service.answer(QUESTION))
					.isInstanceOf(ExternalServiceException.class)
					.hasMessage(FAILURE_MESSAGE)
					// 응답 메시지는 고정 문구 그대로 두고, 공통 처리기가 log.error로 남기는 cause에서 원인을 알 수 있어야 한다.
					.cause()
					.hasMessageContaining("max_tokens");
		}
	}
}
