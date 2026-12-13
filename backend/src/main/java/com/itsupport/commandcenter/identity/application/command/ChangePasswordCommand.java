package com.itsupport.commandcenter.identity.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * Change of the caller's own password (also the forced first change). Holds raw passwords in
 * memory only for the duration of the command; {@link #toString()} never prints them.
 */
public record ChangePasswordCommand(UUID userId, String currentPassword, String newPassword) {

    public ChangePasswordCommand {
        Objects.requireNonNull(userId, "userId");
    }

    @Override
    public String toString() {
        return "ChangePasswordCommand[userId=" + userId + "]";
    }
}
