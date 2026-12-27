package com.hungryjjun.worklogapi.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hungryjjun.worklogapi.common.ConflictException;
import com.hungryjjun.worklogapi.common.PageResponse;

// Spring 없이 Service만 테스트한다. Mapper는 Mockito mock으로 대체한다.
@ExtendWith(MockitoExtension.class)
class NoticeServiceTest {

	@Mock
	private NoticeMapper noticeMapper;

	private NoticeService noticeService;

	private final NoticeCreateRequest request = new NoticeCreateRequest("GENERAL", "제목", "내용");
	// 등록자 사번은 요청 본문이 아니라 로그인 사용자에서 온다(Controller가 넘긴다).
	private static final String LOGIN_EMP_NO = "E001";

	@BeforeEach
	void setUp() {
		noticeService = new NoticeService(noticeMapper);
	}

	// 검색 조건 없이 page, size만 지정한 요청
	private static NoticeSearchRequest pageRequest(Integer page, Integer size) {
		return new NoticeSearchRequest(page, size, null, null, null, null, null);
	}

	@Nested
	@DisplayName("목록 조회 페이징")
	class GetNoticeList {

		private final NoticeSummary summary =
				new NoticeSummary(1L, "GENERAL", "제목", 0, "E001", LocalDateTime.of(2026, 11, 13, 9, 0));

		@Test
		@DisplayName("L1 page와 size로 offset을 계산해 Mapper에 전달한다 (page=3, size=20 → offset 40)")
		void passOffset() {
			given(noticeMapper.countNoticeList(any())).willReturn(235L);
			given(noticeMapper.selectNoticeList(any(), eq(20), eq(40L))).willReturn(List.of(summary));

			PageResponse<NoticeSummary> response = noticeService.getNoticeList(pageRequest(3, 20));

			verify(noticeMapper).selectNoticeList(any(), eq(20), eq(40L));
			assertThat(response.items()).containsExactly(summary);
			assertThat(response.totalCount()).isEqualTo(235);
			assertThat(response.page()).isEqualTo(3);
			assertThat(response.size()).isEqualTo(20);
			assertThat(response.totalPages()).isEqualTo(12);
		}

		@Test
		@DisplayName("L2 0건이면 목록 쿼리를 실행하지 않고 빈 목록, 0페이지를 반환한다")
		void zeroCount() {
			given(noticeMapper.countNoticeList(any())).willReturn(0L);

			PageResponse<NoticeSummary> response = noticeService.getNoticeList(pageRequest(null, null));

			verify(noticeMapper, never()).selectNoticeList(any(), anyInt(), anyLong());
			assertThat(response.items()).isEmpty();
			assertThat(response.totalPages()).isZero();
			assertThat(response.page()).isEqualTo(1);
			assertThat(response.size()).isEqualTo(20);
		}

		@Test
		@DisplayName("L3 전체 페이지보다 큰 page면 목록 쿼리 없이 빈 목록과 정상 메타정보를 반환한다")
		void pageBeyondTotal() {
			given(noticeMapper.countNoticeList(any())).willReturn(235L);

			PageResponse<NoticeSummary> response = noticeService.getNoticeList(pageRequest(99, 20));

			verify(noticeMapper, never()).selectNoticeList(any(), anyInt(), anyLong());
			assertThat(response.items()).isEmpty();
			assertThat(response.totalCount()).isEqualTo(235);
			assertThat(response.page()).isEqualTo(99);
			assertThat(response.totalPages()).isEqualTo(12);
		}

		@Test
		@DisplayName("L4 마지막 페이지는 목록 쿼리를 실행한다 (235건, page=12 → offset 220)")
		void lastPage() {
			given(noticeMapper.countNoticeList(any())).willReturn(235L);
			given(noticeMapper.selectNoticeList(any(), eq(20), eq(220L))).willReturn(List.of(summary));

			PageResponse<NoticeSummary> response = noticeService.getNoticeList(pageRequest(12, 20));

			assertThat(response.items()).hasSize(1);
		}

		@Test
		@DisplayName("L5 검색 조건을 변환해 건수와 목록 쿼리에 같은 조건 객체로 전달한다")
		void sameConditionForCountAndList() {
			NoticeSearchRequest searchRequest = new NoticeSearchRequest(
					1, 20, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 10), "HR", "TITLE", "100%");
			given(noticeMapper.countNoticeList(any())).willReturn(3L);
			given(noticeMapper.selectNoticeList(any(), eq(20), eq(0L))).willReturn(List.of(summary));

			PageResponse<NoticeSummary> response = noticeService.getNoticeList(searchRequest);

			ArgumentCaptor<NoticeSearchCondition> countCaptor = ArgumentCaptor.forClass(NoticeSearchCondition.class);
			ArgumentCaptor<NoticeSearchCondition> listCaptor = ArgumentCaptor.forClass(NoticeSearchCondition.class);
			verify(noticeMapper).countNoticeList(countCaptor.capture());
			verify(noticeMapper).selectNoticeList(listCaptor.capture(), eq(20), eq(0L));

