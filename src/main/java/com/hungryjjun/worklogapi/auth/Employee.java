package com.hungryjjun.worklogapi.auth;

/**
 * 사원 계정. employee 테이블 중 로그인에 필요한 컬럼만 담는다.
 * 부서·직급·직책·입사일, 생성·수정 정보는 쓰는 기능이 생길 때 추가한다.
 * 응답으로 내보내지 않는다(비밀번호 해시가 들어 있다). 응답은 LoginUser로 한다.
 */
public class Employee {

	private String empNo;
	private String empNm;
	// BCrypt 해시. 평문 비밀번호는 저장하지 않는다.
	private String password;
	// ADMIN, HR, USER
	private String role;
	// Y: 재직(로그인 가능), N: 퇴직 등(로그인 불가)
	private String useYn;

	public String getEmpNo() {
		return empNo;
	}

	public void setEmpNo(String empNo) {
		this.empNo = empNo;
	}

	public String getEmpNm() {
		return empNm;
	}

	public void setEmpNm(String empNm) {
		this.empNm = empNm;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getRole() {
		return role;
	}

	public void setRole(String role) {
		this.role = role;
	}

	public String getUseYn() {
		return useYn;
	}

	public void setUseYn(String useYn) {
		this.useYn = useYn;
	}
}
