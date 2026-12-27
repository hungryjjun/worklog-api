package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공지 수정 SQL이 고칠 컬럼만 바꾸는지 로컬 MySQL로 확인한다. Mapper를 mock으로 바꾸면 SQL이 실행되지 않아 확인할 수 없다.
 * 테스트 클래스에 @Transactional을 붙이면 각 테스트가 끝날 때 롤백되어 데이터가 남지 않는다(notice_seq 번호만 건너뛴다).
 * Claude API는 호출하지 않으므로 더미 키를 넣는다.
 */
@SpringBootTest(properties = "spring.ai.anthropic.api-key=test-dummy-key")
@Transactional
class NoticeUpdateDbTest {

	private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
	private static final NoticeUpdateRequest REQUEST = new NoticeUpdateRequest("새 제목", "새 내용");

	@Autowired
	private NoticeService noticeService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	// 등록일시와 조회수를 직접 정해야 하므로 등록 API 대신 SQL로 넣는다.
	private Long insertNotice(String delYn) {
		jdbcTemplate.update("""
				INSERT INTO notice (category, title, content, view_cnt, del_yn, create_emp_no, create_at)
				VALUES ('IMPORTANT', '옛 제목', '옛 내용', 7, ?, 'E001', ?)
				""", delYn, CREATED_AT);
		return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	@Test
	@DisplayName("D1 수정하면 제목·내용·수정자가 바뀌고 수정일시가 채워진다")
	void updateTitleAndContent() {
		Long noticeSeq = insertNotice("N");

		Optional<Notice> result = noticeService.updateNotice(noticeSeq, REQUEST, "900021");

		assertThat(result).isPresent();
		Notice updated = result.get();
		assertThat(updated.getNoticeSeq()).isEqualTo(noticeSeq);
		assertThat(updated.getTitle()).isEqualTo("새 제목");
		assertThat(updated.getContent()).isEqualTo("새 내용");
		assertThat(updated.getUpdateEmpNo()).isEqualTo("900021");
		assertThat(updated.getUpdateAt()).isAfter(CREATED_AT);
	}

	@Test
	@DisplayName("D2 수정해도 등록자, 등록일시, 조회수, 구분은 그대로다")
	void keepOtherColumns() {
		Long noticeSeq = insertNotice("N");

		Optional<Notice> result = noticeService.updateNotice(noticeSeq, REQUEST, "900021");

		assertThat(result).isPresent();
		Notice updated = result.get();
		assertThat(updated.getCreateEmpNo()).isEqualTo("E001");
		assertThat(updated.getCreateAt()).isEqualTo(CREATED_AT);
		assertThat(updated.getViewCnt()).isEqualTo(7);
		assertThat(updated.getCategory()).isEqualTo("IMPORTANT");
	}

	@Test
	@DisplayName("D3 삭제된 공지는 수정하지 않고 빈 값을 반환한다")
	void deletedNotice() {
		Long noticeSeq = insertNotice("Y");

		Optional<Notice> result = noticeService.updateNotice(noticeSeq, REQUEST, "900021");

		assertThat(result).isEmpty();
		String title = jdbcTemplate.queryForObject(
				"SELECT title FROM notice WHERE notice_seq = ?", String.class, noticeSeq);
		assertThat(title).isEqualTo("옛 제목");
	}
}
