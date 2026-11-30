package com.cubetech.eventregistration.config;

import java.util.function.Supplier;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

public final class StaffCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

	private static final String RAW_TOKEN_ATTRIBUTE = StaffCsrfTokenRequestHandler.class.getName() + ".rawToken";

	private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
	private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

	@Override
	public void handle(
			HttpServletRequest request,
			HttpServletResponse response,
			Supplier<CsrfToken> deferredCsrfToken) {
		CsrfToken csrfToken = deferredCsrfToken.get();
		request.setAttribute(RAW_TOKEN_ATTRIBUTE, csrfToken);
		xor.handle(request, response, () -> csrfToken);
	}

	@Override
	public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
		if (StringUtils.hasText(request.getHeader(csrfToken.getHeaderName()))) {
			return plain.resolveCsrfTokenValue(request, csrfToken);
		}
		return null;
	}

	public static CsrfToken rawToken(HttpServletRequest request) {
		return (CsrfToken) request.getAttribute(RAW_TOKEN_ATTRIBUTE);
	}
}
