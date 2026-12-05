package com.cubetech.eventregistration.audit;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

	@Query("SELECT a FROM AuditLog a JOIN FETCH a.staffUser ORDER BY a.createdAt DESC, a.id DESC")
	List<AuditLog> findRecentWithActor(Pageable pageable);

	@Query(
			value = "SELECT a FROM AuditLog a JOIN FETCH a.staffUser "
					+ "WHERE (:action IS NULL OR a.action = :action) "
					+ "AND (:searchPattern IS NULL "
					+ "OR LOWER(a.staffUser.name) LIKE :searchPattern "
					+ "OR LOWER(a.staffUser.username) LIKE :searchPattern "
					+ "OR LOWER(CONCAT(CAST(a.targetType AS string), ' #', CAST(a.targetId AS string))) LIKE :searchPattern "
					+ "OR LOWER(a.details) LIKE :searchPattern) "
					+ "ORDER BY a.createdAt DESC, a.id DESC",
			countQuery = "SELECT COUNT(a) FROM AuditLog a "
					+ "WHERE (:action IS NULL OR a.action = :action) "
					+ "AND (:searchPattern IS NULL "
					+ "OR LOWER(a.staffUser.name) LIKE :searchPattern "
					+ "OR LOWER(a.staffUser.username) LIKE :searchPattern "
					+ "OR LOWER(CONCAT(CAST(a.targetType AS string), ' #', CAST(a.targetId AS string))) LIKE :searchPattern "
					+ "OR LOWER(a.details) LIKE :searchPattern)")
	Page<AuditLog> findPagedWithActor(
			@Param("action") AuditAction action,
			@Param("searchPattern") String searchPattern,
			Pageable pageable);
}
