package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.application.command.ChangePasswordCommand;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.PasswordPolicy;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Password changes (SECURITY_ARCHITECTURE.md §2). Verifies the current password, applies the
 * policy, stores a new Argon2id hash, clears the forced-change flag and increments the token
 * version so every token issued before stops working (ADR-019). The endpoint comes with TASK-012.
 */
@Service
public class PasswordCommandService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public PasswordCommandService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void changePassword(ChangePasswordCommand command) {
        AppUser user = users.findById(command.userId())
                .orElseThrow(() -> new NotFoundException("User not found."));
        if (command.currentPassword() == null
                || !passwordEncoder.matches(command.currentPassword(), user.getPasswordHash())) {
            throw new DomainRuleViolationException("Current password is incorrect.");
        }
        PasswordPolicy.check(user.getUsername(), command.newPassword());
        if (passwordEncoder.matches(command.newPassword(), user.getPasswordHash())) {
            throw new DomainRuleViolationException("New password must differ from the current password.");
        }
        user.changePasswordHash(passwordEncoder.encode(command.newPassword()));
    }
}
