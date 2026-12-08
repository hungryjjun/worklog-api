package com.hungryjjun.worklogapi.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.hungryjjun.worklogapi.config.SecurityConfig;

/**
 * 웹 계층 + 운영과 같은 보안 설정(SecurityConfig) + 실제 AuthService로 테스트한다.
 * DB 대신 EmployeeMapper만 mock이다. 그래서 "틀린 비밀번호, 없는 사번, 사용 안 함"을 HTTP 응답까지 이어서 확인할 수 있다.
 * 세션은 MockHttpSession 하나를 여러 요청에 넘겨, 브라우저가 같은 쿠키로 요청을 이어 보내는 상황을 흉내 낸다.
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

	private ResultActions login(MockHttpSession session, String empNo, String password) throws Exception {
		return mockMvc.perform(post(LOGIN_URL)
				.session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"empNo": "%s", "password": "%s"}
						""".formatted(empNo, password)));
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

			mockMvc.perform(post(LOGOUT_URL).session(session))
					.andExpect(status().isNoContent());

			assertThat(session.isInvalid()).as("세션이 삭제되어야 한다").isTrue();
			me(session).andExpect(status().isUnauthorized());
		}

		@Test
		@DisplayName("O2 로그인하지 않고 로그아웃해도 204 (여러 번 눌러도 같은 결과)")
		void logoutWithoutLogin() throws Exception {
			mockMvc.perform(post(LOGOUT_URL).session(new MockHttpSession()))
					.andExpect(status().isNoContent());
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
	}
}
