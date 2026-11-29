package net.rolibrt.itp_reminder.utils;

import net.rolibrt.itp_reminder.models.Role;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoleSetConverterTest {

    private final RoleSetConverter converter = new RoleSetConverter();

    @Test
    void rolesAreStoredAsACommaSeparatedList() {
        assertThat(converter.convertToDatabaseColumn(List.of(Role.ADMIN, Role.MODERATOR))).isEqualTo("ADMIN,MODERATOR");
    }

    @Test
    void noRolesAreStoredAsAnEmptyText() {
        assertThat(converter.convertToDatabaseColumn(null)).isEmpty();
        assertThat(converter.convertToDatabaseColumn(List.of())).isEmpty();
    }

    @Test
    void storedRolesAreReadBackWithSpacesIgnored() {
        assertThat(converter.convertToEntityAttribute("ADMIN, MODERATOR")).containsExactly(Role.ADMIN, Role.MODERATOR);
    }

    @Test
    void anEmptyColumnMeansNoRoles() {
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToEntityAttribute("  ")).isEmpty();
    }
}
