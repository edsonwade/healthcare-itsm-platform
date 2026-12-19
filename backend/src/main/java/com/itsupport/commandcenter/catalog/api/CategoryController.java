package com.itsupport.commandcenter.catalog.api;

import com.itsupport.commandcenter.catalog.api.dto.CategoryResponse;
import com.itsupport.commandcenter.catalog.api.dto.CreateCategoryRequest;
import com.itsupport.commandcenter.catalog.api.dto.UpdateCategoryRequest;
import com.itsupport.commandcenter.catalog.application.CatalogCommandService;
import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Categories and subcategories. Every signed-in role reads; only the owner writes. */
@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Catalog")
public class CategoryController {

    private final CatalogQueryService queries;
    private final CatalogCommandService commands;

    public CategoryController(CatalogQueryService queries, CatalogCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "The category tree", description = "Top-level categories with their subcategories, "
            + "ordered by sort order then name. Inactive entries only with includeInactive=true.")
    @ApiResponse(responseCode = "200", description = "The tree")
    public List<CategoryResponse> tree(
            @Parameter(description = "Also return inactive categories and subcategories")
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return queries.categoryTree(includeInactive).stream().map(CategoryResponse::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "One category with all its subcategories, or one subcategory")
    @ApiResponse(responseCode = "200", description = "The category")
    @ApiResponse(responseCode = "404", description = "No such category")
    public CategoryResponse category(@PathVariable UUID id) {
        return CategoryResponse.from(queries.category(id));
    }

    @PostMapping
    @Operation(summary = "Create a category, or a subcategory when parentId is given (owner only)")
    @ApiResponse(responseCode = "201", description = "Created; Location points to it")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "The parent does not exist")
    @ApiResponse(responseCode = "409", description = "The name is already used at that level")
    @ApiResponse(responseCode = "422", description = "The parent is itself a subcategory")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CreateCategoryRequest request) {
        CategoryResponse created = CategoryResponse.from(commands.createCategory(request.toCommand()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename, describe, reorder or (de)activate a category (owner only)")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such category")
    @ApiResponse(responseCode = "409", description = "Name already used, or changed since it was read")
    public CategoryResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateCategoryRequest request) {
        return CategoryResponse.from(commands.updateCategory(request.toCommand(id)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an unused category without subcategories (owner only)")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such category")
    @ApiResponse(responseCode = "409", description = "It has subcategories or is in use: deactivate it instead")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        commands.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }
}
