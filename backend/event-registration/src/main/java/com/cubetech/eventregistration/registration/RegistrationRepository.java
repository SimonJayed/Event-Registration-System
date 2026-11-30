package com.cubetech.eventregistration.registration;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

	boolean existsByEvent_IdAndEmail(Long eventId, String email);

	long countByEvent_Id(Long eventId);

	long countByEvent_IdAndStatus(Long eventId, RegistrationStatus status);

	List<Registration> findAllByEvent_IdOrderByRegisteredAtDesc(Long eventId);

	boolean existsByTicketCode(String ticketCode);

	Optional<Registration> findByTicketCode(String ticketCode);
}
