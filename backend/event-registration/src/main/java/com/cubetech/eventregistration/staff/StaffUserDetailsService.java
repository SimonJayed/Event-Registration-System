package com.cubetech.eventregistration.staff;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class StaffUserDetailsService implements UserDetailsService {

	private final StaffUserRepository staffUserRepository;

	public StaffUserDetailsService(StaffUserRepository staffUserRepository) {
		this.staffUserRepository = staffUserRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		StaffUser staffUser = staffUserRepository.findByUsername(username)
				.orElseThrow(() -> new UsernameNotFoundException("Invalid username or password."));
		return User.withUsername(staffUser.getUsername())
				.password(staffUser.getPasswordHash())
				.authorities("ROLE_" + staffUser.getRole())
				.build();
	}
}
