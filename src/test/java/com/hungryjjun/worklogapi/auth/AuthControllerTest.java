package com.hungryjjun.worklogapi.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.hungryjjun.worklogapi.config.SecurityConfig;

import jakarta.servlet.http.Cookie;

/**
 * 웹 계층 + 운영과 같은 보안 설정(SecurityConfig) + 실제 AuthService로 테스트한다.
 * DB 대신 EmployeeMapper만 mock이다. 그래서 "틀린 비밀번호, 없는 사번, 사용 안 함"을 HTTP 응답까지 이어서 확인할 수 있다.
 * 세션은 MockHttpSession 하나를 여러 요청에 넘겨, 브라우저가 같은 쿠키로 요청을 이어 보내는 상황을 흉내 낸다.
 * POST에는 CSRF 토큰이 필요하다. csrf()는 Spring Security 테스트 도구가 올바른 토큰을 붙여 주는 것이고,
 * 화면과 같은 방식(쿠키 값을 헤더에 넣기)은 X3에서 직접 확인한다.
 */
@WebMvcTest(AuthController.class)
@Import({ SecurityConfig.class, AuthService.class })
class AuthControllerTest {

	private static final String LOGIN_URL = "/api/auth/login";
	private static final String LOGOUT_URL = "/api/auth/logout";
	private static final String ME_URL = "/api/auth/me";

	private static final String LOGIN_FAILED_MESSAGE = "사번 또는 비밀번호가 올바르지 않습니다.";
	private static final String LOGIN_REQUIRED_MESSAGE = "로그인이 필요합니다.";

