package com.hungryjjun.worklogapi.notice;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.hungryjjun.worklogapi.auth.WithLoginUser;
import com.hungryjjun.worklogapi.common.ExternalServiceException;
import com.hungryjjun.worklogapi.config.SecurityConfig;

// 웹 계층만 띄우고 NoticeAiAnswerService는 mock으로 대체한다. Claude API와 키 환경변수가 필요 없다.
// @WebMvcTest는 직접 만든 보안 설정을 불러오지 않으므로, 운영과 같은 보안 설정을 직접 넣는다.
// AI API는 로그인해야 쓸 수 있으므로 모든 테스트를 로그인한 상태로 실행하고, POST에는 CSRF 토큰을 붙인다.
@WebMvcTest(NoticeAiAnswerController.class)
@Import(SecurityConfig.class)
@WithLoginUser
class NoticeAiAnswerControllerTest {

	private static final String URL = "/api/notices/ai-answer";
	private static final String QUESTION = "올해 정보보안교육 장소";
	private static final String FAILURE_MESSAGE = "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NoticeAiAnswerService noticeAiAnswerService;

	private ResultActions postJson(String json) throws Exception {
		return mockMvc.perform(post(URL)
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static String body(String question) {
		return """
				{"question": "%s"}
				""".formatted(question);
	}

	@Nested
	@DisplayName("정상 응답")
	class Success {

		@Test
		@DisplayName("C1 질문을 Service에 넘기고, 답과 근거 공지를 200으로 내려준다")
		void answer() throws Exception {
			given(noticeAiAnswerService.answer(QUESTION)).willReturn(new NoticeAiAnswerResponse(
					"대회의실", List.of(new NoticeAiAnswerResponse.Source(7L, "정보보안교육 장소 안내")), null));

			postJson(body(QUESTION))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.answer").value("대회의실"))
					.andExpect(jsonPath("$.sources", hasSize(1)))
					.andExpect(jsonPath("$.sources[0].noticeSeq").value(7))
					.andExpect(jsonPath("$.sources[0].title").value("정보보안교육 장소 안내"))
					.andExpect(jsonPath("$.message").doesNotExist());

			verify(noticeAiAnswerService).answer(QUESTION);
		}

		@Test
		@DisplayName("C3-1 question이 정확히 200자면 통과한다")
		void maxLength() throws Exception {
			given(noticeAiAnswerService.answer(anyString()))
					.willReturn(NoticeAiAnswerResponse.ofMessage("검색 조건을 찾지 못했습니다."));

			postJson(body("가".repeat(200)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.answer").doesNotExist())
					.andExpect(jsonPath("$.sources", hasSize(0)))
					.andExpect(jsonPath("$.message").value("검색 조건을 찾지 못했습니다."));
		}
	}

	@Nested
	@DisplayName("입력값 검증 실패")
	class Validation {

		@ParameterizedTest(name = "[{index}] {0}")
		@ValueSource(strings = {
				"{}",
				"{\"question\": null}",
				"{\"question\": \"\"}",
				"{\"question\": \"   \"}"
		})
		@DisplayName("C2 question이 없거나 비어 있으면 400이고 Service(=AI)를 호출하지 않는다")
		void blankQuestion(String json) throws Exception {
			postJson(json)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다."))
					.andExpect(jsonPath("$.errors[0].field").value("question"));

			verify(noticeAiAnswerService, never()).answer(anyString());
		}

		@Test
		@DisplayName("C3-2 question이 201자면 400이고 Service(=AI)를 호출하지 않는다")
		void tooLong() throws Exception {
			postJson(body("가".repeat(201)))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].field").value("question"));

			verify(noticeAiAnswerService, never()).answer(anyString());
		}
	}

	@Nested
	@DisplayName("AI 호출 실패")
	class AiFailure {

		@Test
		@DisplayName("C4 AI 호출이 실패하면 502와 고정 문구를 반환하고, 외부 오류 메시지는 응답에 넣지 않는다")
		void badGateway() throws Exception {
			RuntimeException external = new RuntimeException("401 invalid x-api-key: authentication_error");
			given(noticeAiAnswerService.answer(QUESTION))
					.willThrow(new ExternalServiceException(FAILURE_MESSAGE, external));

			postJson(body(QUESTION))
					.andExpect(status().isBadGateway())
					.andExpect(jsonPath("$.status").value(502))
					.andExpect(jsonPath("$.message").value(FAILURE_MESSAGE))
					.andExpect(jsonPath("$.errors", hasSize(0)))
					.andExpect(content().string(not(containsString("x-api-key"))));
		}
	}
}
