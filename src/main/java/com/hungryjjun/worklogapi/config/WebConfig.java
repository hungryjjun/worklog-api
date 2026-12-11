package com.hungryjjun.worklogapi.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
				.allowedOrigins("http://localhost:5500", "http://127.0.0.1:5500")
				.allowedMethods("GET", "POST", "PUT", "DELETE")
				// 로그인 세션 쿠키(JSESSIONID)를 주고받는다. 화면은 fetch에 credentials: 'include'를 붙여야 한다.
				// 이 설정은 허용 주소가 *이면 쓸 수 없으므로, 허용 주소는 위처럼 정확히 적는다.
				.allowCredentials(true);
	}
}
