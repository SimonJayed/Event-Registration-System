package com.cubetech.eventregistration.config;

import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.provision.staff.enabled", havingValue = "true")
public class InitialStaffProvisioner implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(InitialStaffProvisioner.class);
	private static final int MIN_PASSWORD_LENGTH = 12;

	private final StaffUserRepository staffUserRepository;
	private final PasswordEncoder passwordEncoder;
	private final String name;
	private final String username;
	private final String password;

	public InitialStaffProvisioner(
			StaffUserRepository staffUserRepository,
			PasswordEncoder passwordEncoder,
			@Value("${app.provision.staff.name:}") String name,
			@Value("${app.provision.staff.username:}") String username,
			@Value("${app.provision.staff.password:}") String password) {
		this.staffUserRepository = staffUserRepository;
		this.passwordEncoder = passwordEncoder;
		this.name = name;
		this.username = username;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		String normalizedName = name == null ? "" : name.strip();
		String normalizedUsername = username == null ? "" : username.strip();
		if (normalizedName.isEmpty() || normalizedUsername.isEmpty()) {
			throw new IllegalStateException("Staff provisioning requires non-blank name and username.");
		}
		if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException(
					"Staff provisioning requires a non-blank password of at least " + MIN_PASSWORD_LENGTH + " characters.");
		}

		if (staffUserRepository.findByUsername(normalizedUsername).isPresent()) {
			LOGGER.info("Staff account already exists for username={}; skipping provisioning.", normalizedUsername);
			return;
		}

		staffUserRepository.save(new StaffUser(
				normalizedName,
				normalizedUsername,
				passwordEncoder.encode(password),
				"STAFF"));
		LOGGER.info("Provisioned initial staff account for username={}.", normalizedUsername);
	}
}
