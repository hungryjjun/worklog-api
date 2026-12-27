package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static com.hungryjjun.worklogapi.auth.CsrfTestSupport.xsrfToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.hungryjjun.worklogapi.auth.WithLoginUser;
import com.hungryjjun.worklogapi.common.ConflictException;
import com.hungryjjun.worklogapi.common.PageResponse;
import com.hungryjjun.worklogapi.config.SecurityConfig;

// 웹 계층(Controller, ControllerAdvice)만 띄우고 Service는 mock으로 대체한다. DB가 필요 없다.
// @WebMvcTest는 직접 만든 보안 설정을 불러오지 않으므로, 운영과 같은 보안 설정을 직접 넣는다.
// 공지 API는 로그인해야 쓸 수 있으므로 모든 테스트를 로그인한 상태로 실행하고, POST에는 CSRF 토큰을 붙인다.
@WebMvcTest(NoticeController.class)
@Import(SecurityConfig.class)
@WithLoginUser
class NoticeControllerTest {

	private static final String URL = "/api/notices";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NoticeService noticeService;

	private ResultActions postJson(String json) throws Exception {
		return mockMvc.perform(post(URL)
				.with(xsrfToken())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	// 등록자 사번은 본문에 넣지 않는다. 서버가 로그인 사용자의 사번을 쓴다(#12).
	private static String body(String category, String title, String content) {
		return """
				{"category": "%s", "title": "%s", "content": "%s"}
				""".formatted(category, title, content);
	}

	private void assertServiceNotCalled() {
		verify(noticeService, never()).createNotice(any(), any());
	}

	// Service에 넘어간 등록자 사번을 꺼낸다.
	private String createdEmpNo() {
		ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
		verify(noticeService).createNotice(any(), captor.capture());
		return captor.getValue();
	}

	@Nested
	@DisplayName("등록 권한과 등록자 (#12): 등록은 HR·ADMIN만, 등록자는 로그인한 사람")
	class CreatePermission {

		@Test
		@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
		@DisplayName("R1 HR로 등록하면 201이고, 등록자 사번은 로그인한 HR 사용자의 사번이다")
		void hrCanCreate() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.noticeSeq").value(1));

			assertThat(createdEmpNo()).isEqualTo("900021");
		}

		@Test
		@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
		@DisplayName("R2 본문에 다른 사번(999999)을 넣어 보내도 로그인한 사용자의 사번으로 등록한다")
		void ignoreEmpNoInBody() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson("""
					{"category": "GENERAL", "title": "제목", "content": "내용", "createEmpNo": "999999"}
					""")
					.andExpect(status().isCreated());

			assertThat(createdEmpNo()).isEqualTo("900021");
		}

		@Test
		@WithLoginUser(empNo = "900020", name = "관리자", role = "ADMIN")
		@DisplayName("R3 ADMIN으로 등록하면 201이고, 등록자 사번은 ADMIN 사용자의 사번이다")
		void adminCanCreate() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isCreated());

