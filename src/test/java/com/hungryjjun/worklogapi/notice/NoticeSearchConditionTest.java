package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

// 요청 값을 SQL 조건으로 바꾸는 규칙만 확인한다. Spring, DB 없이 실행한다.
class NoticeSearchConditionTest {

	private static NoticeSearchRequest request(LocalDate from, LocalDate to, String category, String searchType, String keyword) {
		return new NoticeSearchRequest(1, 20, from, to, category, searchType, keyword);
	}

	@Test
	@DisplayName("C1-1 to는 그날 끝까지 포함하도록 다음 날 0시 미만(toExclusive) 조건으로 바꾼다")
	void toExclusiveIsNextDay() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, LocalDate.of(2026, 11, 10), null, null, null));

		assertThat(cond.toExclusive()).isEqualTo(LocalDate.of(2026, 11, 11));
	}

	@Test
	@DisplayName("C1-2 연말 경계도 다음 날로 넘어간다 (12-31 → 다음 해 01-01)")
	void toExclusiveYearEnd() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, LocalDate.of(2026, 12, 31), null, null, null));

		assertThat(cond.toExclusive()).isEqualTo(LocalDate.of(2027, 1, 1));
	}

	@Test
	@DisplayName("C1-3 to가 없으면 toExclusive도 없다")
	void noTo() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, null, null));

		assertThat(cond.toExclusive()).isNull();
	}

	// CsvSource 값은 작은따옴표로 감싸야 앞뒤 공백·특수문자가 그대로 전달된다.
	@ParameterizedTest(name = "[{0}] → [{1}]")
	@CsvSource({
			"'100%',  '100!%'",
			"'a_b',   'a!_b'",
			"'wow!',  'wow!!'",
			"'!%_',   '!!!%!_'",
			"'C:\\temp', 'C:\\temp'"
	})
	@DisplayName("C2 LIKE 특수문자 %, _ 와 이스케이프 문자 ! 를 ! 로 이스케이프한다 (\\ 는 그대로)")
	void escapeKeyword(String keyword, String expected) {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", keyword));

		assertThat(cond.keywordPattern()).isEqualTo(expected);
	}

	@Test
	@DisplayName("C3 특수문자가 없는 검색어는 그대로 둔다")
	void plainKeyword() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", "정보보안교육"));

		assertThat(cond.keywordPattern()).isEqualTo("정보보안교육");
	}

	// 띄어쓰기를 신경 쓰지 않고 검색하도록, 검색어의 공백(띄어쓰기·줄바꿈·탭)을 모두 지운다.
	// SQL에서도 제목·본문의 공백을 지우고 비교하므로 "정보 보안 교육"과 "정보보안교육"이 서로 찾힌다.
	// 줄바꿈·탭은 CsvSource에 넣기 까다로워 ValueSource로 넣는다. 기대값은 모두 "정보보안교육"이다.
	@ParameterizedTest(name = "[{0}] → [정보보안교육]")
	@ValueSource(strings = {
			"정보 보안 교육",
			"정보보안 교육",
			"정보  보안   교육",
			"정보\n보안\r\n교육",
			"정보\t보안\t교육",
			// 전각 공백(U+3000): 한글 입력기나 문서에서 복사한 글에 섞인다.
			"정보　보안　교육",
			// 줄바꿈 없는 공백(U+00A0): 웹 화면(&nbsp;)에서 복사한 글에 섞인다.
			"정보 보안 교육"
	})
	@DisplayName("C6 검색어 가운데의 띄어쓰기·줄바꿈·탭을 모두 지운다")
	void removeWhitespace(String keyword) {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", keyword));

		assertThat(cond.keywordPattern()).isEqualTo("정보보안교육");
	}

	// 공백 제거와 특수문자 이스케이프를 함께 해도 이스케이프 규칙은 그대로여야 한다.
	@ParameterizedTest(name = "[{0}] → [{1}]")
	@CsvSource({
			"'100 %',     '100!%'",
			"'a _ b',     'a!_b'",
			"'wow !',     'wow!!'",
			"'! % _',     '!!!%!_'",
			"'C:\\ temp', 'C:\\temp'"
	})
	@DisplayName("C7 공백을 지운 뒤에도 %, _, ! 이스케이프는 그대로 한다")
	void removeWhitespaceAndEscape(String keyword, String expected) {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", keyword));

		assertThat(cond.keywordPattern()).isEqualTo(expected);
	}

	@Test
	@DisplayName("C8 공백을 지우고 남는 글자가 없으면 검색어 없음으로 본다 (LIKE '%%'로 전체가 검색되지 않도록)")
	void onlyNoBreakSpace() {
		// String.strip()은 U+00A0을 공백으로 보지 않아, 요청 단계에서 빈 값으로 걸러지지 않는다.
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", "  "));

		assertThat(cond.keywordPattern()).isNull();
	}

	@Test
	@DisplayName("C4 검색어가 없으면 keywordPattern도 없다")
	void noKeyword() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(request(null, null, null, "ALL", null));

		assertThat(cond.keywordPattern()).isNull();
	}

	@Test
	@DisplayName("C5 from, category, searchType은 그대로 전달한다")
	void passThrough() {
		NoticeSearchCondition cond = NoticeSearchCondition.of(
				request(LocalDate.of(2026, 1, 1), null, "IMPORTANT", "CONTENT", null));

		assertThat(cond.from()).isEqualTo(LocalDate.of(2026, 1, 1));
		assertThat(cond.category()).isEqualTo("IMPORTANT");
		assertThat(cond.searchType()).isEqualTo("CONTENT");
	}
}
