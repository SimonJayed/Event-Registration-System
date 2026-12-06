package com.cubetech.eventregistration.event;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.cubetech.eventregistration.common.dto.PageResponse;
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

	private static final List<EventStatus> PUBLIC_STATUSES = List.of(EventStatus.PUBLISHED, EventStatus.CLOSED);

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;

	public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
	}

	@Transactional(readOnly = true)
	public List<EventListItemResponse> listPublishedEvents() {
		return eventRepository.findAllByStatusInOrderByStartsAtAsc(PUBLIC_STATUSES)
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
							event.getStatus(),
							EventLifecycle.of(event.getStatus(), event.getStartsAt(), event.getEndsAt()));
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public EventDetailResponse getPublishedEvent(Long eventId) {
		Event event = eventRepository.findByIdAndStatusIn(eventId, PUBLIC_STATUSES)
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
				event.getStatus(),
				EventLifecycle.of(event.getStatus(), event.getStartsAt(), event.getEndsAt()));
	}

	@Transactional(readOnly = true)
	public PageResponse<EventListItemResponse> listPublishedEventsPaged(
			int page,
			int size,
			String search,
			String availability) {
		String normalizedSearch = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
		String normalizedAvail = availability == null ? "all" : availability.strip().toLowerCase(Locale.ROOT);
		ZoneId manila = ZoneId.of("Asia/Manila");
		LocalDate today = LocalDate.now(manila);

		List<EventListItemResponse> filtered = listPublishedEvents().stream()
				.filter(event -> {
					if ("open".equals(normalizedAvail)
							&& (event.lifecycle() != EventLifecycle.UPCOMING || event.spotsLeft() < 1)) {
						return false;
					}
					if ("full".equals(normalizedAvail)
							&& (event.lifecycle() != EventLifecycle.UPCOMING || event.spotsLeft() > 0)) {
						return false;
					}
					if (normalizedSearch.isEmpty()) {
						return true;
					}
					return event.title().toLowerCase(Locale.ROOT).contains(normalizedSearch)
							|| event.venue().toLowerCase(Locale.ROOT).contains(normalizedSearch);
				})
				.sorted(Comparator
						.comparingInt((EventListItemResponse e) -> publicSectionRank(e, today))
						.thenComparing(EventListItemResponse::startsAt))
				.toList();
		return PageResponse.slice(filtered, page, size);
	}

	private static int publicSectionRank(EventListItemResponse event, LocalDate today) {
		if (event.lifecycle() == EventLifecycle.ONGOING) {
			return 0;
		}
		if (event.lifecycle() == EventLifecycle.ENDED) {
			return 4;
		}
		LocalDate startDay = event.startsAt().toLocalDate();
		if (!startDay.isAfter(today)) {
			return 1;
		}
		return startDay.isAfter(today.plusDays(7)) ? 3 : 2;
	}

	private static long spotsLeft(int capacity, long registeredCount) {
		return Math.max(0L, capacity - registeredCount);
	}
}
