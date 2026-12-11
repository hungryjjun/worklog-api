package com.hungryjjun.worklogapi.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.hungryjjun.worklogapi.common.UnauthorizedException;

@Service
public class AuthService {

	// 사번이 틀려도, 비밀번호가 틀려도, 재직 중이 아니어도 같은 문구다. 어느 쪽이 틀렸는지 알려 주면 있는 사번을 알아낼 수 있다.
	static final String LOGIN_FAILED_MESSAGE = "사번 또는 비밀번호가 올바르지 않습니다.";

	private static final String EMPLOYED = "Y";

	private final EmployeeMapper employeeMapper;
	private final PasswordEncoder passwordEncoder;

	/*
	 * 없는 사번일 때 비교에 쓰는 해시. 없는 사번이라고 바로 실패하면 BCrypt 비교(약 0.1초)를 건너뛰어 응답이 눈에 띄게 빨라진다.
	 * 그 시간 차이로 "있는 사번"을 알아낼 수 있으므로, 없는 사번이어도 비교를 한 번 한다.
	 */
	private final String dummyHash;

	public AuthService(EmployeeMapper employeeMapper, PasswordEncoder passwordEncoder) {
		this.employeeMapper = employeeMapper;
		this.passwordEncoder = passwordEncoder;
		this.dummyHash = passwordEncoder.encode("no-such-employee");
	}

	public LoginUser login(String empNo, String password) {
		Employee employee = employeeMapper.selectEmployee(empNo);
		if (employee == null) {
			passwordEncoder.matches(password, dummyHash);
			throw new UnauthorizedException(LOGIN_FAILED_MESSAGE);
		}

		// 비밀번호를 먼저 비교한다. 재직 여부를 먼저 보고 바로 실패하면 위와 같은 시간 차이가 생긴다.
		boolean passwordMatches = passwordEncoder.matches(password, employee.getPassword());
		if (!passwordMatches || !EMPLOYED.equals(employee.getUseYn())) {
			throw new UnauthorizedException(LOGIN_FAILED_MESSAGE);
		}
		return new LoginUser(employee.getEmpNo(), employee.getEmpNm(), employee.getRole());
	}
}