			assertThat(createdEmpNo()).isEqualTo("900020");
		}

		@Test
		@WithLoginUser(empNo = "900022", name = "일반사용자", role = "USER")
		@DisplayName("R4 USER로 등록하면 403 '권한이 없습니다.'이고 등록하지 않는다 (CSRF 실패 문구와 다르다)")
		void userCannotCreate() throws Exception {
			// CSRF 토큰은 올바르게 붙인다. 막히는 이유가 권한뿐이어야 한다.
			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.status").value(403))
					.andExpect(jsonPath("$.message").value("권한이 없습니다."))
					.andExpect(jsonPath("$.errors", hasSize(0)));

			assertServiceNotCalled();
		}
	}

	@Nested
	@DisplayName("공지 수정 (#12): 수정은 HR·ADMIN만, 수정자는 로그인한 사람")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class Update {

		private static final String UPDATE_URL = URL + "/5";
		private static final String UPDATE_BODY = """
				{"title": "새 제목", "content": "새 내용"}
				""";

		private ResultActions putJson(String json) throws Exception {
			return mockMvc.perform(put(UPDATE_URL)
					.with(xsrfToken())
					.contentType(MediaType.APPLICATION_JSON)
					.content(json));
		}

		private void givenUpdated(String updateEmpNo) {
			Notice notice = new Notice();
			notice.setNoticeSeq(5L);
			notice.setCategory("GENERAL");
			notice.setTitle("새 제목");
			notice.setContent("새 내용");
			notice.setViewCnt(7);
			notice.setCreateEmpNo("E001");
			notice.setCreateAt(LocalDateTime.of(2026, 11, 13, 9, 0));
			notice.setUpdateEmpNo(updateEmpNo);
			notice.setUpdateAt(LocalDateTime.of(2026, 12, 27, 10, 0));
			given(noticeService.updateNotice(any(), any(), any())).willReturn(Optional.of(notice));
		}

		// 번호와 요청값이 그대로, 수정자는 로그인한 사용자로 넘어갔는지 확인한다.
		private void assertUpdatedBy(String empNo) {
			verify(noticeService).updateNotice(5L, new NoticeUpdateRequest("새 제목", "새 내용"), empNo);
		}

		private void assertUpdateNotCalled() {
			verify(noticeService, never()).updateNotice(any(), any(), any());
		}

		private void assertValidationError(String json, String field, String message) throws Exception {
			putJson(json)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value(field))
					.andExpect(jsonPath("$.errors[0].message").value(message));

			assertUpdateNotCalled();
		}

		@Test
		@DisplayName("U1 HR로 수정하면 200과 수정된 상세를 반환하고, 수정자는 HR 사번이다")
		void hrCanUpdate() throws Exception {
			givenUpdated("900021");

			putJson(UPDATE_BODY)
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.noticeSeq").value(5))
					.andExpect(jsonPath("$.title").value("새 제목"))
					.andExpect(jsonPath("$.content").value("새 내용"))
					.andExpect(jsonPath("$.viewCnt").value(7))
					.andExpect(jsonPath("$.createEmpNo").value("E001"))
					.andExpect(jsonPath("$.updateEmpNo").value("900021"))
					.andExpect(jsonPath("$.updateAt").value("2026-12-27T10:00:00"));

			assertUpdatedBy("900021");
		}

		@Test
		@DisplayName("U2 본문에 다른 사번(999999)을 넣어도 수정자는 로그인한 사용자의 사번이다")
		void ignoreEmpNoInBody() throws Exception {
			givenUpdated("900021");

			putJson("""
					{"title": "새 제목", "content": "새 내용", "createEmpNo": "999999", "updateEmpNo": "999999"}
					""")
					.andExpect(status().isOk());

			assertUpdatedBy("900021");
		}

		@Test
		@WithLoginUser(empNo = "900020", name = "관리자", role = "ADMIN")
		@DisplayName("U3 ADMIN으로 수정하면 200이고, 수정자는 ADMIN 사번이다")
		void adminCanUpdate() throws Exception {
			givenUpdated("900020");

			putJson(UPDATE_BODY).andExpect(status().isOk());

			assertUpdatedBy("900020");
		}

		@Test
		@WithLoginUser(empNo = "900022", name = "일반사용자", role = "USER")
		@DisplayName("U4 USER로 수정하면 403 '권한이 없습니다.'이고 수정하지 않는다")
		void userCannotUpdate() throws Exception {
			putJson(UPDATE_BODY)
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.status").value(403))
					.andExpect(jsonPath("$.message").value("권한이 없습니다."))
					.andExpect(jsonPath("$.errors", hasSize(0)));

			assertUpdateNotCalled();
		}

		@ParameterizedTest
		@ValueSource(strings = {
				"{\"title\": \"\", \"content\": \"새 내용\"}",
				"{\"title\": \"   \", \"content\": \"새 내용\"}",
				"{\"content\": \"새 내용\"}"
		})
		@DisplayName("U5 제목이 비었거나 공백뿐이거나 없으면 400 '제목은 필수입니다.'")
		void titleRequired(String json) throws Exception {
			assertValidationError(json, "title", "제목은 필수입니다.");
		}

		@Test
		@DisplayName("U6 내용이 비면 400 '내용은 필수입니다.'")
		void contentRequired() throws Exception {
			assertValidationError("{\"title\": \"새 제목\", \"content\": \"\"}", "content", "내용은 필수입니다.");
		}

		@Test
		@DisplayName("U7 제목이 201자면 400")
		void titleTooLong() throws Exception {
			assertValidationError("{\"title\": \"" + "가".repeat(201) + "\", \"content\": \"새 내용\"}",
					"title", "제목은 200자 이하로 입력해 주세요.");
		}

		@Test
		@DisplayName("U8 없는 번호면 404")
		void notFound() throws Exception {
			given(noticeService.updateNotice(any(), any(), any())).willReturn(Optional.empty());

			putJson(UPDATE_BODY).andExpect(status().isNotFound());
		}

		@Test
		@DisplayName("U9 HR이어도 CSRF 헤더 없이 수정하면 403 CSRF 문구이고 수정하지 않는다")
		void updateWithoutCsrf() throws Exception {
			mockMvc.perform(put(UPDATE_URL)
					.contentType(MediaType.APPLICATION_JSON)
					.content(UPDATE_BODY))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.message").value("요청이 거부되었습니다. 새로고침 후 다시 시도해 주세요."));

			assertUpdateNotCalled();
		}
	}

	@Nested
	@DisplayName("공지 삭제 (#12): 삭제는 HR·ADMIN만, 한 건도 여러 건도 같은 API")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class Delete {

		private ResultActions deleteNotices(String noticeSeqs) throws Exception {
			return mockMvc.perform(delete(URL).param("noticeSeqs", noticeSeqs).with(xsrfToken()));
		}

		private void assertDeleteNotCalled() {
			verify(noticeService, never()).deleteNotices(any(), any());
		}

		@Test
		@DisplayName("X1 HR로 한 건 삭제하면 200과 건수 1을 반환하고, 로그인한 사용자의 사번을 넘긴다")
		void hrDeletesOne() throws Exception {
			given(noticeService.deleteNotices(any(), any())).willReturn(1);

			deleteNotices("137")
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.deletedCount").value(1));

			verify(noticeService).deleteNotices(List.of(137L), "900021");
		}

		@Test
		@DisplayName("X2 HR로 여러 건 삭제하면 200과 실제로 삭제한 건수를 반환한다")
		void hrDeletesMany() throws Exception {
			given(noticeService.deleteNotices(any(), any())).willReturn(2);

			deleteNotices("137,136,135")
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.deletedCount").value(2));

			verify(noticeService).deleteNotices(List.of(137L, 136L, 135L), "900021");
		}

		@Test
		@WithLoginUser(empNo = "900020", name = "관리자", role = "ADMIN")
		@DisplayName("X3 ADMIN도 삭제할 수 있다")
		void adminCanDelete() throws Exception {
			given(noticeService.deleteNotices(any(), any())).willReturn(1);

			deleteNotices("137").andExpect(status().isOk());

			verify(noticeService).deleteNotices(List.of(137L), "900020");
		}

		@Test
		@DisplayName("X4 모두 건너뛰었으면 200과 건수 0을 반환한다")
		void nothingDeleted() throws Exception {
			given(noticeService.deleteNotices(any(), any())).willReturn(0);

			deleteNotices("999")
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.deletedCount").value(0));

			verify(noticeService).deleteNotices(List.of(999L), "900021");
		}

		@Test
		@WithLoginUser(empNo = "900022", name = "일반사용자", role = "USER")
		@DisplayName("X5 USER로 삭제하면 403 '권한이 없습니다.'이고 삭제하지 않는다")
		void userCannotDelete() throws Exception {
			deleteNotices("137")
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.status").value(403))
					.andExpect(jsonPath("$.message").value("권한이 없습니다."));

			assertDeleteNotCalled();
		}

		@Test
		@DisplayName("X6 HR이어도 CSRF 헤더 없이 삭제하면 403 CSRF 문구이고 삭제하지 않는다")
		void deleteWithoutCsrf() throws Exception {
			mockMvc.perform(delete(URL).param("noticeSeqs", "137"))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.message").value("요청이 거부되었습니다. 새로고침 후 다시 시도해 주세요."));

			assertDeleteNotCalled();
		}

		@Test
		@DisplayName("X7 번호 파라미터가 없으면 400")
		void noParameter() throws Exception {
			mockMvc.perform(delete(URL).with(xsrfToken()))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.errors[0].message").value("삭제할 공지 번호는 필수입니다."));

			assertDeleteNotCalled();
		}

		@ParameterizedTest
		@ValueSource(strings = { "", "137,,136" })
		@DisplayName("X8 번호가 비어 있거나 빈 번호가 섞이면 400")
		void emptyNumber(String noticeSeqs) throws Exception {
			deleteNotices(noticeSeqs)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].message").value("삭제할 공지 번호는 필수입니다."));

			assertDeleteNotCalled();
		}

		@ParameterizedTest
		@ValueSource(strings = { "abc", "137,abc" })
		@DisplayName("X9 숫자가 아니면 400")
		void notNumber(String noticeSeqs) throws Exception {
			deleteNotices(noticeSeqs)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.errors[0].message").value("값의 형식이 올바르지 않습니다."));

			assertDeleteNotCalled();
		}
	}

	// 등록 테스트는 등록 권한이 있는 HR로 로그인한다. 클래스 기본값(USER)으로는 403이 된다.
	@Nested
	@DisplayName("정상 등록")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class Success {

		@Test
		@DisplayName("#1 모든 값이 올바르면 201과 noticeSeq를 반환한다")
		void createNotice() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.noticeSeq").value(1));
		}

		@Test
		@DisplayName("#5 제목이 정확히 200자면 통과한다")
		void titleMaxLength() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson(body("GENERAL", "가".repeat(200), "내용"))
					.andExpect(status().isCreated());
		}
	}

	@Nested
	@DisplayName("입력값 검증 실패")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class Validation {

		// #12: 등록자 사번을 본문에서 받지 않게 되어 오류가 4건에서 3건으로 줄었다.
		@Test
		@DisplayName("#2 모든 필드가 없으면 3건의 오류를 반환한다")
		void allFieldsMissing() throws Exception {
			postJson("{}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다."))
					.andExpect(jsonPath("$.errors", hasSize(3)))
					.andExpect(jsonPath("$.errors[*].message", hasItem("구분은 필수입니다.")))
					.andExpect(jsonPath("$.errors[*].message", hasItem("제목은 필수입니다.")))
					.andExpect(jsonPath("$.errors[*].message", hasItem("내용은 필수입니다.")));

			assertServiceNotCalled();
		}

		@Test
		@DisplayName("#3 제목이 빈 문자열이면 필수 오류")
		void titleEmpty() throws Exception {
			postJson(body("GENERAL", "", "내용"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("title"))
					.andExpect(jsonPath("$.errors[0].message").value("제목은 필수입니다."));

			assertServiceNotCalled();
		}

		@Test
		@DisplayName("#4 제목이 공백만 있으면 필수 오류")
		void titleBlank() throws Exception {
			postJson(body("GENERAL", "   ", "내용"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("title"))
					.andExpect(jsonPath("$.errors[0].message").value("제목은 필수입니다."));

			assertServiceNotCalled();
		}

		@Test
		@DisplayName("#6 제목이 201자면 길이 오류")
		void titleTooLong() throws Exception {
			postJson(body("GENERAL", "가".repeat(201), "내용"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("title"))
					.andExpect(jsonPath("$.errors[0].message").value("제목은 200자 이하로 입력해 주세요."));

			assertServiceNotCalled();
		}

		@Test
		@DisplayName("#7 허용되지 않은 구분이면 형식 오류")
		void categoryNotAllowed() throws Exception {
			assertCategoryPatternError("ETC");
		}

		@Test
		@DisplayName("#8 구분은 대소문자를 구분한다")
		void categoryLowerCase() throws Exception {
			assertCategoryPatternError("general");
		}

		@Test
		@DisplayName("#9 구분은 전체가 일치해야 한다")
		void categoryPartialMatch() throws Exception {
			assertCategoryPatternError("GENERALX");
		}

		@Test
		@DisplayName("#10 구분이 빈 문자열이면 필수 오류와 형식 오류가 모두 나온다")
		void categoryEmpty() throws Exception {
			postJson(body("", "제목", "내용"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(2)))
					.andExpect(jsonPath("$.errors[?(@.field == 'category')]", hasSize(2)))
					.andExpect(jsonPath("$.errors[*].message", hasItem("구분은 필수입니다.")))
					.andExpect(jsonPath("$.errors[*].message", hasItem("구분은 GENERAL, IMPORTANT, HR 중 하나여야 합니다.")));

			assertServiceNotCalled();
		}

		private void assertCategoryPatternError(String category) throws Exception {
			postJson(body(category, "제목", "내용"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("category"))
					.andExpect(jsonPath("$.errors[0].message").value("구분은 GENERAL, IMPORTANT, HR 중 하나여야 합니다."));

			assertServiceNotCalled();
		}
	}

	@Nested
	@DisplayName("로그인과 CSRF: 공지 API는 로그인해야 쓸 수 있고, POST에는 CSRF 토큰이 필요하다")
	class LoginAndCsrf {

		@Test
		@WithAnonymousUser
		@DisplayName("N1 로그인하지 않고 공지 목록을 부르면 401 JSON")
		void listWithoutLogin() throws Exception {
			mockMvc.perform(get(URL))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.status").value(401))
					.andExpect(jsonPath("$.message").value("로그인이 필요합니다."))
					.andExpect(jsonPath("$.errors", hasSize(0)));

			verify(noticeService, never()).getNoticeList(any());
		}

		@Test
		@DisplayName("N2 로그인한 뒤 공지 목록을 부르면 200")
		void listWithLogin() throws Exception {
			given(noticeService.getNoticeList(any())).willReturn(PageResponse.of(List.of(), 0, 1, 20));

			mockMvc.perform(get(URL))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.totalCount").value(0));
		}

		// 등록 권한이 있는 HR이어도 CSRF 토큰이 없으면 막힌다(#12에서 HR로 바꿈).
		@Test
		@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
		@DisplayName("N3 로그인했어도 CSRF 헤더 없이 공지를 등록하면 403 JSON이고, 등록하지 않는다")
		void createWithoutCsrf() throws Exception {
			mockMvc.perform(post(URL)
					.contentType(MediaType.APPLICATION_JSON)
					.content(body("GENERAL", "제목", "내용")))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.status").value(403))
					.andExpect(jsonPath("$.message").value("요청이 거부되었습니다. 새로고침 후 다시 시도해 주세요."))
					.andExpect(jsonPath("$.errors", hasSize(0)));

			assertServiceNotCalled();
		}

		// 등록 권한이 있는 HR로 로그인한다(#12에서 HR로 바꿈).
		@Test
		@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
		@DisplayName("N4 로그인하고 CSRF 헤더를 붙여 공지를 등록하면 201")
		void createWithCsrf() throws Exception {
			given(noticeService.createNotice(any(), any())).willReturn(1L);

			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.noticeSeq").value(1));
		}
	}

	@Nested
	@DisplayName("목록 조회 파라미터 검증")
	class ListParams {

		@Test
		@DisplayName("P1 파라미터가 없으면 기본값으로 조회한다")
		void noParams() throws Exception {
			mockMvc.perform(get(URL))
					.andExpect(status().isOk());
		}

		@ParameterizedTest(name = "size={0}")
		@ValueSource(ints = { 20, 50, 100 })
		@DisplayName("P2 size는 20, 50, 100을 허용한다")
		void allowedSize(int size) throws Exception {
			mockMvc.perform(get(URL).param("page", "1").param("size", String.valueOf(size)))
					.andExpect(status().isOk());
		}

		@ParameterizedTest(name = "page={0}")
		@ValueSource(strings = { "0", "-1" })
		@DisplayName("P3 page가 1보다 작으면 400")
		void pageLessThanOne(String page) throws Exception {
			mockMvc.perform(get(URL).param("page", page))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("page"))
					.andExpect(jsonPath("$.errors[0].message").value("페이지는 1 이상이어야 합니다."));
		}

		@ParameterizedTest(name = "size={0}")
		@ValueSource(strings = { "0", "10", "30", "200" })
		@DisplayName("P4 size가 허용값이 아니면 400")
		void sizeNotAllowed(String size) throws Exception {
			mockMvc.perform(get(URL).param("size", size))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("size"))
					.andExpect(jsonPath("$.errors[0].message").value("페이지 크기는 20, 50, 100 중 하나여야 합니다."));
		}

		@Test
		@DisplayName("P5 page와 size가 모두 틀리면 오류 2건")
		void bothInvalid() throws Exception {
			mockMvc.perform(get(URL).param("page", "0").param("size", "30"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(2)));
		}

		@ParameterizedTest(name = "{0}=abc")
		@ValueSource(strings = { "page", "size" })
		@DisplayName("P6 숫자가 아니면 400과 고정 문구, 내부 정보 없음")
		void notNumber(String param) throws Exception {
			mockMvc.perform(get(URL).param(param, "abc"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].field").value(param))
					.andExpect(jsonPath("$.errors[0].message").value("값의 형식이 올바르지 않습니다."))
					.andExpect(content().string(not(containsStringIgnoringCase("java"))))
					.andExpect(content().string(not(containsStringIgnoringCase("convert"))))
					.andExpect(content().string(not(containsStringIgnoringCase("exception"))));
		}
	}

	@Nested
	@DisplayName("목록 조회 응답")
	class ListResponse {

		private final NoticeSummary summary =
				new NoticeSummary(235L, "GENERAL", "제목", 3, "E001", LocalDateTime.of(2026, 11, 13, 9, 0));

		@Test
		@DisplayName("R1 파라미터가 없으면 page=1, size=20으로 조회하고 페이징 응답을 반환한다")
		void defaultPaging() throws Exception {
			given(noticeService.getNoticeList(any())).willReturn(PageResponse.of(List.of(summary), 235, 1, 20));

			mockMvc.perform(get(URL))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.items", hasSize(1)))
					.andExpect(jsonPath("$.items[0].noticeSeq").value(235))
					.andExpect(jsonPath("$.items[0].title").value("제목"))
					.andExpect(jsonPath("$.items[0].content").doesNotExist())
					.andExpect(jsonPath("$.totalCount").value(235))
					.andExpect(jsonPath("$.page").value(1))
					.andExpect(jsonPath("$.size").value(20))
					.andExpect(jsonPath("$.totalPages").value(12));

			ArgumentCaptor<NoticeSearchRequest> captor = ArgumentCaptor.forClass(NoticeSearchRequest.class);
			verify(noticeService).getNoticeList(captor.capture());
			assertThat(captor.getValue().page()).isEqualTo(1);
			assertThat(captor.getValue().size()).isEqualTo(20);
		}

		@Test
		@DisplayName("R2 전달한 page, size가 Service까지 그대로 전달된다")
		void passParams() throws Exception {
			given(noticeService.getNoticeList(any())).willReturn(PageResponse.of(List.of(), 235, 2, 50));

			mockMvc.perform(get(URL).param("page", "2").param("size", "50"))
					.andExpect(status().isOk());

			ArgumentCaptor<NoticeSearchRequest> captor = ArgumentCaptor.forClass(NoticeSearchRequest.class);
			verify(noticeService).getNoticeList(captor.capture());
			assertThat(captor.getValue().page()).isEqualTo(2);
			assertThat(captor.getValue().size()).isEqualTo(50);
		}
	}

	@Nested
	@DisplayName("목록 검색 조건")
	class SearchParams {

		private NoticeSearchRequest capturedRequest() {
			ArgumentCaptor<NoticeSearchRequest> captor = ArgumentCaptor.forClass(NoticeSearchRequest.class);
			verify(noticeService).getNoticeList(captor.capture());
			return captor.getValue();
		}

		@Test
		@DisplayName("Q1 모든 조건이 올바르면 200이고, 변환된 값이 Service에 전달된다 (keyword 앞뒤 공백 제거)")
		void allParams() throws Exception {
			mockMvc.perform(get(URL)
					.param("from", "2026-01-01")
					.param("to", "2026-11-10")
					.param("category", "HR")
					.param("searchType", "TITLE")
					.param("keyword", "  정보보안교육  "))
					.andExpect(status().isOk());

			NoticeSearchRequest request = capturedRequest();
			assertThat(request.from()).isEqualTo(LocalDate.of(2026, 1, 1));
			assertThat(request.to()).isEqualTo(LocalDate.of(2026, 11, 10));
			assertThat(request.category()).isEqualTo("HR");
			assertThat(request.searchType()).isEqualTo("TITLE");
			assertThat(request.keyword()).isEqualTo("정보보안교육");
		}

		@ParameterizedTest(name = "{0}={1}")
		@CsvSource({
				"from, 2026/11/10",
				"from, 2026-13-01",
				"from, abc",
				"to, 20261110",
				"to, 2026-02-30"
		})
		@DisplayName("Q2 날짜 형식이 yyyy-MM-dd가 아니면 400과 고정 문구, 내부 정보 없음")
		void invalidDate(String param, String value) throws Exception {
			mockMvc.perform(get(URL).param(param, value))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value(param))
					.andExpect(jsonPath("$.errors[0].message").value("값의 형식이 올바르지 않습니다."))
					.andExpect(content().string(not(containsStringIgnoringCase("java"))))
					.andExpect(content().string(not(containsStringIgnoringCase("convert"))))
					.andExpect(content().string(not(containsStringIgnoringCase("exception"))));
		}

		@Test
		@DisplayName("Q3-1 from이 to보다 늦으면 400이고 오류는 to 필드로 표시한다")
		void fromAfterTo() throws Exception {
			mockMvc.perform(get(URL).param("from", "2026-11-11").param("to", "2026-11-10"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("to"))
					.andExpect(jsonPath("$.errors[0].message").value("시작일은 종료일보다 늦을 수 없습니다."));
		}

		@Test
		@DisplayName("Q3-2 from과 to가 같은 날이면 통과한다")
		void sameDay() throws Exception {
			mockMvc.perform(get(URL).param("from", "2026-11-10").param("to", "2026-11-10"))
					.andExpect(status().isOk());
		}

		@ParameterizedTest(name = "category={0}")
		@ValueSource(strings = { "NOTICE", "general" })
		@DisplayName("Q4-1 category가 허용값이 아니면 400")
		void categoryNotAllowed(String category) throws Exception {
			mockMvc.perform(get(URL).param("category", category))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("category"))
					.andExpect(jsonPath("$.errors[0].message").value("구분은 GENERAL, IMPORTANT, HR 중 하나여야 합니다."));
		}

		@ParameterizedTest(name = "category=[{0}]")
		@ValueSource(strings = { "", "   " })
		@DisplayName("Q4-2 category가 비어 있으면 전체 조회(null)로 전달한다")
		void blankCategory(String category) throws Exception {
			mockMvc.perform(get(URL).param("category", category))
					.andExpect(status().isOk());

			assertThat(capturedRequest().category()).isNull();
		}

		@ParameterizedTest(name = "searchType={0}")
		@ValueSource(strings = { "SUBJECT", "title" })
		@DisplayName("Q5-1 searchType이 허용값이 아니면 400")
		void searchTypeNotAllowed(String searchType) throws Exception {
			mockMvc.perform(get(URL).param("searchType", searchType))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("searchType"))
					.andExpect(jsonPath("$.errors[0].message").value("검색 유형은 TITLE, CONTENT, ALL 중 하나여야 합니다."));
		}

		@Test
		@DisplayName("Q5-2 searchType이 없으면 ALL로 전달한다")
		void defaultSearchType() throws Exception {
			mockMvc.perform(get(URL))
					.andExpect(status().isOk());

			assertThat(capturedRequest().searchType()).isEqualTo("ALL");
		}

		@ParameterizedTest(name = "searchType=[{0}]")
		@ValueSource(strings = { "", "   " })
		@DisplayName("Q5-3 searchType이 비어 있으면 ALL로 전달한다")
		void blankSearchType(String searchType) throws Exception {
			mockMvc.perform(get(URL).param("searchType", searchType))
					.andExpect(status().isOk());

			assertThat(capturedRequest().searchType()).isEqualTo("ALL");
		}

		@Test
		@DisplayName("Q6-1 keyword가 21자면 400")
		void keywordTooLong() throws Exception {
			mockMvc.perform(get(URL).param("keyword", "가".repeat(21)))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors", hasSize(1)))
					.andExpect(jsonPath("$.errors[0].field").value("keyword"))
					.andExpect(jsonPath("$.errors[0].message").value("검색어는 20자 이하로 입력해 주세요."));
		}

		@Test
		@DisplayName("Q6-2 keyword가 정확히 20자면 통과한다")
		void keywordMaxLength() throws Exception {
			mockMvc.perform(get(URL).param("keyword", "가".repeat(20)))
					.andExpect(status().isOk());
		}

		@Test
		@DisplayName("Q6-3 앞뒤 공백을 빼고 20자면 통과한다 (공백 포함 22자)")
		void keywordMaxLengthAfterStrip() throws Exception {
			mockMvc.perform(get(URL).param("keyword", " " + "가".repeat(20) + " "))
					.andExpect(status().isOk());

			assertThat(capturedRequest().keyword()).hasSize(20);
		}

		@ParameterizedTest(name = "keyword=[{0}]")
		@ValueSource(strings = { "", "   " })
		@DisplayName("Q7 keyword가 비어 있거나 공백뿐이면 조건에서 뺀다(null)")
		void blankKeyword(String keyword) throws Exception {
			mockMvc.perform(get(URL).param("keyword", keyword))
					.andExpect(status().isOk());

			assertThat(capturedRequest().keyword()).isNull();
		}

		@ParameterizedTest(name = "{0}만 지정")
		@ValueSource(strings = { "from", "to" })
		@DisplayName("Q8 from이나 to 중 하나만 있어도 통과한다")
		void onlyOneDate(String param) throws Exception {
			mockMvc.perform(get(URL).param(param, "2026-11-10"))
					.andExpect(status().isOk());
		}
	}

	@Nested
	@DisplayName("중복 등록")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class Conflict {

		@Test
		@DisplayName("#15 Service가 ConflictException을 던지면 409와 메시지를 반환한다")
		void duplicateNotice() throws Exception {
			given(noticeService.createNotice(any(), any()))
					.willThrow(new ConflictException("같은 내용의 공지가 방금 등록되었습니다. 잠시 후 다시 시도해 주세요."));

			postJson(body("GENERAL", "제목", "내용"))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.status").value(409))
					.andExpect(jsonPath("$.message").value("같은 내용의 공지가 방금 등록되었습니다. 잠시 후 다시 시도해 주세요."))
					.andExpect(jsonPath("$.errors", hasSize(0)));
		}
	}

	@Nested
	@DisplayName("요청 본문 해석 실패")
	@WithLoginUser(empNo = "900021", name = "인사담당자", role = "HR")
	class NotReadable {

		@Test
		@DisplayName("#11 JSON 문법이 깨지면 400과 고정 메시지를 반환한다")
		void malformedJson() throws Exception {
			assertNotReadable(postJson("{\"title\": \"제목\""));
		}

		@Test
		@DisplayName("#12 본문이 없으면 400")
		void emptyBody() throws Exception {
			assertNotReadable(mockMvc.perform(post(URL).with(xsrfToken()).contentType(MediaType.APPLICATION_JSON)));
		}

		@Test
		@DisplayName("#13 문자열 필드에 객체가 오면 400")
		void typeMismatch() throws Exception {
			assertNotReadable(postJson("""
					{"category": "GENERAL", "title": {"a": 1}, "content": "내용"}
					"""));
		}

		@Test
		@DisplayName("#14 응답에 파서·예외 클래스명이나 위치 정보가 들어가지 않는다")
		void noInternalInfo() throws Exception {
			postJson("{\"title\": \"제목\"")
					.andExpect(status().isBadRequest())
					.andExpect(content().string(not(containsStringIgnoringCase("jackson"))))
					.andExpect(content().string(not(containsStringIgnoringCase("exception"))))
					.andExpect(content().string(not(containsStringIgnoringCase("line"))))
					.andExpect(content().string(not(containsStringIgnoringCase("column"))))
					.andExpect(content().string(not(containsStringIgnoringCase("com.hungryjjun"))));
		}

		private void assertNotReadable(ResultActions result) throws Exception {
			result
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.message").value("요청 본문의 형식이 올바르지 않습니다."))
					.andExpect(jsonPath("$.errors", hasSize(0)));

			assertServiceNotCalled();
		}
	}
}
