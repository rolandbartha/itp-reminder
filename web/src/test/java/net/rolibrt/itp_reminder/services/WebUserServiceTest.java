package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class WebUserServiceTest {

    private final WebUserRepository repository = Mockito.mock(WebUserRepository.class);
    private final WebUserService service = new WebUserService(repository);

    @Test
    void findsAUserByEmail() {
        WebUser bob = new WebUser();
        bob.setUsername("Bob");
        bob.setEmail("bob@mail.com");
        Mockito.when(repository.findByEmail("bob@mail.com")).thenReturn(Optional.of(bob));

        assertThat(service.findByEmail("bob@mail.com")).hasValueSatisfying(user ->
                assertThat(user.getUsername()).isEqualTo("Bob"));
    }

    @Test
    void returnsNothingForAnUnknownEmail() {
        Mockito.when(repository.findByEmail("nobody@mail.com")).thenReturn(Optional.empty());

        assertThat(service.findByEmail("nobody@mail.com")).isEmpty();
    }
}
