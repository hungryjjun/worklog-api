package com.hungryjjun.worklogapi.notice;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * 목록 SQL(NoticeMapper.xml의 noticeSearchWhere)에 넘기는 검색 조건.
 * MyBatis는 record의 구성요소만 읽을 수 있으므로, SQL에 필요한 값은 여기서 모두 계산해 구성요소로 둔다.
 */
public record NoticeSearchCondition(
		LocalDate from,
		// to 다음 날 0시. create_at < toExclusive 로 비교해 to 날짜를 끝까지 포함한다.
		LocalDate toExclusive,
		String category,
		String searchType,
		// 공백을 모두 지우고 LIKE 특수문자를 이스케이프한 검색어. SQL에서 ESCAPE '!'와 함께 쓴다.
		// SQL도 제목·본문의 공백을 지우고 비교하므로, 띄어쓰기가 달라도 찾는다.
		String keywordPattern
) {

	// NoticeMapper.xml의 ESCAPE '!'와 같은 문자여야 한다.
	static final String LIKE_ESCAPE = "!";

	/*
	 * 공백 = 유니코드 White_Space(띄어쓰기, 줄바꿈, 탭, 전각 공백 U+3000, 줄바꿈 없는 공백 U+00A0 등).
	 * (?U)를 붙여야 \s가 유니코드 공백 전체가 된다. 없으면 ASCII 공백 6개만이다.
	 * NoticeMapper.xml의 REGEXP_REPLACE(..., '[[:space:]]', '')와 같은 범위여야 한다.
	 */
	private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s");

	public static NoticeSearchCondition of(NoticeSearchRequest request) {
		LocalDate toExclusive = (request.to() == null) ? null : request.to().plusDays(1);
		String keywordPattern = (request.keyword() == null) ? null : toKeywordPattern(request.keyword());

		return new NoticeSearchCondition(
				request.from(), toExclusive, request.category(), request.searchType(), keywordPattern);
	}

	private static String toKeywordPattern(String keyword) {
		String noSpace = WHITESPACE.matcher(keyword).replaceAll("");
		// String.strip()은 U+00A0을 공백으로 보지 않아 " "만 있는 검색어가 여기까지 올 수 있다.
		// 빈 패턴은 LIKE '%%'가 되어 전체가 검색되므로 검색어 없음으로 본다.
		return noSpace.isEmpty() ? null : escapeLike(noSpace);
	}

	// %, _ 를 일반 글자로 검색하도록 앞에 !를 붙인다.
	// 이스케이프 문자 ! 자체를 먼저 바꿔야, 뒤에서 붙인 !가 다시 치환되지 않는다.
	static String escapeLike(String keyword) {
		return keyword
				.replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE)
				.replace("%", LIKE_ESCAPE + "%")
				.replace("_", LIKE_ESCAPE + "_");
	}
}
