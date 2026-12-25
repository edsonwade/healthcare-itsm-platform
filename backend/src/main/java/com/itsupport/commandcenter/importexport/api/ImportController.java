package com.itsupport.commandcenter.importexport.api;

import com.itsupport.commandcenter.importexport.api.dto.ConfirmImportRequest;
import com.itsupport.commandcenter.importexport.api.dto.MapStatusesRequest;
import com.itsupport.commandcenter.importexport.application.ImportConfirmService;
import com.itsupport.commandcenter.importexport.application.ImportPreviewService;
import com.itsupport.commandcenter.importexport.application.ImportProperties;
import com.itsupport.commandcenter.importexport.application.ImportQueryService;
import com.itsupport.commandcenter.importexport.application.ImportViews.ImportJobView;
import com.itsupport.commandcenter.importexport.application.ImportViews.ImportRowView;
import com.itsupport.commandcenter.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Import of the EasyVista list from a file: upload and preview, then confirm. Owner only. */
@RestController
@RequestMapping("/api/v1/imports")
@Tag(name = "Import")
public class ImportController {

    private final ImportPreviewService previews;
    private final ImportConfirmService confirmations;
    private final ImportQueryService queries;
    private final ImportProperties properties;

    public ImportController(ImportPreviewService previews, ImportConfirmService confirmations,
            ImportQueryService queries, ImportProperties properties) {
        this.previews = previews;
        this.confirmations = confirmations;
        this.queries = queries;
        this.properties = properties;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a file and preview its import", description = "Multipart part 'file': CSV, Excel "
            + "(.xlsx, first sheet) or JSON with the column titles of the EasyVista list. Counts the new, reopened, "
            + "changed and unchanged tickets. No ticket is changed.")
    @ApiResponse(responseCode = "201", description = "The preview; bad rows are counted and listed, not refused")
    @ApiResponse(responseCode = "400", description = "No file or no time zone")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "413", description = "Larger than the configured limit")
    @ApiResponse(responseCode = "422", description = "Not a readable file, a column is missing, or too many rows")
    public ResponseEntity<ImportJobView> preview(@RequestPart("file") MultipartFile file,
            @Parameter(description = "Time zone of the file's dates, for example Europe/Lisbon")
            @RequestParam String timeZone) throws IOException {
        long maxBytes = properties.maxFileSize().toBytes();
        if (file.getSize() > maxBytes) {
            throw new MaxUploadSizeExceededException(maxBytes);
        }
        UUID id = previews.preview(file.getOriginalFilename(), file.getBytes(), timeZone);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/imports/{id}").buildAndExpand(id).toUri()).body(queries.job(id));
    }

    @GetMapping("/{id}")
    @Operation(summary = "An import and its counts")
    @ApiResponse(responseCode = "200", description = "The import")
    @ApiResponse(responseCode = "404", description = "No such import")
    public ImportJobView job(@PathVariable UUID id) {
        return queries.job(id);
    }

    @GetMapping("/{id}/rows")
    @Operation(summary = "The rows of an import, in file order")
    @ApiResponse(responseCode = "200", description = "A page of rows")
    @ApiResponse(responseCode = "404", description = "No such import")
    public PageResponse<ImportRowView> rows(@PathVariable UUID id,
            @RequestParam(required = false) @Pattern(regexp = "VALID|INVALID|IMPORTED|SKIPPED|FAILED") String status,
            @RequestParam(required = false) @Pattern(regexp = "NEW|REOPENED|CHANGED|UNCHANGED") String kind,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return PageResponse.from(queries.rows(id, status, kind, page, size));
    }

    @PostMapping("/{id}/status-mappings")
    @Operation(summary = "Say what unknown statuses of the file stand for", description = "The rows are checked and "
            + "compared again; the answer is the new preview.")
    @ApiResponse(responseCode = "200", description = "The preview with the statuses applied")
    @ApiResponse(responseCode = "404", description = "No such import")
    @ApiResponse(responseCode = "409", description = "Already confirmed")
    @ApiResponse(responseCode = "422", description = "Not a ticket status")
    public ImportJobView mapStatuses(@PathVariable UUID id, @Valid @RequestBody MapStatusesRequest request) {
        previews.mapStatuses(id, request.meanings());
        return queries.job(id);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Import the valid rows of a preview", description = "Rows with errors are left out. "
            + "'duplicateStrategy' says what happens to tickets that exist: SKIP leaves them, UPDATE applies the "
            + "changes and reopenings the preview shows. Answers when the import has ended.")
    @ApiResponse(responseCode = "200", description = "The finished import with the outcome of its rows")
    @ApiResponse(responseCode = "400", description = "No choice for tickets that exist")
    @ApiResponse(responseCode = "404", description = "No such import")
    @ApiResponse(responseCode = "409", description = "Already confirmed")
    @ApiResponse(responseCode = "422", description = "No valid row")
    public ImportJobView confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmImportRequest request) {
        confirmations.confirm(id, request.duplicateStrategy());
        return queries.job(id);
    }
}
