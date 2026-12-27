package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.hungryjjun.worklogapi.common.ConflictException;
import com.hungryjjun.worklogapi.common.PageResponse;

/**
 * 삭제한 공지가 모든 조회에서 빠지는지 로컬 MySQL로 확인한다. 끝나면 롤백되어 데이터가 남지 않는다.
 * Claude API는 호출하지 않는다. AI 기능은 AI가 쓰는 조회(getNoticeList, selectNotice)로 확인한다.
 */
@SpringBootTest(properties = "spring.ai.anthropic.api-key=test-dummy-key")
@Transactional
class NoticeDeleteDbTest {

	private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
	private static final LocalDateTime OLD_UPDATED_AT = LocalDateTime.of(2026, 2, 3, 4, 5, 6);
	// 로컬 DB에 있는 다른 공지가 검색에 섞이지 않도록 흔하지 않은 제목을 쓴다.
	private static final String TITLE = "삭제테스트QZX9";
	private static final Long MISSING_SEQ = 999_999_999_999L;

	@Autowired
	private NoticeService noticeService;

	@Autowired
	private NoticeMapper noticeMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private Long insertNotice() {
		jdbcTemplate.update("""
				INSERT INTO notice (category, title, content, view_cnt, create_emp_no, create_at)
				VALUES ('GENERAL', ?, '내용', 7, 'E001', ?)
				""", TITLE, CREATED_AT);
		return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	// 다른 사람(E002)이 예전에 삭제한 공지
	private Long insertDeletedNotice() {
		Long noticeSeq = insertNotice();
		jdbcTemplate.update("UPDATE notice SET del_yn = 'Y', update_emp_no = 'E002', update_at = ? WHERE notice_seq = ?",
				OLD_UPDATED_AT, noticeSeq);
		return noticeSeq;
	}

	// 삭제된 공지도 봐야 하므로 Mapper 대신 SQL로 직접 읽는다.
	private Map<String, Object> row(Long noticeSeq) {
		return jdbcTemplate.queryForMap(
				"SELECT title, view_cnt, del_yn, create_emp_no, update_emp_no, update_at FROM notice WHERE notice_seq = ?",
				noticeSeq);
	}

	private PageResponse<NoticeSummary> search() {
		return noticeService.getNoticeList(new NoticeSearchRequest(1, 20, null, null, null, "TITLE", TITLE));
	}

	@Test
	@DisplayName("E1 삭제하면 목록과 전체 건수에서 빠진다 (AI 찾기·AI 묻기도 같은 조회를 쓴다)")
	void hiddenFromListAndCount() {
		Long deleted = insertNotice();
		Long kept = insertNotice();
		assertThat(search().totalCount()).isEqualTo(2);

		noticeService.deleteNotices(List.of(deleted), "900021");

		PageResponse<NoticeSummary> result = search();
		assertThat(result.totalCount()).isEqualTo(1);
		assertThat(result.items()).extracting(NoticeSummary::noticeSeq).containsExactly(kept);
	}

	@Test
	@DisplayName("E2 삭제하면 상세와 AI 묻기의 본문 조회에서 빠지고, 조회수도 오르지 않는다")
	void hiddenFromDetail() {
		Long noticeSeq = insertNotice();

		noticeService.deleteNotices(List.of(noticeSeq), "900021");

		assertThat(noticeService.getNotice(noticeSeq)).isEmpty();
		assertThat(noticeMapper.selectNotice(noticeSeq)).isNull();
		assertThat(row(noticeSeq).get("view_cnt")).isEqualTo(7);
	}

	@Test
	@DisplayName("E3 삭제한 공지는 수정되지 않는다")
	void cannotUpdate() {
		Long noticeSeq = insertNotice();
		noticeService.deleteNotices(List.of(noticeSeq), "900021");

		assertThat(noticeService.updateNotice(noticeSeq, new NoticeUpdateRequest("새 제목", "새 내용"), "900020")).isEmpty();

		assertThat(row(noticeSeq).get("title")).isEqualTo(TITLE);
	}

	@Test
	@DisplayName("E4 방금 등록한 공지를 삭제하면 같은 내용으로 다시 등록할 수 있다 (중복 확인에서 빠진다)")
	void excludedFromDuplicateCheck() {
		NoticeCreateRequest request = new NoticeCreateRequest("GENERAL", TITLE, "내용");
		Long first = noticeService.createNotice(request, "900021");
		assertThatThrownBy(() -> noticeService.createNotice(request, "900021")).isInstanceOf(ConflictException.class);

		assertThat(noticeService.deleteNotices(List.of(first), "900021")).isEqualTo(1);

		assertThat(noticeService.createNotice(request, "900021")).isNotEqualTo(first);
	}

	@Test
	@DisplayName("E5 이미 삭제됐거나 없는 번호는 건너뛰고 나머지만 삭제한다. 이미 삭제된 공지의 수정자·수정일시는 그대로다")
	void skipDeletedAndMissing() {
		Long first = insertNotice();
		Long second = insertNotice();
		Long alreadyDeleted = insertDeletedNotice();
		Map<String, Object> before = row(alreadyDeleted);

		int count = noticeService.deleteNotices(List.of(first, alreadyDeleted, MISSING_SEQ, second), "900021");

		assertThat(count).isEqualTo(2);
		assertThat(row(first).get("del_yn")).isEqualTo("Y");
		assertThat(row(second).get("del_yn")).isEqualTo("Y");
		assertThat(row(alreadyDeleted)).isEqualTo(before);
	}

	@Test
	@DisplayName("E6 모두 건너뛰면 0을 반환한다")
	void allSkipped() {
		Long alreadyDeleted = insertDeletedNotice();

		assertThat(noticeService.deleteNotices(List.of(alreadyDeleted, MISSING_SEQ), "900021")).isZero();
	}

	@Test
	@DisplayName("E7 행은 남고 del_yn이 'Y'가 되며, 수정자는 로그인한 사용자 사번이고 수정일시가 채워진다")
	void softDelete() {
		Long noticeSeq = insertNotice();

		noticeService.deleteNotices(List.of(noticeSeq), "900021");

		Map<String, Object> row = row(noticeSeq);
		assertThat(row.get("del_yn")).isEqualTo("Y");
		assertThat(row.get("update_emp_no")).isEqualTo("900021");
		assertThat(row.get("update_at")).isNotNull();
		assertThat(row.get("create_emp_no")).isEqualTo("E001");
		assertThat(row.get("title")).isEqualTo(TITLE);
	}
}
