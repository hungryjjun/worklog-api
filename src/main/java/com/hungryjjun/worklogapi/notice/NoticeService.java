package com.hungryjjun.worklogapi.notice;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hungryjjun.worklogapi.common.ConflictException;
import com.hungryjjun.worklogapi.common.PageResponse;

@Service
public class NoticeService {

	private static final String DUPLICATE_MESSAGE = "같은 내용의 공지가 방금 등록되었습니다. 잠시 후 다시 시도해 주세요.";

	private final NoticeMapper noticeMapper;
	
	public NoticeService(NoticeMapper noticeMapper) {
		this.noticeMapper = noticeMapper;
	}
	
	// 건수와 목록을 같은 읽기 전용 트랜잭션에서 조회해, 두 쿼리 사이의 등록·삭제로 결과가 어긋나지 않게 한다.
	@Transactional(readOnly = true)
	public PageResponse<NoticeSummary> getNoticeList(NoticeSearchRequest request) {
		// 조건 객체를 한 번만 만들어 건수와 목록에 똑같이 넘긴다.
		NoticeSearchCondition cond = NoticeSearchCondition.of(request);
		long totalCount = noticeMapper.countNoticeList(cond);

		// 0건이거나 요청한 페이지가 범위를 넘으면 결과가 빈 목록이므로 목록 쿼리를 생략한다.
		List<NoticeSummary> items = (request.offset() >= totalCount)
				? List.of()
				: noticeMapper.selectNoticeList(cond, request.size(), request.offset());

		return PageResponse.of(items, totalCount, request.page(), request.size());
	}
	
	// createEmpNo는 요청 본문이 아니라 세션의 로그인 사용자 사번이다(Controller가 넘긴다).
	public Long createNotice(NoticeCreateRequest request, String createEmpNo) {
		Notice notice = new Notice();
		notice.setCategory(request.category());
		notice.setTitle(request.title());
		notice.setContent(request.content());
		notice.setCreateEmpNo(createEmpNo);

		// 동시에 도착한 요청은 둘 다 통과할 수 있다 (docs/decisions.md 참고).
		if (noticeMapper.existsRecentDuplicate(notice)) {
			throw new ConflictException(DUPLICATE_MESSAGE);
		}

		noticeMapper.insertNotice(notice);
		return notice.getNoticeSeq();
	}

	// 수정하고 수정된 상세를 돌려준다. 없거나 삭제된 공지면 빈 값이다. updateEmpNo는 세션의 로그인 사용자 사번이다.
	@Transactional
	public Optional<Notice> updateNotice(Long noticeSeq, NoticeUpdateRequest request, String updateEmpNo) {
		Notice notice = new Notice();
		notice.setNoticeSeq(noticeSeq);
		notice.setTitle(request.title());
		notice.setContent(request.content());
		notice.setUpdateEmpNo(updateEmpNo);

		if (noticeMapper.updateNotice(notice) == 0) {
			return Optional.empty();
		}
		// getNotice()는 조회수를 올리므로 쓰지 않고 Mapper로 바로 조회한다.
		return Optional.ofNullable(noticeMapper.selectNotice(noticeSeq));
	}

	// 실제로 삭제한 건수를 돌려준다. 이미 삭제됐거나 없는 번호는 SQL 조건에서 걸러져 건수에 들어가지 않는다.
	public int deleteNotices(List<Long> noticeSeqs, String updateEmpNo) {
		return noticeMapper.deleteNotices(noticeSeqs, updateEmpNo);
	}

	@Transactional
	public Optional<Notice> getNotice(Long noticeSeq) {
		if (noticeMapper.updateViewCnt(noticeSeq) == 0) {
			return Optional.empty();
		}
		return Optional.ofNullable(noticeMapper.selectNotice(noticeSeq));
	}

}
