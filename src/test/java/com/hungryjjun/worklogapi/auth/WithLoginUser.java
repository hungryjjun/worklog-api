package com.hungryjjun.worklogapi.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.test.context.support.WithSecurityContext;

/**
 * 테스트를 "로그인한 상태"로 실행한다. 실제 로그인(AuthController)과 같은 LoginUser가 로그인 정보로 들어간다.
 * 테스트 클래스에 붙이면 안의 @Nested 클래스까지 모두 적용된다. 로그인하지 않은 경우는 @WithAnonymousUser로 덮어쓴다.
 * 기본값은 seed의 일반 사용자(900022, USER)다.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WithSecurityContext(factory = WithLoginUserSecurityContextFactory.class)
public @interface WithLoginUser {

	String empNo() default "900022";

	String name() default "일반사용자";

	String role() default "USER";
}
