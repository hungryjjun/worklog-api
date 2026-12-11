package com.hungryjjun.worklogapi.auth;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * 로그인, 지금 로그인한 사람 조회. 로그아웃은 Spring Security의 로그아웃 필터가 처리한다(SecurityConfig).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;
	private final SecurityContextRepository securityContextRepository;
	private final SecurityContextHolderStrategy securityContextHolderStrategy =
			SecurityContextHolder.getContextHolderStrategy();

	public AuthController(AuthService authService, SecurityContextRepository securityContextRepository) {
		this.authService = authService;
		this.securityContextRepository = securityContextRepository;
	}

	/*
	 * 로그인에 성공하면 "누가 로그인했는지(SecurityContext)"를 세션에 저장한다.
	 * 다음 요청부터는 브라우저가 세션 쿠키(JSESSIONID)를 보내고, Spring Security가 세션에서 꺼내 로그인 상태로 본다.
	 */
	@PostMapping("/login")
	public LoginUser login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		LoginUser user = authService.login(request.empNo(), request.password());

		// 세션 고정 공격 대비: 로그인 전부터 있던 세션이면 ID를 새로 바꾼다. 세션 내용은 그대로 옮겨진다.
		if (httpRequest.getSession(false) != null) {
			httpRequest.changeSessionId();
		}

		// 역할은 ROLE_ 접두어를 붙여 권한으로 둔다. 다음 이슈에서 hasRole("HR") 같은 규칙으로 쓴다.
		SecurityContext context = securityContextHolderStrategy.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))));
		securityContextHolderStrategy.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);

		return user;
	}

	// SecurityConfig에서 이 주소는 로그인해야만 들어오게 했으므로 user는 null이 아니다.
	@GetMapping("/me")
	public LoginUser me(@AuthenticationPrincipal LoginUser user) {
		return user;
	}
}
