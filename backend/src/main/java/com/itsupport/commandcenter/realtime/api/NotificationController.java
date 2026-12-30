package com.itsupport.commandcenter.realtime.api;

import com.itsupport.commandcenter.realtime.api.dto.NotificationResponse;
import com.itsupport.commandcenter.realtime.api.dto.UnreadCountResponse;
import com.itsupport.commandcenter.realtime.application.NotificationCommandService;
import com.itsupport.commandcenter.realtime.application.NotificationQueryService;
import com.itsupport.commandcenter.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
public class NotificationController {

    private final NotificationQueryService queries;
    private final NotificationCommandService commands;

    public NotificationController(NotificationQueryService queries, NotificationCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "List the signed-in user's notifications, newest first")
    @ApiResponse(responseCode = "200", description = "Paged list of notifications")
    public ResponseEntity<PageResponse<NotificationResponse>> list(
            @AuthenticationPrincipal Jwt principal,
            @PageableDefault(size = 20) Pageable pageable) {
        UUID userId = userId(principal);
        return ResponseEntity.ok(PageResponse.from(queries.list(userId, pageable), NotificationResponse::from));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Count of unread notifications for the signed-in user")
    @ApiResponse(responseCode = "200", description = "Unread count")
    public ResponseEntity<UnreadCountResponse> unreadCount(@AuthenticationPrincipal Jwt principal) {
        return ResponseEntity.ok(new UnreadCountResponse(queries.unreadCount(userId(principal))));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark one notification as read")
    @ApiResponse(responseCode = "204", description = "Marked as read")
    @ApiResponse(responseCode = "404", description = "Notification not found")
    @ApiResponse(responseCode = "403", description = "Not your notification")
    public ResponseEntity<Void> markRead(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        commands.markRead(id, userId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mark-all-read")
    @Operation(summary = "Mark all of the signed-in user's notifications as read")
    @ApiResponse(responseCode = "204", description = "All marked as read")
    public ResponseEntity<Void> markAllRead(@AuthenticationPrincipal Jwt principal) {
        commands.markAllRead(userId(principal));
        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }
}
