package com.hungryjjun.worklogapi.auth;

import java.util.ArrayList;
import java.util.List;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import jakarta.servlet.http.Cookie;

/**
 * 테스트 요청에 CSRF 토큰을 화면(worklog-web)과 같은 방식으로 붙인다.
 * XSRF-TOKEN 쿠키와, 같은 값의 X-XSRF-TOKEN 헤더를 함께 보낸다. 서버는 둘이 같은지 비교한다.
 *
 * Spring Security 테스트 도구의 csrf()를 쓰지 않는 이유:
 * csrf()는 테스트 컨텍스트 안의 CSRF 필터가 쓰는 토큰 저장소를 쿠키를 쓰지 않는 테스트용 저장소로 바꿔 놓는다.
 * 이 변경은 같은 컨텍스트를 쓰는 다른 테스트에도 남아서, "401 응답에 XSRF-TOKEN 쿠키가 온다"는 테스트가 실행 순서에 따라 실패했다.
 */
public final class CsrfTestSupport {

	public static final String COOKIE_NAME = "XSRF-TOKEN";
	public static final String HEADER_NAME = "X-XSRF-TOKEN";

	private static final String TOKEN = "test-xsrf-token";

	private CsrfTestSupport() {
	}

	// 사용 예: mockMvc.perform(post(URL).with(xsrfToken()))
	public static RequestPostProcessor xsrfToken() {
		return request -> {
			// 요청에 이미 있는 쿠키(세션 등)는 그대로 두고 XSRF-TOKEN 쿠키만 더한다.
			List<Cookie> cookies = new ArrayList<>();
			if (request.getCookies() != null) {
				cookies.addAll(List.of(request.getCookies()));
			}
			cookies.add(new Cookie(COOKIE_NAME, TOKEN));
			request.setCookies(cookies.toArray(Cookie[]::new));
			request.addHeader(HEADER_NAME, TOKEN);
			return request;
		};
	}
}
