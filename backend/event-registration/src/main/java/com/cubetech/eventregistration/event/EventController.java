package com.cubetech.eventregistration.event;

import java.util.List;

import com.cubetech.eventregistration.common.dto.PageResponse;
import com.cubetech.eventregistration.event.dto.EventDetailResponse;
import com.cubetech.eventregistration.event.dto.EventListItemResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {

	private final EventService eventService;

	public EventController(EventService eventService) {
		this.eventService = eventService;
	}

	@GetMapping(params = "!page")
	public List<EventListItemResponse> listPublishedEvents() {
		return eventService.listPublishedEvents();
	}

	@GetMapping(params = "page")
	public PageResponse<EventListItemResponse> listPublishedEventsPaged(
			@RequestParam int page,
			@RequestParam(defaultValue = "6") int size,
			@RequestParam(required = false) String search,
			@RequestParam(required = false, defaultValue = "all") String availability) {
		return eventService.listPublishedEventsPaged(page, size, search, availability);
	}

	@GetMapping("/{eventId}")
	public EventDetailResponse getPublishedEvent(@PathVariable Long eventId) {
		return eventService.getPublishedEvent(eventId);
	}
}
