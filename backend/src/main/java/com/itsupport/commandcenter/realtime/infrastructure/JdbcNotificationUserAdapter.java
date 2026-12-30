package com.itsupport.commandcenter.realtime.infrastructure;

import com.itsupport.commandcenter.realtime.application.NotificationUserPort;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class JdbcNotificationUserAdapter implements NotificationUserPort {

    private final JdbcTemplate jdbc;

    JdbcNotificationUserAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UUID> allEnabledUserIds() {
        return jdbc.queryForList("SELECT id FROM app_users WHERE is_enabled = TRUE", UUID.class);
    }
}
