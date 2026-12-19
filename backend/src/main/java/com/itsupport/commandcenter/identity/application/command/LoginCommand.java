package com.itsupport.commandcenter.identity.application.command;

/** Username and password sign-in. {@link #toString()} never prints the password. */
public record LoginCommand(String username, String password) {

    @Override
    public String toString() {
        return "LoginCommand[username=" + username + "]";
    }
}
