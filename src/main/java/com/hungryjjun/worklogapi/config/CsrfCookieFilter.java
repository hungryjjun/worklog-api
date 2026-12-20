package com.hungryjjun.worklogapi.config;

import java.io.IOException;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 모든 응답에 XSRF-TOKEN 쿠키가 실리도록 CSRF 토큰을 미리 꺼낸다. SecurityConfig에서 CsrfFilter 바로 뒤에 둔다.
 *
 * CSRF 토큰은 "누군가 꺼내 쓸 때" 처음 만들어지고, 그때 쿠키가 응답에 추가된다(지연 로딩).
 * 서버가 화면(HTML)을 그리지 않는 API라 토큰을 꺼내 쓰는 곳이 없어서, 그대로 두면 쿠키가 생기지 않는다.
 * 특히 로그인 화면이 처음 부르는 GET /api/auth/me는 401로 끝나므로, 이 필터가 없으면 로그인 요청에 붙일 토큰을 받을 수 없다.
 *
 * 이 필터는 로그인 확인(AuthorizationFilter)보다 앞에서 돌기 때문에, 401이 나기 전에 쿠키가 응답에 들어간다.
 * 쿠키가 이미 있으면 그 토큰을 그대로 쓰고 새 쿠키를 만들지 않는다.
 */
public class CsrfCookieFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
		if (csrfToken != null) {
			// 값을 쓰려는 것이 아니라, 꺼내는 순간 토큰이 만들어지고 쿠키가 응답에 추가된다.
			csrfToken.getToken();
		}
		filterChain.doFilter(request, response);
	}
}
