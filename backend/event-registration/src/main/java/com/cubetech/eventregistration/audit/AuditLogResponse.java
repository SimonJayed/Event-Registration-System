package com.cubetech.eventregistration.audit;

import java.time.OffsetDateTime;

import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.staff.StaffUser;

public record AuditLogResponse(
		Long id,
		AuditAction action,
		AuditTargetType targetType,
		Long targetId,
		String details,
		ActorSummary actor,
		OffsetDateTime createdAt) {

	public record ActorSummary(Long id, String name, String username, String role) {
	}

	public static AuditLogResponse from(AuditLog auditLog) {
		StaffUser actor = auditLog.getStaffUser();
		return new AuditLogResponse(
				auditLog.getId(),
				auditLog.getAction(),
				auditLog.getTargetType(),
				auditLog.getTargetId(),
				auditLog.getDetails(),
				new ActorSummary(actor.getId(), actor.getName(), actor.getUsername(), actor.getRole()),
				ApiTime.inManila(auditLog.getCreatedAt()));
	}
}
