package com.hungryjjun.worklogapi.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 테스트 계정 seed(db/seed.sql)에 평문 비밀번호가 들어가지 않았는지 확인한다.
 * 회원가입 API가 없으므로 DB에 들어가는 비밀번호는 이 파일이 전부다. 파일만 읽고 DB는 쓰지 않는다.
 */
class SeedAccountTest {

	// Maven은 프로젝트 폴더에서 테스트를 실행하므로 상대 경로로 읽는다.
	private static final Path SEED = Path.of("db", "seed.sql");
	private static final String DEV_PASSWORD = "test1234";

	// BCrypt 해시 모양: $2a$(또는 2b, 2y) + 비용 2자리 + $ + 53자(salt 22 + 해시 31)
	private static final Pattern BCRYPT_HASH = Pattern.compile("'(\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53})'");

	private String sql;

	@BeforeEach
	void setUp() throws IOException {
		sql = Files.readString(SEED);
	}

	@Test
	@DisplayName("S1 테스트 계정 3개(900020 ADMIN, 900021 HR, 900022 USER)가 있다")
	void threeAccounts() {
		assertThat(sql).contains("'900020'", "'900021'", "'900022'", "'ADMIN'", "'HR'", "'USER'");
	}

	@Test
	@DisplayName("S2 비밀번호는 평문이 아니라 BCrypt 해시이고, 3개 모두 개발용 비밀번호와 일치한다")
	void passwordIsBcryptHash() {
		assertThat(sql).as("평문 비밀번호를 값으로 넣으면 안 된다").doesNotContain("'" + DEV_PASSWORD + "'");

		List<String> hashes = BCRYPT_HASH.matcher(sql).results().map(m -> m.group(1)).toList();
		assertThat(hashes).hasSize(3);

		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		for (String hash : hashes) {
			assertThat(encoder.matches(DEV_PASSWORD, hash)).as("해시 %s", hash).isTrue();
		}
	}

	@Test
	@DisplayName("S3 BCrypt 해시는 3개가 서로 다르다 (같은 비밀번호도 salt가 달라 해시가 달라진다)")
	void differentSalt() {
		Matcher matcher = BCRYPT_HASH.matcher(sql);
		List<String> hashes = matcher.results().map(m -> m.group(1)).toList();

		assertThat(hashes).hasSize(3).doesNotHaveDuplicates();
	}
}
