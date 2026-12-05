package com.cubetech.eventregistration.event;

import java.time.Instant;
import java.util.List;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.event.dto.EventDetailResponse;
import com.cubetech.eventregistration.event.dto.EventListItemResponse;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;

	public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
	}

	@Transactional(readOnly = true)
	public List<EventListItemResponse> listPublishedEvents() {
		return eventRepository.findAllByStatusAndStartsAtAfterOrderByStartsAtAsc(
				EventStatus.PUBLISHED,
				Instant.now())
				.stream()
				.map(event -> {
					long registeredCount = registrationRepository.countByEvent_IdAndStatusIn(
							event.getId(),
							RegistrationStatus.CAPACITY_STATUSES);
					return new EventListItemResponse(
							event.getId(),
							event.getTitle(),
							event.getVenue(),
							ApiTime.inManila(event.getStartsAt()),
							ApiTime.inManila(event.getEndsAt()),
							event.getCapacity(),
							registeredCount,
							spotsLeft(event.getCapacity(), registeredCount),
							event.getStatus());
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public EventDetailResponse getPublishedEvent(Long eventId) {
		Event event = eventRepository.findByIdAndStatus(eventId, EventStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		long registeredCount = registrationRepository.countByEvent_IdAndStatusIn(
				event.getId(),
				RegistrationStatus.CAPACITY_STATUSES);
		return new EventDetailResponse(
				event.getId(),
				event.getTitle(),
				event.getDescription(),
				event.getVenue(),
				ApiTime.inManila(event.getStartsAt()),
				ApiTime.inManila(event.getEndsAt()),
				event.getCapacity(),
				registeredCount,
				spotsLeft(event.getCapacity(), registeredCount),
				event.getStatus());
	}

	private static long spotsLeft(int capacity, long registeredCount) {
		return Math.max(0L, capacity - registeredCount);
	}
}
