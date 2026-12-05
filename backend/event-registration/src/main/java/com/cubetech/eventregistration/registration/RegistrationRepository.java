package com.cubetech.eventregistration.registration;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

	boolean existsByEvent_IdAndEmail(Long eventId, String email);

	boolean existsByEvent_IdAndEmailAndStatusIn(
			Long eventId,
			String email,
			Collection<RegistrationStatus> statuses);

	long countByEvent_Id(Long eventId);

	long countByEvent_IdAndStatus(Long eventId, RegistrationStatus status);

	long countByEvent_IdAndStatusIn(Long eventId, Collection<RegistrationStatus> statuses);

	List<Registration> findAllByEvent_IdOrderByRegisteredAtDesc(Long eventId);

	List<Registration> findAllByFullNameStartingWithOrderByIdAsc(String prefix);

	Optional<Registration> findFirstByEvent_IdAndStatusOrderByRegisteredAtAscIdAsc(
			Long eventId,
			RegistrationStatus status);

	@Query("select count(r) from Registration r "
			+ "where r.event.id = :eventId "
			+ "and r.status = com.cubetech.eventregistration.registration.RegistrationStatus.WAITLISTED "
			+ "and (r.registeredAt < :registeredAt "
			+ "or (r.registeredAt = :registeredAt and r.id < :registrationId))")
	long countWaitlistedAhead(
			@Param("eventId") Long eventId,
			@Param("registeredAt") Instant registeredAt,
			@Param("registrationId") Long registrationId);

	boolean existsByTicketCode(String ticketCode);

	Optional<Registration> findByTicketCode(String ticketCode);

	Optional<Registration> findByIdAndEvent_Id(Long id, Long eventId);

	@Query("select registration.event.id from Registration registration where registration.ticketCode = :ticketCode")
	Optional<Long> findEventIdByTicketCode(@Param("ticketCode") String ticketCode);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select registration from Registration registration "
			+ "where registration.event.id = :eventId and registration.ticketCode = :ticketCode")
	Optional<Registration> findByEventIdAndTicketCodeForUpdate(
			@Param("eventId") Long eventId,
			@Param("ticketCode") String ticketCode);
	@Query("select r.event.id as eventId, r.status as status, count(r) as total "
			+ "from Registration r group by r.event.id, r.status")
	List<EventStatusCount> countAllGroupedByEventAndStatus();

	@Query("select r.event.id as eventId, r.status as status, count(r) as total "
			+ "from Registration r where r.event.id = :eventId group by r.event.id, r.status")
	List<EventStatusCount> countGroupedByStatusForEvent(@Param("eventId") Long eventId);

	@Query("SELECT r FROM Registration r "
			+ "WHERE r.event.id = :eventId "
			+ "AND (:status IS NULL OR r.status = :status) "
			+ "AND (:searchPattern IS NULL "
			+ "OR LOWER(r.fullName) LIKE :searchPattern "
			+ "OR LOWER(r.email) LIKE :searchPattern "
			+ "OR LOWER(r.ticketCode) LIKE :searchPattern) "
			+ "ORDER BY r.registeredAt DESC, r.id DESC")
	Page<Registration> findPagedForEvent(
			@Param("eventId") Long eventId,
			@Param("status") RegistrationStatus status,
			@Param("searchPattern") String searchPattern,
			Pageable pageable);

	interface EventStatusCount {
		Long getEventId();

		RegistrationStatus getStatus();

		long getTotal();
	}
}
