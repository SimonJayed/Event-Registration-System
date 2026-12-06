package com.cubetech.eventregistration.staff;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.cubetech.eventregistration.audit.AuditAction;
import com.cubetech.eventregistration.audit.AuditLogService;
import com.cubetech.eventregistration.audit.AuditTargetType;
import com.cubetech.eventregistration.common.dto.PageResponse;
import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventLifecycle;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.notification.NotificationType;
import com.cubetech.eventregistration.notification.RegistrationNotificationEvent;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.dto.StaffEventRegistrationsPageResponse;
import com.cubetech.eventregistration.staff.dto.StaffEventRegistrationsResponse;
import com.cubetech.eventregistration.staff.dto.StaffEventRequest;
import com.cubetech.eventregistration.staff.dto.StaffEventResponse;
import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffEventService {

	private static final DateTimeFormatter CSV_DATE_TIME_FORMATTER =
			DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;
	private final AuditLogService auditLogService;
	private final ApplicationEventPublisher eventPublisher;

	public StaffEventService(
			EventRepository eventRepository,
			RegistrationRepository registrationRepository,
			AuditLogService auditLogService,
			ApplicationEventPublisher eventPublisher) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.auditLogService = auditLogService;
		this.eventPublisher = eventPublisher;
	}

	@Transactional(readOnly = true)
	public List<StaffEventResponse> listEvents() {
		Map<Long, Map<RegistrationStatus, Long>> countsByEvent = new HashMap<>();
		for (RegistrationRepository.EventStatusCount row : registrationRepository.countAllGroupedByEventAndStatus()) {
			countsByEvent
					.computeIfAbsent(row.getEventId(), ignored -> new EnumMap<>(RegistrationStatus.class))
					.put(row.getStatus(), row.getTotal());
		}

		return eventRepository.findAllByOrderByStartsAtAsc().stream()
				.map(event -> buildStaffEventResponse(
						event,
						countsByEvent.getOrDefault(event.getId(), Map.of())))
				.toList();
	}

	@Transactional(readOnly = true)
	public PageResponse<StaffEventResponse> listEventsPaged(
			int page,
			int size,
			String search,
			EventStatus status,
			EventLifecycle lifecycle) {
		String normalizedSearch = normalizeSearch(search);
		List<StaffEventResponse> filtered = listEvents().stream()
				.filter(event -> status == null || event.status() == status)
				.filter(event -> lifecycle == null || event.lifecycle() == lifecycle)
				.filter(event -> normalizedSearch == null
						|| event.title().toLowerCase(Locale.ROOT).contains(normalizedSearch)
						|| event.venue().toLowerCase(Locale.ROOT).contains(normalizedSearch))
				.sorted(Comparator
						.comparingInt((StaffEventResponse e) -> staffSectionRank(e.lifecycle()))
						.thenComparing(StaffEventResponse::startsAt))
				.toList();
		return PageResponse.slice(filtered, page, size);
	}

	private static int staffSectionRank(EventLifecycle lifecycle) {
		return switch (lifecycle) {
			case DRAFT -> 0;
			case ONGOING -> 1;
			case UPCOMING -> 2;
			case CLOSED -> 3;
			case ENDED -> 4;
		};
	}

	@Transactional
	public StaffEventResponse createEvent(StaffEventRequest request) {
		Event event = new Event(
				request.title(),
				request.description(),
				request.venue(),
				request.startsAt().toInstant(),
				request.endsAt().toInstant(),
				request.capacity(),
				EventStatus.DRAFT);
		Event saved = eventRepository.saveAndFlush(event);
		auditLogService.record(
				AuditAction.EVENT_CREATED,
				AuditTargetType.EVENT,
				saved.getId(),
				"Created draft event \"" + saved.getTitle() + "\" (capacity " + saved.getCapacity() + ")");
		return toStaffEventResponse(saved);
	}

	@Transactional
	public StaffEventResponse updateEvent(Long eventId, StaffEventRequest request) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		boolean hasEnded = ApiTime.hasStartedInManila(event.getEndsAt());
		if (hasEnded && (!request.startsAt().toInstant().equals(event.getStartsAt())
				|| !request.endsAt().toInstant().equals(event.getEndsAt())
				|| request.capacity() != event.getCapacity())) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"ENDED_EVENT_LOCKED",
					"Schedule and capacity cannot be changed after an event has ended.");
		}

		long activeCount = registrationRepository.countByEvent_IdAndStatusIn(
				eventId,
				RegistrationStatus.CAPACITY_STATUSES);
		if (request.capacity() < activeCount) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"CAPACITY_BELOW_REGISTERED",
					"Capacity cannot be lower than active registrations (" + activeCount + ").");
		}

		event.updateDetails(
				request.title(),
				request.description(),
				request.venue(),
				request.startsAt().toInstant(),
				request.endsAt().toInstant(),
				request.capacity());
		Event saved = eventRepository.saveAndFlush(event);
		auditLogService.record(
				AuditAction.EVENT_UPDATED,
				AuditTargetType.EVENT,
				saved.getId(),
				"Updated event \"" + saved.getTitle() + "\" (capacity " + saved.getCapacity() + ")");
		return toStaffEventResponse(saved);
	}

	@Transactional
	public StaffEventResponse publishEvent(Long eventId) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		if (event.getStatus() != EventStatus.DRAFT) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"INVALID_EVENT_STATUS",
					"Only draft events can be published.");
		}
		if (event.getTitle() == null || event.getTitle().isBlank()
				|| event.getVenue() == null || event.getVenue().isBlank()
				|| event.getStartsAt() == null || event.getEndsAt() == null
				|| !event.getEndsAt().isAfter(event.getStartsAt())
				|| event.getCapacity() == null || event.getCapacity() < 1) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"INVALID_EVENT_DETAILS",
					"Event details must be valid before publishing.");
		}

		event.publish();
		Event saved = eventRepository.saveAndFlush(event);
		auditLogService.record(
				AuditAction.EVENT_PUBLISHED,
				AuditTargetType.EVENT,
				saved.getId(),
				"Published event \"" + saved.getTitle() + "\"");
		return toStaffEventResponse(saved);
	}

	@Transactional
	public StaffEventResponse closeEvent(Long eventId) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		if (event.getStatus() != EventStatus.PUBLISHED) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"INVALID_EVENT_STATUS",
					"Only published events can be closed.");
		}

		event.close();
		Event saved = eventRepository.saveAndFlush(event);
		auditLogService.record(
				AuditAction.EVENT_CLOSED,
				AuditTargetType.EVENT,
				saved.getId(),
				"Closed event \"" + saved.getTitle() + "\"");
		return toStaffEventResponse(saved);
	}

	@Transactional
	public StaffEventResponse reopenEvent(Long eventId) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		if (event.getStatus() != EventStatus.CLOSED) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"INVALID_EVENT_STATUS",
					"Only closed events can be reopened.");
		}
		if (ApiTime.hasStartedInManila(event.getEndsAt())) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"EVENT_ALREADY_ENDED",
					"Ended events cannot be reopened.");
		}

		event.reopen();
		Event saved = eventRepository.saveAndFlush(event);
		auditLogService.record(
				AuditAction.EVENT_REOPENED,
				AuditTargetType.EVENT,
				saved.getId(),
				"Reopened event \"" + saved.getTitle() + "\"");
		return toStaffEventResponse(saved);
	}

	@Transactional(readOnly = true)
	public StaffEventRegistrationsResponse listRegistrations(Long eventId, String search) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		long registeredCount = registrationRepository.countByEvent_IdAndStatusIn(
				eventId,
				RegistrationStatus.CAPACITY_STATUSES);
		long checkedInCount = registrationRepository.countByEvent_IdAndStatus(
				eventId,
				RegistrationStatus.CHECKED_IN);
		long waitlistedCount = registrationRepository.countByEvent_IdAndStatus(
				eventId,
				RegistrationStatus.WAITLISTED);

		List<StaffRegistrationResponse> registrations = filterRegistrations(eventId, search).stream()
				.map(StaffRegistrationResponse::from)
				.toList();

		return new StaffEventRegistrationsResponse(
				new StaffEventRegistrationsResponse.EventSummary(event.getId(), event.getTitle(), event.getCapacity()),
				new StaffEventRegistrationsResponse.Totals(registeredCount, checkedInCount, waitlistedCount),
				registrations);
	}

	@Transactional(readOnly = true)
	public StaffEventRegistrationsPageResponse listRegistrationsPaged(
			Long eventId,
			int requestedPage,
			int requestedSize,
			String search,
			RegistrationStatus status) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		long registeredCount = registrationRepository.countByEvent_IdAndStatusIn(
				eventId,
				RegistrationStatus.CAPACITY_STATUSES);
		long checkedInCount = registrationRepository.countByEvent_IdAndStatus(
				eventId,
				RegistrationStatus.CHECKED_IN);
		long waitlistedCount = registrationRepository.countByEvent_IdAndStatus(
				eventId,
				RegistrationStatus.WAITLISTED);

		int safePage = Math.max(0, requestedPage);
		int safeSize = Math.max(1, Math.min(requestedSize, 100));
		String normalizedSearch = normalizeSearch(search);
		String searchPattern = normalizedSearch == null ? null : "%" + normalizedSearch + "%";
		Page<Registration> pageResult = registrationRepository.findPagedForEvent(
				eventId,
				status,
				searchPattern,
				PageRequest.of(safePage, safeSize));
		List<StaffRegistrationResponse> items = pageResult.getContent().stream()
				.map(StaffRegistrationResponse::from)
				.toList();

		return new StaffEventRegistrationsPageResponse(
				new StaffEventRegistrationsResponse.EventSummary(event.getId(), event.getTitle(), event.getCapacity()),
				new StaffEventRegistrationsResponse.Totals(registeredCount, checkedInCount, waitlistedCount),
				items,
				pageResult.getNumber(),
				pageResult.getSize(),
				pageResult.getTotalElements(),
				Math.max(1, pageResult.getTotalPages()));
	}

	@Transactional
	public StaffRegistrationResponse cancelRegistration(Long eventId, Long registrationId) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));
		Registration registration = registrationRepository.findByIdAndEvent_Id(registrationId, eventId)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"REGISTRATION_NOT_FOUND",
						"Registration not found."));

		if (registration.getStatus() == RegistrationStatus.CANCELLED) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"ALREADY_CANCELLED",
					"This registration is already cancelled.");
		}
		if (registration.getStatus() == RegistrationStatus.CHECKED_IN) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"CANNOT_CANCEL_CHECKED_IN",
					"Checked-in registrations cannot be cancelled.");
		}

		RegistrationStatus previousStatus = registration.getStatus();
		boolean freesCapacitySlot = previousStatus == RegistrationStatus.CONFIRMED;
		registration.cancel();
		Registration saved = registrationRepository.saveAndFlush(registration);
		auditLogService.record(
				AuditAction.REGISTRATION_CANCELLED,
				AuditTargetType.REGISTRATION,
				saved.getId(),
				"Cancelled registration for "
						+ saved.getFullName()
						+ " — "
						+ event.getTitle()
						+ " ["
						+ previousStatus
						+ " -> CANCELLED]");
		eventPublisher.publishEvent(
				RegistrationNotificationEvent.of(saved, NotificationType.STAFF_CANCELLED, null));

		if (freesCapacitySlot && event.getStatus() == EventStatus.PUBLISHED) {
			long activeCount = registrationRepository.countByEvent_IdAndStatusIn(
					eventId,
					RegistrationStatus.CAPACITY_STATUSES);
			if (activeCount < event.getCapacity()) {
				registrationRepository
						.findFirstByEvent_IdAndStatusOrderByRegisteredAtAscIdAsc(
								eventId,
								RegistrationStatus.WAITLISTED)
						.ifPresent(waitlisted -> {
							waitlisted.promoteFromWaitlist();
							Registration promoted = registrationRepository.saveAndFlush(waitlisted);
							auditLogService.record(
									AuditAction.WAITLIST_PROMOTED,
									AuditTargetType.REGISTRATION,
									promoted.getId(),
									"Auto-promoted "
											+ promoted.getFullName()
											+ " — "
											+ event.getTitle()
											+ " [WAITLISTED -> CONFIRMED]");
							eventPublisher.publishEvent(
									RegistrationNotificationEvent.of(promoted, NotificationType.PROMOTED, null));
						});
			}
		}

		return StaffRegistrationResponse.from(saved);
	}

	@Transactional
	public StaffRegistrationResponse promoteNextWaitlisted(Long eventId) {
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));

		long activeCount = registrationRepository.countByEvent_IdAndStatusIn(
				eventId,
				RegistrationStatus.CAPACITY_STATUSES);
		if (activeCount >= event.getCapacity()) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"EVENT_FULL",
					"Cannot promote from waitlist because the event is at full capacity.");
		}

		Registration nextWaiter = registrationRepository
				.findFirstByEvent_IdAndStatusOrderByRegisteredAtAscIdAsc(eventId, RegistrationStatus.WAITLISTED)
				.orElseThrow(() -> new ApiException(
						HttpStatus.CONFLICT,
						"NO_WAITLISTED_ATTENDEES",
						"There are no waitlisted attendees to promote."));

		nextWaiter.promoteFromWaitlist();
		Registration saved = registrationRepository.saveAndFlush(nextWaiter);
		auditLogService.record(
				AuditAction.WAITLIST_PROMOTED,
				AuditTargetType.REGISTRATION,
				saved.getId(),
				"Promoted "
						+ saved.getFullName()
						+ " — "
						+ event.getTitle()
						+ " [WAITLISTED -> CONFIRMED]");
		eventPublisher.publishEvent(
				RegistrationNotificationEvent.of(saved, NotificationType.PROMOTED, null));
		return StaffRegistrationResponse.from(saved);
	}

	@Transactional(readOnly = true)
	public String exportRegistrationsCsv(Long eventId, String search) {
		eventRepository.findById(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));

		StringBuilder csv = new StringBuilder();
		csv.append("Ticket Code,Full Name,Email,Mobile,Registered At,Status,Check-in Time\n");
		for (Registration registration : filterRegistrations(eventId, search)) {
			String checkedInAt = registration.getCheckedInAt() == null
					? ""
					: ApiTime.inManila(registration.getCheckedInAt()).format(CSV_DATE_TIME_FORMATTER);
			String registeredAt = ApiTime.inManila(registration.getRegisteredAt())
					.format(CSV_DATE_TIME_FORMATTER);
			csv.append(csvCell(registration.getTicketCode())).append(',')
					.append(csvCell(registration.getFullName())).append(',')
					.append(csvCell(registration.getEmail())).append(',')
					.append(csvTextCell(registration.getMobile())).append(',')
					.append(csvCell(registeredAt)).append(',')
					.append(csvCell(registration.getStatus().name())).append(',')
					.append(csvCell(checkedInAt)).append('\n');
		}
		return csv.toString();
	}

	private List<Registration> filterRegistrations(Long eventId, String search) {
		String normalizedSearch = normalizeSearch(search);
		return registrationRepository.findAllByEvent_IdOrderByRegisteredAtDesc(eventId).stream()
				.filter(registration -> normalizedSearch == null
						|| registration.getFullName().toLowerCase(Locale.ROOT).contains(normalizedSearch)
						|| registration.getTicketCode().toLowerCase(Locale.ROOT).contains(normalizedSearch))
				.toList();
	}

	private StaffEventResponse toStaffEventResponse(Event event) {
		Map<RegistrationStatus, Long> counts = new EnumMap<>(RegistrationStatus.class);
		for (RegistrationRepository.EventStatusCount row : registrationRepository
				.countGroupedByStatusForEvent(event.getId())) {
			counts.put(row.getStatus(), row.getTotal());
		}
		return buildStaffEventResponse(event, counts);
	}

	private static StaffEventResponse buildStaffEventResponse(
			Event event,
			Map<RegistrationStatus, Long> counts) {
		long confirmedCount = counts.getOrDefault(RegistrationStatus.CONFIRMED, 0L);
		long checkedInCount = counts.getOrDefault(RegistrationStatus.CHECKED_IN, 0L);
		long waitlistedCount = counts.getOrDefault(RegistrationStatus.WAITLISTED, 0L);
		long cancelledCount = counts.getOrDefault(RegistrationStatus.CANCELLED, 0L);
		long registeredCount = confirmedCount + checkedInCount;
		Long noShowCount = ApiTime.hasStartedInManila(event.getStartsAt()) ? confirmedCount : null;

		return new StaffEventResponse(
				event.getId(),
				event.getTitle(),
				event.getDescription(),
				event.getVenue(),
				ApiTime.inManila(event.getStartsAt()),
				ApiTime.inManila(event.getEndsAt()),
				event.getCapacity(),
				registeredCount,
				checkedInCount,
				confirmedCount,
				waitlistedCount,
				cancelledCount,
				noShowCount,
				event.getStatus(),
				EventLifecycle.of(event.getStatus(), event.getStartsAt(), event.getEndsAt()));
	}

	private static String csvTextCell(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		String safe = value.replace("\"", "").replaceAll("[\\r\\n]", "");
		return "\"=\"\"" + safe + "\"\"\"";
	}

	private static String csvCell(String value) {
		if (value == null) {
			return "";
		}
		String sanitized = value;
		if (!sanitized.isEmpty()) {
			char first = sanitized.charAt(0);
			if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
				sanitized = "'" + sanitized;
			}
		}
		if (sanitized.indexOf(',') >= 0
				|| sanitized.indexOf('"') >= 0
				|| sanitized.indexOf('\n') >= 0
				|| sanitized.indexOf('\r') >= 0) {
			return "\"" + sanitized.replace("\"", "\"\"") + "\"";
		}
		return sanitized;
	}

	private static String normalizeSearch(String search) {
		if (search == null || search.isBlank()) {
			return null;
		}
		return search.strip().toLowerCase(Locale.ROOT);
	}
}
