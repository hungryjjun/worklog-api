package com.hungryjjun.worklogapi.config;

import java.io.IOException;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.hungryjjun.worklogapi.common.ErrorResponse;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * 로그인(세션)과 CSRF 보안 설정. (docs/decisions.md "로그인" 참고)
 * 로그인 요청만 로그인 없이 쓸 수 있고, 나머지 API는 모두 로그인해야 쓸 수 있다.
 * 공지 등록, 수정, 삭제는 HR·ADMIN만 할 수 있다.
 */
@Configuration
public class SecurityConfig {

	static final String LOGIN_REQUIRED_MESSAGE = "로그인이 필요합니다.";
	static final String CSRF_DENIED_MESSAGE = "요청이 거부되었습니다. 새로고침 후 다시 시도해 주세요.";
	static final String FORBIDDEN_MESSAGE = "권한이 없습니다.";

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http,
			SecurityContextRepository securityContextRepository, ObjectMapper objectMapper) throws Exception {
		http
				/*
				 * CSRF: 쿠키(XSRF-TOKEN)로 토큰을 주고, 화면이 요청 헤더(X-XSRF-TOKEN)로 돌려보내면 비교한다.
				 * spa()는 HttpOnly를 끈 쿠키 저장소(화면 JS가 쿠키를 읽어야 하므로)와, 헤더의 토큰 값을 그대로 비교하는 처리를 설정한다.
				 * 검사 대상은 기본값대로 GET, HEAD, OPTIONS, TRACE를 뺀 요청(POST, PUT, DELETE 등)이다. 로그인·로그아웃도 포함된다.
				 */
				.csrf(csrf -> csrf.spa())
				// spa()는 토큰을 미리 만들지 않으므로, 모든 응답(401 포함)에 쿠키가 실리도록 토큰을 꺼내는 필터를 붙인다.
				.addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
				// WebConfig의 CORS 설정을 보안 필터에서도 쓴다. 로그인 확인보다 먼저 처리해야
				// 쿠키 없이 오는 사전 요청(preflight)이 401로 막히지 않는다.
				.cors(Customizer.withDefaults())
				// 로그인 정보는 세션에만 저장한다. AuthController도 같은 저장소를 쓴다.
				.securityContext(context -> context.securityContextRepository(securityContextRepository))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
						// 공지 등록은 HR·ADMIN만 한다. 규칙은 위에서부터 처음 맞는 것 하나만 적용되므로 anyRequest()보다 앞에 둔다.
						// 경로가 정확히 같을 때만 맞아서 /api/notices/ai-search, ai-answer는 해당하지 않는다.
						// hasAnyRole("HR")은 권한 "ROLE_HR"을 찾는다(로그인 때 역할에 ROLE_을 붙여 저장했다).
						.requestMatchers(HttpMethod.POST, "/api/notices").hasAnyRole("HR", "ADMIN")
						// 공지 수정과 삭제도 HR·ADMIN만 한다. 삭제는 번호를 쿼리 파라미터로 받으므로 경로가 등록과 같다.
						.requestMatchers(HttpMethod.PUT, "/api/notices/{noticeSeq}").hasAnyRole("HR", "ADMIN")
						.requestMatchers(HttpMethod.DELETE, "/api/notices").hasAnyRole("HR", "ADMIN")
						.anyRequest().authenticated())
				.exceptionHandling(e -> e
						// 로그인 화면으로 보내는 기본 동작 대신 JSON 401을 돌려준다.
						.authenticationEntryPoint(loginRequired(objectMapper))
						// CSRF 실패와 권한 부족을 JSON 403으로 돌려준다. CsrfFilter도 이 처리기를 쓴다.
						.accessDeniedHandler(accessDenied(objectMapper)))
				// 401 뒤에 원래 요청을 세션에 저장해 두는 기능. 화면 이동이 없는 API라 필요 없고, 쓸데없이 세션을 만든다.
				.requestCache(cache -> cache.disable())
				/*
				 * 로그아웃은 로그인 확인보다 앞의 필터에서 처리된다. 그래서 로그인하지 않고 불러도 204다(지울 세션이 없을 뿐 위험하지 않다).
				 * CSRF 검사는 로그아웃 필터보다 앞이라 그대로 적용된다.
				 */
				.logout(logout -> logout
						.logoutRequestMatcher(PathPatternRequestMatcher.withDefaults()
								.matcher(HttpMethod.POST, "/api/auth/logout"))
						// 세션 삭제와 로그인 정보 지우기는 기본으로 한다. 브라우저의 세션 쿠키도 지운다.
						.deleteCookies("JSESSIONID")
						.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
				// Spring Security 기본 로그인 화면과 Basic 인증은 쓰지 않는다. 로그인은 AuthController가 한다.
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable);
		return http.build();
	}

	@Bean
	public SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	// 필터 단계의 오류라 GlobalExceptionHandler를 거치지 않는다. 그래서 같은 ErrorResponse 형식을 여기서 직접 쓴다.
	private static AuthenticationEntryPoint loginRequired(ObjectMapper objectMapper) {
		return (request, response, authException) ->
				writeError(response, objectMapper, HttpStatus.UNAUTHORIZED, LOGIN_REQUIRED_MESSAGE);
	}

	/*
	 * 403은 두 곳에서 난다. 예외 종류로 문구를 나눈다.
	 * - CsrfFilter: 토큰이 없거나(MissingCsrfTokenException) 틀리면(InvalidCsrfTokenException) 둘 다 CsrfException이다.
	 * - 권한 확인(AuthorizationFilter): 역할이 모자라면 AuthorizationDeniedException이다.
	 * CsrfFilter가 권한 확인보다 앞이라, 토큰이 없으면 역할과 관계없이 CSRF 문구가 나간다.
	 */
	private static AccessDeniedHandler accessDenied(ObjectMapper objectMapper) {
		return (request, response, accessDeniedException) -> {
			String message = (accessDeniedException instanceof CsrfException)
					? CSRF_DENIED_MESSAGE
					: FORBIDDEN_MESSAGE;
			writeError(response, objectMapper, HttpStatus.FORBIDDEN, message);
		};
	}

	private static void writeError(HttpServletResponse response, ObjectMapper objectMapper, HttpStatus status,
			String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(status.value(), message, List.of()));
	}
}
