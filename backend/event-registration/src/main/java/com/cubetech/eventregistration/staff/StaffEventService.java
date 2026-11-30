package com.cubetech.eventregistration.staff;

import java.util.List;
import java.util.Locale;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.dto.StaffEventRegistrationsResponse;
import com.cubetech.eventregistration.staff.dto.StaffEventResponse;
import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffEventService {

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;

	public StaffEventService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
	}

	@Transactional(readOnly = true)
	public List<StaffEventResponse> listEvents() {
		return eventRepository.findAllByOrderByStartsAtAsc().stream()
				.map(event -> new StaffEventResponse(
						event.getId(),
						event.getTitle(),
						event.getVenue(),
						ApiTime.inManila(event.getStartsAt()),
						ApiTime.inManila(event.getEndsAt()),
						event.getCapacity(),
						registrationRepository.countByEvent_Id(event.getId()),
						registrationRepository.countByEvent_IdAndStatus(
								event.getId(),
								RegistrationStatus.CHECKED_IN),
						event.getStatus()))
				.toList();
	}

	@Transactional(readOnly = true)
	public StaffEventRegistrationsResponse listRegistrations(Long eventId, String search) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		long registeredCount = registrationRepository.countByEvent_Id(eventId);
		long checkedInCount = registrationRepository.countByEvent_IdAndStatus(
				eventId,
				RegistrationStatus.CHECKED_IN);
		String normalizedSearch = normalizeSearch(search);

		List<StaffRegistrationResponse> registrations = registrationRepository
				.findAllByEvent_IdOrderByRegisteredAtDesc(eventId).stream()
				.filter(registration -> normalizedSearch == null
						|| registration.getFullName().toLowerCase(Locale.ROOT).contains(normalizedSearch)
						|| registration.getTicketCode().toLowerCase(Locale.ROOT).contains(normalizedSearch))
				.map(StaffRegistrationResponse::from)
				.toList();

		return new StaffEventRegistrationsResponse(
				new StaffEventRegistrationsResponse.EventSummary(event.getId(), event.getTitle(), event.getCapacity()),
				new StaffEventRegistrationsResponse.Totals(registeredCount, checkedInCount),
				registrations);
	}

	private static String normalizeSearch(String search) {
		if (search == null || search.isBlank()) {
			return null;
		}
		return search.strip().toLowerCase(Locale.ROOT);
	}
}
