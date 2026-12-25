package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PerformanceAccessTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID OWN = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    private final PerformanceReadPort reads = mock(PerformanceReadPort.class);
    private final PerformanceAccess access = new PerformanceAccess(reads);

    @Test
    void shouldLetTheOwnerReadEveryoneOrOneAnalyst() {
        assertThat(access.analystFor(user("OWNER"), null)).isNull();
        assertThat(access.analystFor(user("OWNER"), OTHER)).isEqualTo(OTHER);
    }

    @Test
    void shouldLimitAnAnalystToTheirOwnFigures() {
        when(reads.analystOfUser(USER)).thenReturn(Optional.of(OWN));

        assertThat(access.analystFor(user("ANALYST"), null)).isEqualTo(OWN);
        assertThat(access.analystFor(user("ANALYST"), OWN)).isEqualTo(OWN);
        assertThatThrownBy(() -> access.analystFor(user("ANALYST"), OTHER))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void shouldRefuseAnAnalystWithoutProfileInsteadOfShowingEveryone() {
        when(reads.analystOfUser(USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.analystFor(user("ANALYST"), null))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void shouldRefuseViewers() {
        assertThatThrownBy(() -> access.analystFor(user("VIEWER"), null))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    private static CurrentUserView user(String role) {
        return new CurrentUserView(USER, "user", "User", role, "UTC", false);
    }
}