			assertThat(listCaptor.getValue()).isSameAs(countCaptor.getValue());
			NoticeSearchCondition cond = countCaptor.getValue();
			assertThat(cond.from()).isEqualTo(LocalDate.of(2026, 1, 1));
			assertThat(cond.toExclusive()).isEqualTo(LocalDate.of(2026, 11, 11));
			assertThat(cond.category()).isEqualTo("HR");
			assertThat(cond.searchType()).isEqualTo("TITLE");
			assertThat(cond.keywordPattern()).isEqualTo("100!%");

			assertThat(response.totalCount()).isEqualTo(3);
			assertThat(response.totalPages()).isEqualTo(1);
		}
	}

	@Test
	@DisplayName("X10 삭제할 번호와 로그인 사용자 사번을 Mapper에 넘기고, 삭제된 건수를 반환한다")
	void deleteNotices() {
		given(noticeMapper.deleteNotices(List.of(137L, 136L), "900021")).willReturn(2);

		assertThat(noticeService.deleteNotices(List.of(137L, 136L), "900021")).isEqualTo(2);
	}

	@Nested
	@DisplayName("공지 수정 (#12)")
	class UpdateNotice {

		private final NoticeUpdateRequest updateRequest = new NoticeUpdateRequest("새 제목", "새 내용");

		@Test
		@DisplayName("M1 번호, 제목, 내용, 수정자를 Mapper에 넘기고 다시 조회한 공지를 반환한다 (조회수는 올리지 않는다)")
		void updateAndReturnDetail() {
			Notice saved = new Notice();
			given(noticeMapper.updateNotice(any(Notice.class))).willReturn(1);
			given(noticeMapper.selectNotice(5L)).willReturn(saved);

			Optional<Notice> result = noticeService.updateNotice(5L, updateRequest, "900021");

			assertThat(result).containsSame(saved);
			ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
			verify(noticeMapper).updateNotice(captor.capture());
			assertThat(captor.getValue().getNoticeSeq()).isEqualTo(5L);
			assertThat(captor.getValue().getTitle()).isEqualTo("새 제목");
			assertThat(captor.getValue().getContent()).isEqualTo("새 내용");
			assertThat(captor.getValue().getUpdateEmpNo()).isEqualTo("900021");
			verify(noticeMapper, never()).updateViewCnt(anyLong());
		}

		@Test
		@DisplayName("M2 수정된 행이 없으면 다시 조회하지 않고 빈 값을 반환한다")
		void notFound() {
			given(noticeMapper.updateNotice(any(Notice.class))).willReturn(0);

			Optional<Notice> result = noticeService.updateNotice(999L, updateRequest, "900021");

			assertThat(result).isEmpty();
			verify(noticeMapper, never()).selectNotice(anyLong());
		}
	}

	@Nested
	@DisplayName("공지 등록 중복 방지")
	class CreateNoticeDuplicate {

		@Test
		@DisplayName("S1 중복이 없으면 등록하고 발급된 noticeSeq를 반환한다")
		void createWhenNoDuplicate() {
			given(noticeMapper.existsRecentDuplicate(any(Notice.class))).willReturn(false);
			// MyBatis의 useGeneratedKeys + keyProperty가 PK를 채워 주는 동작을 흉내 낸다.
			given(noticeMapper.insertNotice(any(Notice.class))).willAnswer(invocation -> {
				Notice notice = invocation.getArgument(0);
				notice.setNoticeSeq(10L);
				return 1;
			});

			Long noticeSeq = noticeService.createNotice(request, LOGIN_EMP_NO);

			assertThat(noticeSeq).isEqualTo(10L);
			verify(noticeMapper).insertNotice(any(Notice.class));
		}

		@Test
		@DisplayName("S2 중복이 있으면 ConflictException을 던지고 등록하지 않는다")
		void rejectWhenDuplicate() {
			given(noticeMapper.existsRecentDuplicate(any(Notice.class))).willReturn(true);

			assertThatThrownBy(() -> noticeService.createNotice(request, LOGIN_EMP_NO))
					.isInstanceOf(ConflictException.class)
					.hasMessage("같은 내용의 공지가 방금 등록되었습니다. 잠시 후 다시 시도해 주세요.");

			verify(noticeMapper, never()).insertNotice(any(Notice.class));
		}

		@Test
		@DisplayName("S3 중복 조회에 작성자 사번, 제목, 내용을 그대로 전달한다")
		void passRequestValuesToDuplicateCheck() {
			given(noticeMapper.existsRecentDuplicate(any(Notice.class))).willReturn(false);

			noticeService.createNotice(request, LOGIN_EMP_NO);

			ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
			verify(noticeMapper).existsRecentDuplicate(captor.capture());
			Notice checked = captor.getValue();
			assertThat(checked.getCreateEmpNo()).isEqualTo("E001");
			assertThat(checked.getTitle()).isEqualTo("제목");
			assertThat(checked.getContent()).isEqualTo("내용");
		}

		@Test
		@DisplayName("S4 인자로 받은 로그인 사용자 사번을 등록자(create_emp_no)로 저장한다")
		void saveLoginEmpNoAsCreator() {
			given(noticeMapper.existsRecentDuplicate(any(Notice.class))).willReturn(false);

			noticeService.createNotice(request, "900021");

			// 실제 INSERT는 MyBatis가 하므로, Mapper에 넘긴 Notice의 값까지만 확인한다.
			ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
			verify(noticeMapper).insertNotice(captor.capture());
			assertThat(captor.getValue().getCreateEmpNo()).isEqualTo("900021");
		}
	}
}
