package com.hungryjjun.worklogapi.auth;

import java.io.Serializable;

/**
 * 로그인한 사람. 세션에 저장되고, 로그인·/me 응답으로도 그대로 나간다.
 * 비밀번호(해시)는 넣지 않는다. 세션에 저장되므로 Serializable이다.
 */
public record LoginUser(
		String empNo,
		String name,
		String role
) implements Serializable {
}
