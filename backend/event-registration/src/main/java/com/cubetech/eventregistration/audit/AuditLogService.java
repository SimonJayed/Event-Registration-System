package com.cubetech.eventregistration.audit;

import java.util.List;
import java.util.Locale;

import com.cubetech.eventregistration.common.dto.PageResponse;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

	static final int DEFAULT_LIMIT = 50;
	static final int MAX_LIMIT = 100;

	private final AuditLogRepository auditLogRepository;
	private final StaffUserRepository staffUserRepository;

	public AuditLogService(AuditLogRepository auditLogRepository, StaffUserRepository staffUserRepository) {
		this.auditLogRepository = auditLogRepository;
		this.staffUserRepository = staffUserRepository;
	}

	/**
	 * Must join the caller's active transaction so failed mutations roll back their audit entry.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditAction action, AuditTargetType targetType, Long targetId, String details) {
		StaffUser actor = resolveAuthenticatedStaff();
		auditLogRepository.save(new AuditLog(actor, action, targetType, targetId, details));
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void record(
			StaffUser actor,
			AuditAction action,
			AuditTargetType targetType,
			Long targetId,
			String details) {
		auditLogRepository.save(new AuditLog(actor, action, targetType, targetId, details));
	}

	@Transactional(readOnly = true)
	public List<AuditLogResponse> listRecent(int requestedLimit) {
		int boundedLimit = Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
		return auditLogRepository.findRecentWithActor(PageRequest.of(0, boundedLimit)).stream()
				.map(AuditLogResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public PageResponse<AuditLogResponse> listPaged(
			int requestedPage,
			int requestedSize,
			String search,
			AuditAction action) {
		int safePage = Math.max(0, requestedPage);
		int safeSize = Math.max(1, Math.min(requestedSize, MAX_LIMIT));
		String pattern = (search == null || search.isBlank())
				? null
				: "%" + search.strip().toLowerCase(Locale.ROOT) + "%";
		return PageResponse.from(
				auditLogRepository.findPagedWithActor(action, pattern, PageRequest.of(safePage, safeSize))
						.map(AuditLogResponse::from));
	}

	private StaffUser resolveAuthenticatedStaff() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
			throw new IllegalStateException("Authenticated staff account is unavailable.");
		}
		return staffUserRepository.findByUsername(authentication.getName())
				.orElseThrow(() -> new IllegalStateException("Authenticated staff account is unavailable."));
	}
}
