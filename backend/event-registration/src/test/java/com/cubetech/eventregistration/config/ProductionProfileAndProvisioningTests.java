package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("prod")
@Transactional
class ProductionProfileAndProvisioningTests {

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void prodProfileExcludesDemoDataSeederAndDisablesProvisionerByDefault() {
		new ApplicationContextRunner()
				.withUserConfiguration(
						DemoDataSeeder.class,
						ProductionDemoDataSeeder.class,
						InitialStaffProvisioner.class)
				.withPropertyValues("spring.profiles.active=prod")
				.withBean(EventRepository.class, () -> org.mockito.Mockito.mock(EventRepository.class))
				.withBean(RegistrationRepository.class, () -> org.mockito.Mockito.mock(RegistrationRepository.class))
				.withBean(RegistrationService.class, () -> org.mockito.Mockito.mock(RegistrationService.class))
				.withBean(StaffUserRepository.class, () -> staffUserRepository)
				.withBean(PasswordEncoder.class, () -> passwordEncoder)
				.run(ctx -> {
					assertTrue(ctx.getBeansOfType(DemoDataSeeder.class).isEmpty());
					assertTrue(ctx.getBeansOfType(ProductionDemoDataSeeder.class).isEmpty());
					assertTrue(ctx.getBeansOfType(InitialStaffProvisioner.class).isEmpty());
				});
	}

	@Test
	void initialStaffProvisionerHashesPasswordAndDoesNotOverwriteExistingAccount() {
		String username = "prod.admin." + UUID.randomUUID();
		String rawPassword = "StrongProdPassword!2026";
		InitialStaffProvisioner provisioner = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Prod Admin",
				username,
				rawPassword,
				"ORGANIZER");

		provisioner.run(new DefaultApplicationArguments());

		StaffUser created = staffUserRepository.findByUsername(username).orElseThrow();
		assertEquals("Prod Admin", created.getName());
		assertEquals("ORGANIZER", created.getRole());

		String storedHash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM staff_users WHERE username = ?",
				String.class,
				username);
		assertFalse(rawPassword.equals(storedHash));
		assertTrue(passwordEncoder.matches(rawPassword, storedHash));

		// Re-running with different name/password must not overwrite the existing account.
		InitialStaffProvisioner duplicateRun = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Different Name",
				username,
				"AnotherStrongPassword!99",
				"ORGANIZER");
		duplicateRun.run(new DefaultApplicationArguments());

		StaffUser unchanged = staffUserRepository.findByUsername(username).orElseThrow();
		assertEquals("Prod Admin", unchanged.getName());
		String unchangedHash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM staff_users WHERE username = ?",
				String.class,
				username);
		assertEquals(storedHash, unchangedHash);
	}

	@Test
	void initialStaffProvisionerRejectsBlankOrWeakCredentials() {
		InitialStaffProvisioner blankUsername = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Prod Admin",
				"   ",
				"StrongProdPassword!2026",
				"ORGANIZER");
		assertThrows(IllegalStateException.class, () -> blankUsername.run(new DefaultApplicationArguments()));

		InitialStaffProvisioner shortPassword = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Prod Admin",
				"prod.admin." + UUID.randomUUID(),
				"short",
				"ORGANIZER");
		assertThrows(IllegalStateException.class, () -> shortPassword.run(new DefaultApplicationArguments()));

		InitialStaffProvisioner invalidRole = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Prod Admin",
				"prod.admin." + UUID.randomUUID(),
				"StrongProdPassword!2026",
				"ADMIN");
		assertThrows(IllegalStateException.class, () -> invalidRole.run(new DefaultApplicationArguments()));
	}

	@Test
	void initialStaffProvisionerProvisionsDoorStaffRole() {
		String username = "prod.door." + UUID.randomUUID();
		InitialStaffProvisioner doorProvisioner = new InitialStaffProvisioner(
				staffUserRepository,
				passwordEncoder,
				"Door Staff",
				username,
				"StrongDoorPassword!2026",
				"DOOR_STAFF");

		doorProvisioner.run(new DefaultApplicationArguments());

		StaffUser created = staffUserRepository.findByUsername(username).orElseThrow();
		assertEquals("DOOR_STAFF", created.getRole());
	}
}
