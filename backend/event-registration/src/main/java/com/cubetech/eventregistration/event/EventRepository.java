package com.cubetech.eventregistration.event;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, Long> {

	List<Event> findAllByTitle(String title);

	List<Event> findAllByOrderByStartsAtAsc();

	List<Event> findAllByStatusOrderByStartsAtAsc(EventStatus status);

	List<Event> findAllByStatusInOrderByStartsAtAsc(Collection<EventStatus> statuses);

	Optional<Event> findByIdAndStatus(Long id, EventStatus status);

	Optional<Event> findByIdAndStatusIn(Long id, Collection<EventStatus> statuses);

	@Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
	@Query("select event from Event event where event.id = :eventId")
	Optional<Event> findByIdForUpdate(@Param("eventId") Long eventId);

	@Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
	@Query("select event from Event event where event.id = :eventId and event.status = :status")
	Optional<Event> findByIdAndStatusForUpdate(
			@Param("eventId") Long eventId,
			@Param("status") EventStatus status);
}
