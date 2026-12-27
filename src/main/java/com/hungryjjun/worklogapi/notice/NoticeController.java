package com.hungryjjun.worklogapi.notice;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hungryjjun.worklogapi.auth.LoginUser;
import com.hungryjjun.worklogapi.common.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/notices")
public class NoticeController {

	private final NoticeService noticeService;
	
	public NoticeController(NoticeService noticeService) {
		this.noticeService = noticeService;
	}
	
	@GetMapping
	public PageResponse<NoticeSummary> getNotices(@Valid @ModelAttribute NoticeSearchRequest request) {
		return noticeService.getNoticeList(request);
	}

	@GetMapping("/{noticeSeq}")
	public ResponseEntity<Notice> getNotice(@PathVariable Long noticeSeq) {
		return noticeService.getNotice(noticeSeq)
				.map(ResponseEntity::ok)
				.orElse(ResponseEntity.notFound().build());
	}
	
	// 등록 권한(HR·ADMIN)은 SecurityConfig에서 확인한다. 등록자는 세션의 로그인 사용자다.
	@PostMapping
	public ResponseEntity<Map<String, Long>> createNotice(@Valid @RequestBody NoticeCreateRequest request,
			@AuthenticationPrincipal LoginUser user) {
		Long noticeSeq = noticeService.createNotice(request, user.empNo());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("noticeSeq", noticeSeq));
	}

	// TODO(#12) 껍데기: Service를 아직 부르지 않는다.
	@PutMapping("/{noticeSeq}")
	public ResponseEntity<Notice> updateNotice(@PathVariable Long noticeSeq,
			@Valid @RequestBody NoticeUpdateRequest request, @AuthenticationPrincipal LoginUser user) {
		return ResponseEntity.ok().build();
	}
}