	private static final String PASSWORD = "test1234";
	// BCrypt는 일부러 느리게 만든 알고리즘이라, 테스트마다 만들지 않고 한 번만 만든다.
	private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);

	private static final String ALLOWED_ORIGIN = "http://localhost:5500";

	// worklog-web이 쓰는 이름이다.
	private static final String CSRF_COOKIE = "XSRF-TOKEN";
	private static final String CSRF_HEADER = "X-XSRF-TOKEN";
	private static final String CSRF_DENIED_MESSAGE = "요청이 거부되었습니다. 새로고침 후 다시 시도해 주세요.";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private EmployeeMapper employeeMapper;

	@BeforeEach
	void setUp() {
		// 사용 중인 관리자 계정과 사용 안 함 계정. 그 밖의 사번은 mock 기본값(null) = 없는 사번이다.
		given(employeeMapper.selectEmployee("900020")).willReturn(employee("900020", "관리자", "ADMIN", "Y"));
		given(employeeMapper.selectEmployee("900029")).willReturn(employee("900029", "퇴사자", "USER", "N"));
	}

	private static Employee employee(String empNo, String name, String role, String useYn) {
		Employee employee = new Employee();
		employee.setEmpNo(empNo);
		employee.setEmpNm(name);
		employee.setPassword(PASSWORD_HASH);
		employee.setRole(role);
		employee.setUseYn(useYn);
		return employee;
	}

	// CSRF 토큰을 붙이지 않은 로그인 요청. CSRF 테스트에서 직접 토큰을 다루거나 빼고 보낼 때 쓴다.
	private static MockHttpServletRequestBuilder loginRequest(MockHttpSession session, String empNo, String password) {
		return post(LOGIN_URL)
				.session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"empNo": "%s", "password": "%s"}
						""".formatted(empNo, password));
	}

	// 올바른 CSRF 토큰을 붙인 로그인 요청. 로그인 자체를 확인하는 테스트는 이것을 쓴다.
	private ResultActions login(MockHttpSession session, String empNo, String password) throws Exception {
		return mockMvc.perform(loginRequest(session, empNo, password).with(csrf()));
	}

	private ResultActions me(MockHttpSession session) throws Exception {
		return mockMvc.perform(get(ME_URL).session(session));
	}

	@Nested
	@DisplayName("로그인")
	class Login {

		@Test
		@DisplayName("L1 맞는 사번·비밀번호면 200과 사번·이름·역할을 돌려준다 (비밀번호는 돌려주지 않는다)")
		void success() throws Exception {
			login(new MockHttpSession(), "900020", PASSWORD)
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.empNo").value("900020"))
					.andExpect(jsonPath("$.name").value("관리자"))
					.andExpect(jsonPath("$.role").value("ADMIN"))
					.andExpect(jsonPath("$.password").doesNotExist());
		}

		@ParameterizedTest(name = "{0}")
		@CsvSource({
				"틀린 비밀번호,     900020, wrong-password",
				"없는 사번,         999999, test1234",
				"사용 안 함 계정,   900029, test1234"
		})
		@DisplayName("L2 틀린 비밀번호, 없는 사번, 사용 안 함 계정은 모두 401과 같은 문구이고, 로그인 상태가 되지 않는다")
		void failure(String caseName, String empNo, String password) throws Exception {
			MockHttpSession session = new MockHttpSession();

			// 어느 경우인지 응답으로 구분할 수 없어야 한다. 구분되면 "있는 사번"을 알아내는 데 쓰일 수 있다.
			login(session, empNo, password)
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.status").value(401))
					.andExpect(jsonPath("$.message").value(LOGIN_FAILED_MESSAGE));

			me(session).andExpect(status().isUnauthorized());
		}

		@ParameterizedTest(name = "empNo=[{0}], password=[{1}]")
		@CsvSource({
				"'',     test1234",
				"900020, ''"
		})
		@DisplayName("L3 사번이나 비밀번호가 비면 400이고 DB를 조회하지 않는다")
		void blank(String empNo, String password) throws Exception {
			login(new MockHttpSession(), empNo, password)
					.andExpect(status().isBadRequest());

			verify(employeeMapper, never()).selectEmployee(any());
		}

		@Test
		@DisplayName("L4 로그인에 성공하면 세션 ID를 새로 바꾼다 (로그인 전 세션 ID를 알아낸 공격자가 그대로 쓰지 못하도록)")
		void changeSessionId() throws Exception {
			MockHttpSession session = new MockHttpSession();
			String before = session.getId();

			login(session, "900020", PASSWORD).andExpect(status().isOk());

			assertThat(session.getId()).isNotEqualTo(before);
		}
	}

	@Nested
	@DisplayName("지금 로그인한 사람 (/me)")
	class Me {

		@Test
		@DisplayName("M1 로그인하지 않았으면 401")
		void notLoggedIn() throws Exception {
			me(new MockHttpSession())
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.status").value(401))
					.andExpect(jsonPath("$.message").value(LOGIN_REQUIRED_MESSAGE));
		}

		@Test
		@DisplayName("M2 로그인한 세션으로 부르면 200과 사번·이름·역할")
		void loggedIn() throws Exception {
			MockHttpSession session = new MockHttpSession();
			login(session, "900020", PASSWORD).andExpect(status().isOk());

			me(session)
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.empNo").value("900020"))
					.andExpect(jsonPath("$.name").value("관리자"))
					.andExpect(jsonPath("$.role").value("ADMIN"));
		}
	}

	@Nested
	@DisplayName("로그아웃")
	class Logout {

		@Test
		@DisplayName("O1 로그아웃하면 204이고, 같은 세션으로 /me를 부르면 401")
		void logout() throws Exception {
			MockHttpSession session = new MockHttpSession();
			login(session, "900020", PASSWORD).andExpect(status().isOk());

			mockMvc.perform(post(LOGOUT_URL).session(session).with(csrf()))
					.andExpect(status().isNoContent());

			assertThat(session.isInvalid()).as("세션이 삭제되어야 한다").isTrue();
			me(session).andExpect(status().isUnauthorized());
		}

		@Test
		@DisplayName("O2 로그인하지 않고 로그아웃해도 204 (여러 번 눌러도 같은 결과)")
		void logoutWithoutLogin() throws Exception {
			mockMvc.perform(post(LOGOUT_URL).session(new MockHttpSession()).with(csrf()))
					.andExpect(status().isNoContent());
		}
	}

	@Nested
	@DisplayName("CSRF: 쿠키(XSRF-TOKEN)로 준 토큰을 헤더(X-XSRF-TOKEN)로 돌려받아 비교한다")
	class Csrf {

		@Test
		@DisplayName("X1 로그인하지 않고 /me를 부르면 401이고, 응답에 JS가 읽을 수 있는 XSRF-TOKEN 쿠키가 온다")
		void tokenCookieOnUnauthorized() throws Exception {
			// 로그인 화면은 열릴 때 /me를 먼저 부른다. 여기서 받은 토큰을 로그인 요청 헤더에 붙인다.
			me(new MockHttpSession())
					.andExpect(status().isUnauthorized())
					.andExpect(cookie().exists(CSRF_COOKIE))
					.andExpect(cookie().httpOnly(CSRF_COOKIE, false));
		}

		@Test
		@DisplayName("X2 CSRF 헤더 없이 로그인하면 403 JSON이고, DB를 조회하지 않는다")
		void loginWithoutToken() throws Exception {
			mockMvc.perform(loginRequest(new MockHttpSession(), "900020", PASSWORD))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.status").value(403))
					.andExpect(jsonPath("$.message").value(CSRF_DENIED_MESSAGE))
					.andExpect(jsonPath("$.errors").isEmpty());

			verify(employeeMapper, never()).selectEmployee(any());
		}

		@Test
		@DisplayName("X3 화면과 같은 흐름: /me 응답의 쿠키 값을 X-XSRF-TOKEN 헤더에 넣어 로그인하면 200")
		void loginWithTokenFromCookie() throws Exception {
			MockHttpSession session = new MockHttpSession();
			Cookie token = me(session).andReturn().getResponse().getCookie(CSRF_COOKIE);
			assertThat(token).as("/me 응답에 XSRF-TOKEN 쿠키가 있어야 한다").isNotNull();

			// 브라우저는 쿠키를 자동으로 보내고, 화면의 JS는 쿠키 값을 읽어 헤더에 그대로 넣는다.
			mockMvc.perform(loginRequest(session, "900020", PASSWORD)
					.cookie(token)
					.header(CSRF_HEADER, token.getValue()))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.empNo").value("900020"));
		}

		@Test
		@DisplayName("X4 헤더의 토큰이 쿠키와 다르면 403 JSON")
		void wrongToken() throws Exception {
			mockMvc.perform(loginRequest(new MockHttpSession(), "900020", PASSWORD)
					.cookie(new Cookie(CSRF_COOKIE, "token-in-cookie"))
					.header(CSRF_HEADER, "other-token"))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.message").value(CSRF_DENIED_MESSAGE));
		}

		@Test
		@DisplayName("X5 로그인했어도 CSRF 헤더 없이 로그아웃하면 403이고, 세션은 그대로다")
		void logoutWithoutToken() throws Exception {
			MockHttpSession session = new MockHttpSession();
			login(session, "900020", PASSWORD).andExpect(status().isOk());

			mockMvc.perform(post(LOGOUT_URL).session(session))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.message").value(CSRF_DENIED_MESSAGE));

			me(session).andExpect(status().isOk());
		}
	}

	@Nested
	@DisplayName("CORS: 화면(localhost:5500)이 로그인 쿠키를 주고받을 수 있어야 한다")
	class Cors {

		@Test
		@DisplayName("C1 허용된 화면 주소의 사전 요청(preflight)에 그 주소와 쿠키 허용(credentials)을 돌려준다 (* 아님)")
		void allowedOrigin() throws Exception {
			mockMvc.perform(options(LOGIN_URL)
					.header("Origin", ALLOWED_ORIGIN)
					.header("Access-Control-Request-Method", "POST")
					.header("Access-Control-Request-Headers", "Content-Type"))
					.andExpect(status().isOk())
					.andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
					.andExpect(header().string("Access-Control-Allow-Credentials", "true"));
		}

		@Test
		@DisplayName("C2 허용되지 않은 주소의 사전 요청은 403")
		void otherOrigin() throws Exception {
			mockMvc.perform(options(LOGIN_URL)
					.header("Origin", "http://evil.example")
					.header("Access-Control-Request-Method", "POST"))
					.andExpect(status().isForbidden())
					.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
		}

		@Test
		@DisplayName("C3 127.0.0.1:5500은 허용 출처에서 뺐으므로 사전 요청을 거부한다 (403)")
		void loopbackIpOrigin() throws Exception {
			mockMvc.perform(options(LOGIN_URL)
					.header("Origin", "http://127.0.0.1:5500")
					.header("Access-Control-Request-Method", "POST"))
					.andExpect(status().isForbidden())
					.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
		}

		@Test
		@DisplayName("C4 사전 요청에서 X-XSRF-TOKEN 헤더를 허용한다 (화면이 이 헤더로 CSRF 토큰을 보낸다)")
		void allowCsrfHeader() throws Exception {
			mockMvc.perform(options(LOGIN_URL)
					.header("Origin", ALLOWED_ORIGIN)
					.header("Access-Control-Request-Method", "POST")
					.header("Access-Control-Request-Headers", "Content-Type, " + CSRF_HEADER))
					.andExpect(status().isOk())
					.andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase(CSRF_HEADER)));
		}
	}
}
