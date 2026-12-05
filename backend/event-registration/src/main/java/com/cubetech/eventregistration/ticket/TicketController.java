package com.cubetech.eventregistration.ticket;

import com.cubetech.eventregistration.ticket.dto.TicketLookupRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketController {

	private final TicketService ticketService;

	public TicketController(TicketService ticketService) {
		this.ticketService = ticketService;
	}

	@PostMapping("/api/tickets/lookup")
	public TicketResponse lookup(@Valid @RequestBody TicketLookupRequest request) {
		return ticketService.lookup(request);
	}

	@PostMapping("/api/tickets/cancel")
	public TicketResponse cancel(@Valid @RequestBody TicketLookupRequest request) {
		return ticketService.cancel(request);
	}
}
