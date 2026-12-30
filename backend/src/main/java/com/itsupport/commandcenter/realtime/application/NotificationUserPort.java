package com.itsupport.commandcenter.realtime.application;

import java.util.List;
import java.util.UUID;

/**
 * Port: the set of users who receive notifications. The realtime module does not depend on the
 * identity domain; this port is implemented in {@code realtime.infrastructure}.
 */
public interface NotificationUserPort {

    List<UUID> allEnabledUserIds();
}
