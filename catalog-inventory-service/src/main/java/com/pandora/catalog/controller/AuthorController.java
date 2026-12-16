package com.pandora.catalog.controller;

import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateAuthorRequest;
import com.pandora.catalog.dto.response.AuthorResponse;
import com.pandora.catalog.service.AuthorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/authors")
@RequiredArgsConstructor
@Tag(name = "Authors", description = "Author catalog management")
public class AuthorController {

    private final AuthorService authorService;

    @GetMapping
    @Operation(summary = "List or search authors")
    public ResponseEntity<PagedResponse<AuthorResponse>> listAuthors(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(authorService.listAuthors(keyword, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get author detail by id")
    public ResponseEntity<AuthorResponse> getAuthor(@PathVariable Long id) {
        return ResponseEntity.ok(authorService.getAuthor(id));
    }

    @PostMapping
    @Operation(summary = "Create a new author (LIBRARIAN/ADMIN)")
    public ResponseEntity<AuthorResponse> createAuthor(@Valid @RequestBody CreateAuthorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authorService.createAuthor(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing author (LIBRARIAN/ADMIN)")
    public ResponseEntity<AuthorResponse> updateAuthor(
            @PathVariable Long id,
            @Valid @RequestBody CreateAuthorRequest request
    ) {
        return ResponseEntity.ok(authorService.updateAuthor(id, request));
    }
}
