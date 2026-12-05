package com.cubetech.eventregistration;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.cubetech.eventregistration.config.DemoDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest
class EventRegistrationApplicationTests {

	@Autowired
	private ApplicationContext applicationContext;

	@Test
	void contextLoads() {
		assertFalse(applicationContext.getBeansOfType(DemoDataSeeder.class).isEmpty());
	}

}
