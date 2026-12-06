package com.cubetech.eventregistration.notification;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.mail")
public class NotificationProperties {

	private static final String SANDBOX_ENDPOINT_TEMPLATE = "https://sandbox.api.mailtrap.io/api/send/%s";
	private static final String LIVE_ENDPOINT = "https://send.api.mailtrap.io/api/send";

	private boolean enabled = false;
	private String apiToken = "";
	private String senderEmail = "";
	private String senderName = "avante";
	private boolean sandbox = false;
	private String inboxId = "";
	private String frontendBaseUrl = "";
	private boolean async = true;
	private long rateLimitRetryDelayMs = 5000L;

	@PostConstruct
	public void validate() {
		if (frontendBaseUrl != null && !frontendBaseUrl.isBlank()) {
			String normalized = frontendBaseUrl.strip();
			if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
				throw new IllegalStateException("APP_FRONTEND_BASE_URL must start with http:// or https://.");
			}
		}
		if (!enabled) {
			return;
		}
		if (apiToken == null || apiToken.isBlank()) {
			throw new IllegalStateException("MAILTRAP_API_TOKEN is required when MAILTRAP_ENABLED is true.");
		}
		if (senderEmail == null || senderEmail.isBlank()) {
			throw new IllegalStateException("MAILTRAP_SENDER_EMAIL is required when MAILTRAP_ENABLED is true.");
		}
		if (senderName == null || senderName.isBlank()) {
			throw new IllegalStateException("MAILTRAP_SENDER_NAME is required when MAILTRAP_ENABLED is true.");
		}
		if (sandbox && (inboxId == null || inboxId.isBlank())) {
			throw new IllegalStateException("MAILTRAP_INBOX_ID is required when MAILTRAP_SANDBOX is true.");
		}
	}

	public String resolveEndpointUrl() {
		if (sandbox) {
			return SANDBOX_ENDPOINT_TEMPLATE.formatted(inboxId.strip());
		}
		return LIVE_ENDPOINT;
	}

	public String resolveTicketLookupUrl() {
		if (frontendBaseUrl == null || frontendBaseUrl.isBlank()) {
			return null;
		}
		String base = frontendBaseUrl.strip().replaceAll("/+$", "");
		return base + "/tickets/lookup";
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getApiToken() {
		return apiToken;
	}

	public void setApiToken(String apiToken) {
		this.apiToken = apiToken;
	}

	public String getSenderEmail() {
		return senderEmail;
	}

	public void setSenderEmail(String senderEmail) {
		this.senderEmail = senderEmail;
	}

	public String getSenderName() {
		return senderName;
	}

	public void setSenderName(String senderName) {
		this.senderName = senderName;
	}

	public boolean isSandbox() {
		return sandbox;
	}

	public void setSandbox(boolean sandbox) {
		this.sandbox = sandbox;
	}

	public String getInboxId() {
		return inboxId;
	}

	public void setInboxId(String inboxId) {
		this.inboxId = inboxId;
	}

	public String getFrontendBaseUrl() {
		return frontendBaseUrl;
	}

	public void setFrontendBaseUrl(String frontendBaseUrl) {
		this.frontendBaseUrl = frontendBaseUrl;
	}

	public boolean isAsync() {
		return async;
	}

	public void setAsync(boolean async) {
		this.async = async;
	}

	public long getRateLimitRetryDelayMs() {
		return rateLimitRetryDelayMs;
	}

	public void setRateLimitRetryDelayMs(long rateLimitRetryDelayMs) {
		this.rateLimitRetryDelayMs = rateLimitRetryDelayMs;
	}
}
