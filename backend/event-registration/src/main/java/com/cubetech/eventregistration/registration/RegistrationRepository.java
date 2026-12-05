package com.cubetech.eventregistration.registration;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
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

	boolean existsByTicketCode(String ticketCode);

	Optional<Registration> findByTicketCode(String ticketCode);

	@Query("select registration.event.id from Registration registration where registration.ticketCode = :ticketCode")
	Optional<Long> findEventIdByTicketCode(@Param("ticketCode") String ticketCode);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select registration from Registration registration "
			+ "where registration.event.id = :eventId and registration.ticketCode = :ticketCode")
	Optional<Registration> findByEventIdAndTicketCodeForUpdate(
			@Param("eventId") Long eventId,
			@Param("ticketCode") String ticketCode);
}
