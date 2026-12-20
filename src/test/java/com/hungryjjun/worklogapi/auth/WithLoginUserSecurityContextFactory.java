package com.hungryjjun.worklogapi.auth;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

// @WithLoginUser의 값으로 로그인 정보를 만든다. AuthController.login()이 세션에 넣는 것과 같은 모양이다.
public class WithLoginUserSecurityContextFactory implements WithSecurityContextFactory<WithLoginUser> {

	@Override
	public SecurityContext createSecurityContext(WithLoginUser annotation) {
		LoginUser user = new LoginUser(annotation.empNo(), annotation.name(), annotation.role());

		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				user, null, List.of(new SimpleGrantedAuthority("ROLE_" + annotation.role()))));
		return context;
	}
}
