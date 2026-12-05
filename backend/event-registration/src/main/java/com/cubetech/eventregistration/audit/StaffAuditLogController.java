package com.cubetech.eventregistration.audit;

import java.util.List;

import com.cubetech.eventregistration.common.dto.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/audit-logs")
public class StaffAuditLogController {

	private final AuditLogService auditLogService;

	public StaffAuditLogController(AuditLogService auditLogService) {
		this.auditLogService = auditLogService;
	}

	@GetMapping(params = "!page")
	public List<AuditLogResponse> listAuditLogs(
			@RequestParam(defaultValue = "" + AuditLogService.DEFAULT_LIMIT) int limit) {
		return auditLogService.listRecent(limit);
	}

	@GetMapping(params = "page")
	public PageResponse<AuditLogResponse> listAuditLogsPaged(
			@RequestParam int page,
			@RequestParam(defaultValue = "25") int size,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) AuditAction action) {
		return auditLogService.listPaged(page, size, search, action);
	}
}
