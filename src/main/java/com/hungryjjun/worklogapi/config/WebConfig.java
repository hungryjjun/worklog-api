package com.hungryjjun.worklogapi.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
				// 127.0.0.1:5500은 뺐다. API(localhost:8081)와 다른 사이트로 취급되어 브라우저가 세션·CSRF 쿠키를 보내지 않는다.
				.allowedOrigins("http://localhost:5500")
				.allowedMethods("GET", "POST", "PUT", "DELETE")
				// 허용 헤더는 지정하지 않아 기본값(모든 헤더)이다. CSRF 토큰 헤더 X-XSRF-TOKEN도 여기에 포함된다.
				// 로그인 세션 쿠키(JSESSIONID)를 주고받는다. 화면은 fetch에 credentials: 'include'를 붙여야 한다.
				// 이 설정은 허용 주소가 *이면 쓸 수 없으므로, 허용 주소는 위처럼 정확히 적는다.
				.allowCredentials(true);
	}
}
