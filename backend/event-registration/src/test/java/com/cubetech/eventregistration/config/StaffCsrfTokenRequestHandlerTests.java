package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;

class StaffCsrfTokenRequestHandlerTests {

	@Test
	void requiresHeaderInsteadOfResolvingCsrfRequestParameter() {
		StaffCsrfTokenRequestHandler handler = new StaffCsrfTokenRequestHandler();
		MockHttpServletRequest request = new MockHttpServletRequest();
		DefaultCsrfToken csrfToken = new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "expected-token");
		handler.handle(request, new MockHttpServletResponse(), () -> csrfToken);
		CsrfToken maskedToken = (CsrfToken) request.getAttribute(csrfToken.getParameterName());
		request.setParameter(csrfToken.getParameterName(), maskedToken.getToken());

		assertNull(handler.resolveCsrfTokenValue(request, csrfToken));

		request.addHeader(csrfToken.getHeaderName(), "header-token");
		assertEquals("header-token", handler.resolveCsrfTokenValue(request, csrfToken));
	}
}
