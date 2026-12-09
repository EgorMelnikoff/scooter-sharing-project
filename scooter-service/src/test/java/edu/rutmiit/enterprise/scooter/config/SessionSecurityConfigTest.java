package edu.rutmiit.enterprise.scooter.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.AuthorityUtils;

import static org.assertj.core.api.Assertions.assertThat;

class SessionSecurityConfigTest {
    private final SessionSecurityConfig configuration = new SessionSecurityConfig();

    @Test
    void passwordsAreHashedAndFleetManagerGetsBothRoles() {
        var encoder = configuration.passwordEncoder();
        var users = configuration.users(encoder);
        var fleet_manager = users.loadUserByUsername("fleet_manager");

        assertThat(fleet_manager.getPassword()).isNotEqualTo("fleet_manager");
        assertThat(encoder.matches("fleet_manager", fleet_manager.getPassword())).isTrue();
        assertThat(AuthorityUtils.authorityListToSet(fleet_manager.getAuthorities()))
                .containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_FLEET_MANAGER");
        var mechanic = users.loadUserByUsername("mechanic");
        assertThat(AuthorityUtils.authorityListToSet(mechanic.getAuthorities()))
                .containsExactly("ROLE_MECHANIC");
    }
}
