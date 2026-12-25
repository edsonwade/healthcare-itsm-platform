package com.itsupport.commandcenter.importexport.api;

import com.itsupport.commandcenter.importexport.application.ExportFile;
import com.itsupport.commandcenter.importexport.application.ExportTicketsService;
import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Export of tickets to a file. Owner only; each export is audited. */
@RestController
@RequestMapping("/api/v1/exports")
@Tag(name = "Export")
public class ExportController {

    private static final String STATUSES = "NEW|TO_DO|IN_PROGRESS|WAITING|RESOLVED|REOPENED|ARCHIVED";

    private final ExportTicketsService exports;

    public ExportController(ExportTicketsService exports) {
        this.exports = exports;
    }

    @GetMapping("/tickets")
    @Operation(summary = "Export tickets as CSV or Excel", description = "The 13 columns of the EasyVista list, "
            + "newest ticket first, with the filters of the ticket list. Text that a spreadsheet could run as a "
            + "formula starts with an apostrophe. Archived tickets are left out unless includeArchived=true or "
            + "status=ARCHIVED.")
    @ApiResponse(responseCode = "200", description = "The file")
    @ApiResponse(responseCode = "400", description = "Unknown format, invalid filter or no time zone")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "422", description = "Unknown time zone, or too many tickets for one file")
    public ResponseEntity<byte[]> tickets(
            @RequestParam @Pattern(regexp = "csv|xlsx") String format,
            @Parameter(description = "Time zone of the file's dates, for example Europe/Lisbon")
            @RequestParam String timeZone,
            @RequestParam(required = false) List<@Pattern(regexp = STATUSES) String> status,
            @RequestParam(required = false) List<@Pattern(regexp = "P[1-5]") String> priority,
            @RequestParam(required = false) UUID categoryId,
            @Parameter(description = "Text in the EasyVista reference or the subject")
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        ExportFile file = exports.export(format, timeZone, new TicketSearchQuery(
                status == null ? null : Set.copyOf(status), priority == null ? null : Set.copyOf(priority),
                categoryId, q, includeArchived, false));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.name()).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }
}
