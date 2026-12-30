package com.itsupport.commandcenter.ticket.api;

import com.itsupport.commandcenter.ticket.api.dto.AttachmentResponse;

import com.itsupport.commandcenter.ticket.api.dto.UpdateAttachmentMetadataRequest;

import com.itsupport.commandcenter.ticket.application.AttachmentContent;
import com.itsupport.commandcenter.ticket.application.AttachmentProperties;
import com.itsupport.commandcenter.ticket.application.AttachmentTooLargeException;
import com.itsupport.commandcenter.ticket.application.TicketAttachmentCommandService;
import com.itsupport.commandcenter.ticket.application.TicketAttachmentQueryService;
import com.itsupport.commandcenter.ticket.application.TicketAttachmentView;
import com.itsupport.commandcenter.ticket.application.command.UploadAttachmentCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import java.util.Map;

import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import org.springframework.web.bind.annotation.PostMapping;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Files attached to a ticket (SECURITY_ARCHITECTURE.md §6). Every signed-in role lists and
 * downloads; OWNER and ANALYST upload. There is no delete. Downloads are always offered as a file
 * to save ({@code Content-Disposition: attachment}), never rendered by the browser.
 */
@RestController
@RequestMapping("/api/v1/tickets/{ticketId}/attachments")
@Tag(name = "Tickets")
public class TicketAttachmentController {

    /** Served on every download: no sniffing, no scripts, no plugins, even if the file is opened inline. */
    static final String DOWNLOAD_CSP = "default-src 'none'; sandbox";

    private final TicketAttachmentQueryService queries;
    private final TicketAttachmentCommandService commands;
    private final AttachmentProperties properties;

    public TicketAttachmentController(TicketAttachmentQueryService queries, TicketAttachmentCommandService commands,
            AttachmentProperties properties) {
        this.queries = queries;
        this.commands = commands;
        this.properties = properties;
    }

    @GetMapping
    @Operation(summary = "The ticket's attachments, oldest first")
    @ApiResponse(responseCode = "200", description = "The attachments' metadata")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<AttachmentResponse> attachments(@PathVariable UUID ticketId) {
        return queries.attachments(ticketId).stream().map(AttachmentResponse::from).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Attach a file", description = "Multipart part 'file'. Accepted types and the size "
            + "limit are configured (app.attachments.*); the content must match the file's extension.")
    @ApiResponse(responseCode = "201", description = "Attached; Location points to its metadata")
    @ApiResponse(responseCode = "400", description = "No 'file' part")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "The ticket is archived")
    @ApiResponse(responseCode = "413", description = "Larger than the configured limit")
    @ApiResponse(responseCode = "422", description = "Name, type or content refused, or an empty file")
    public ResponseEntity<AttachmentResponse> upload(@PathVariable UUID ticketId,
            @RequestPart("file") MultipartFile file) throws IOException {
        long maxBytes = properties.maxBytes();
        if (file.getSize() > maxBytes) {
            throw new MaxUploadSizeExceededException(maxBytes);
        }
        TicketAttachmentView view;
        try (InputStream content = file.getInputStream()) {
            view = commands.upload(new UploadAttachmentCommand(ticketId, file.getOriginalFilename(), file.getSize(),
                    content));
        } catch (AttachmentTooLargeException tooLarge) {
            throw new MaxUploadSizeExceededException(tooLarge.maxBytes(), tooLarge);
        }
        AttachmentResponse created = AttachmentResponse.from(view);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{attachmentId}")
    @Operation(summary = "An attachment's metadata")
    @ApiResponse(responseCode = "200", description = "The metadata")
    @ApiResponse(responseCode = "404", description = "No such ticket or attachment")
    public AttachmentResponse attachment(@PathVariable UUID ticketId, @PathVariable UUID attachmentId) {
        return AttachmentResponse.from(queries.attachment(ticketId, attachmentId));
    }


    @PostMapping("/{attachmentId}/extract-text")
    @Operation(summary = "Extract text from an image attachment using local OCR (TASK-056)",
            description = "Returns the proposed text; the user reviews it before confirming via PATCH.")
    @ApiResponse(responseCode = "200", description = "The extracted text (may be empty)")
    @ApiResponse(responseCode = "404", description = "No such ticket or attachment")
    @ApiResponse(responseCode = "422", description = "Not an image, or OCR engine unavailable")
    public Map<String, String> extractText(@PathVariable UUID ticketId, @PathVariable UUID attachmentId) {
        String text = commands.extractText(ticketId, attachmentId);
        return Map.of("extractedText", text);
    }

    @PatchMapping("/{attachmentId}")
    @Operation(summary = "Update photo metadata (application, screen, confirmed text)")
    @ApiResponse(responseCode = "200", description = "Updated metadata")
    @ApiResponse(responseCode = "404", description = "No such ticket or attachment")
    @ApiResponse(responseCode = "409", description = "The ticket is archived")
    public AttachmentResponse updateMetadata(@PathVariable UUID ticketId, @PathVariable UUID attachmentId,
            @Valid @RequestBody UpdateAttachmentMetadataRequest request) {
        return AttachmentResponse.from(commands.updateMetadata(ticketId, attachmentId,
                request.affectedApplication(), request.screenLabel(), request.extractedText()));
    }


    @GetMapping("/{attachmentId}/content")
    @Operation(summary = "Download an attachment", description = "Always sent as a file to save "
            + "(Content-Disposition: attachment), with X-Content-Type-Options: nosniff.")
    @ApiResponse(responseCode = "200", description = "The file")
    @ApiResponse(responseCode = "404", description = "No such ticket or attachment")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID ticketId, @PathVariable UUID attachmentId) {
        AttachmentContent content = queries.content(ticketId, attachmentId);
        TicketAttachmentView attachment = content.attachment();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(attachment.fileName(), StandardCharsets.UTF_8).build());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Content-Security-Policy", DOWNLOAD_CSP);
        headers.setCacheControl(CacheControl.noStore().cachePrivate());
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.parseMediaType(attachment.contentType()))
                .contentLength(attachment.sizeBytes())
                .body(new InputStreamResource(content.stream()));
    }
}
