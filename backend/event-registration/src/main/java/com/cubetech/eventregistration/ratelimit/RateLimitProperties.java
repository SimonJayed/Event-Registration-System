package com.cubetech.eventregistration.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

	private boolean enabled = true;
	private boolean trustForwardedFor = false;
	private int windowSeconds = 60;
	private int loginMaxRequests = 10;
	private int ticketLookupMaxRequests = 30;
	private int ticketCancelMaxRequests = 10;
	private int checkInMaxRequests = 60;

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public boolean isTrustForwardedFor() {
		return trustForwardedFor;
	}

	public void setTrustForwardedFor(boolean trustForwardedFor) {
		this.trustForwardedFor = trustForwardedFor;
	}

	public int getWindowSeconds() {
		return windowSeconds;
	}

	public void setWindowSeconds(int windowSeconds) {
		this.windowSeconds = windowSeconds;
	}

	public int getLoginMaxRequests() {
		return loginMaxRequests;
	}

	public void setLoginMaxRequests(int loginMaxRequests) {
		this.loginMaxRequests = loginMaxRequests;
	}

	public int getTicketLookupMaxRequests() {
		return ticketLookupMaxRequests;
	}

	public void setTicketLookupMaxRequests(int ticketLookupMaxRequests) {
		this.ticketLookupMaxRequests = ticketLookupMaxRequests;
	}

	public int getTicketCancelMaxRequests() {
		return ticketCancelMaxRequests;
	}

	public void setTicketCancelMaxRequests(int ticketCancelMaxRequests) {
		this.ticketCancelMaxRequests = ticketCancelMaxRequests;
	}

	public int getCheckInMaxRequests() {
		return checkInMaxRequests;
	}

	public void setCheckInMaxRequests(int checkInMaxRequests) {
		this.checkInMaxRequests = checkInMaxRequests;
	}
}
