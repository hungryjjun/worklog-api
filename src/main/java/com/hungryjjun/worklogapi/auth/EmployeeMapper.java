package com.hungryjjun.worklogapi.auth;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EmployeeMapper {

	// 사용 여부와 관계없이 사번으로 조회한다. 사용 여부 판단은 AuthService가 한다.
	Employee selectEmployee(String empNo);
}
