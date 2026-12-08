package com.hungryjjun.worklogapi.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

	private final EmployeeMapper employeeMapper;
	private final PasswordEncoder passwordEncoder;

	public AuthService(EmployeeMapper employeeMapper, PasswordEncoder passwordEncoder) {
		this.employeeMapper = employeeMapper;
		this.passwordEncoder = passwordEncoder;
	}

	// TODO(#13) 껍데기
	public LoginUser login(String empNo, String password) {
		return null;
	}
}
