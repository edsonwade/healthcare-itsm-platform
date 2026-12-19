package com.itsupport.commandcenter.catalog.api;

import com.itsupport.commandcenter.catalog.api.dto.CreateTagRequest;
import com.itsupport.commandcenter.catalog.api.dto.TagResponse;
import com.itsupport.commandcenter.catalog.api.dto.UpdateTagRequest;
import com.itsupport.commandcenter.catalog.application.CatalogCommandService;
import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Tags. Every signed-in role reads; only the owner writes. */
@RestController
@RequestMapping("/api/v1/tags")
@Tag(name = "Catalog")
public class TagController {

    private final CatalogQueryService queries;
    private final CatalogCommandService commands;

    public TagController(CatalogQueryService queries, CatalogCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "List the tags by name")
    @ApiResponse(responseCode = "200", description = "The tags")
    public List<TagResponse> tags() {
        return queries.tags().stream().map(TagResponse::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read one tag")
    @ApiResponse(responseCode = "200", description = "The tag")
    @ApiResponse(responseCode = "404", description = "No such tag")
    public TagResponse tag(@PathVariable UUID id) {
        return TagResponse.from(queries.tag(id));
    }

    @PostMapping
    @Operation(summary = "Create a tag (owner only)")
    @ApiResponse(responseCode = "201", description = "Created; Location points to it")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "409", description = "The name is already used")
    public ResponseEntity<TagResponse> create(@Valid @RequestBody CreateTagRequest request) {
        TagResponse created = TagResponse.from(commands.createTag(request.toCommand()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename or recolor a tag (owner only)")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such tag")
    @ApiResponse(responseCode = "409", description = "Name already used, or changed since it was read")
    public TagResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTagRequest request) {
        return TagResponse.from(commands.updateTag(request.toCommand(id)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an unused tag (owner only)")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such tag")
    @ApiResponse(responseCode = "409", description = "The tag is in use")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        commands.deleteTag(id);
        return ResponseEntity.noContent().build();
    }
}
