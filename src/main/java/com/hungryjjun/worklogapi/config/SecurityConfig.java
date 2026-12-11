package com.hungryjjun.worklogapi.config;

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
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.hungryjjun.worklogapi.common.ErrorResponse;

import tools.jackson.databind.ObjectMapper;

/**
 * 로그인(세션) 보안 설정. (docs/decisions.md "로그인" 참고)
 * #13에서는 기존 API를 잠그지 않는다. 로그인이 필요한 곳은 /api/auth/me 하나뿐이다.
 */
@Configuration
public class SecurityConfig {

	static final String LOGIN_REQUIRED_MESSAGE = "로그인이 필요합니다.";

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http,
			SecurityContextRepository securityContextRepository, ObjectMapper objectMapper) throws Exception {
		http
				// TODO(다음 이슈): 화면을 바꿀 때 CSRF 대비를 함께 켠다. 지금 켜면 기존 POST API가 모두 403이 된다.
				.csrf(AbstractHttpConfigurer::disable)
				// WebConfig의 CORS 설정을 보안 필터에서도 쓴다. 로그인 확인보다 먼저 처리해야
				// 쿠키 없이 오는 사전 요청(preflight)이 401로 막히지 않는다.
				.cors(Customizer.withDefaults())
				// 로그인 정보는 세션에만 저장한다. AuthController도 같은 저장소를 쓴다.
				.securityContext(context -> context.securityContextRepository(securityContextRepository))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/api/auth/me").authenticated()
						.anyRequest().permitAll())
				// 로그인 화면으로 보내는 기본 동작 대신 JSON 401을 돌려준다.
				.exceptionHandling(e -> e.authenticationEntryPoint(loginRequired(objectMapper)))
				// 401 뒤에 원래 요청을 세션에 저장해 두는 기능. 화면 이동이 없는 API라 필요 없고, 쓸데없이 세션을 만든다.
				.requestCache(cache -> cache.disable())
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

	// 다른 오류와 같은 ErrorResponse 형식으로 401을 쓴다. 필터 단계라 GlobalExceptionHandler를 거치지 않는다.
	private static AuthenticationEntryPoint loginRequired(ObjectMapper objectMapper) {
		return (request, response, authException) -> {
			response.setStatus(HttpStatus.UNAUTHORIZED.value());
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.setCharacterEncoding("UTF-8");
			objectMapper.writeValue(response.getOutputStream(),
					new ErrorResponse(HttpStatus.UNAUTHORIZED.value(), LOGIN_REQUIRED_MESSAGE, List.of()));
		};
	}
}
