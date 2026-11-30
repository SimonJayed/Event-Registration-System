package com.cubetech.eventregistration.event;

import java.util.List;

import com.cubetech.eventregistration.event.dto.EventDetailResponse;
import com.cubetech.eventregistration.event.dto.EventListItemResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {

	private final EventService eventService;

	public EventController(EventService eventService) {
		this.eventService = eventService;
	}

	@GetMapping
	public List<EventListItemResponse> listPublishedEvents() {
		return eventService.listPublishedEvents();
	}

	@GetMapping("/{eventId}")
	public EventDetailResponse getPublishedEvent(@PathVariable Long eventId) {
		return eventService.getPublishedEvent(eventId);
	}
}
