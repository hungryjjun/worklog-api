package com.hungryjjun.worklogapi.auth;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	// TODO(#13) 껍데기
	@PostMapping("/login")
	public LoginUser login(@RequestBody LoginRequest request) {
		return null;
	}

	// TODO(#13) 껍데기
	@GetMapping("/me")
	public LoginUser me() {
		return null;
	}
}
