package com.pandora.catalog.controller;

import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateBookRequest;
import com.pandora.catalog.dto.request.CreateCopyRequest;
import com.pandora.catalog.dto.request.UpdateBookRequest;
import com.pandora.catalog.dto.response.BookCopyResponse;
import com.pandora.catalog.dto.response.BookResponse;
import com.pandora.catalog.dto.response.CatalogStatsResponse;
import com.pandora.catalog.service.BookCatalogService;
import com.pandora.catalog.service.CopyInventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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

import java.util.List;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
@Tag(name = "Books & Holdings", description = "Book catalog search, CRUD, and copy holdings")
public class BookController {

    private final BookCatalogService bookCatalogService;
    private final CopyInventoryService copyInventoryService;

    @GetMapping({"", "/search"})
    @Operation(summary = "Search and filter books by title, author, ISBN, DDC, category, or availability")
    public ResponseEntity<PagedResponse<BookResponse>> searchBooks(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(defaultValue = "false") boolean availableOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        return ResponseEntity.ok(bookCatalogService.searchBooks(
                keyword, categoryId, featured, availableOnly, page, size, sortBy, sortDir
        ));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get catalog & inventory summary KPIs (LIBRARIAN/ADMIN)")
    public ResponseEntity<CatalogStatsResponse> getCatalogStats() {
        return ResponseEntity.ok(bookCatalogService.getCatalogStats());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get full book detail and availability counts")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookCatalogService.getBookById(id));
    }

    @GetMapping("/{id}/copies")
    @Operation(summary = "List all physical copies (barcodes & statuses) of a book")
    public ResponseEntity<List<BookCopyResponse>> getBookCopies(@PathVariable Long id) {
        return ResponseEntity.ok(copyInventoryService.getCopiesByBookId(id));
    }

    @PostMapping
    @Operation(summary = "Add a new book title (and optional initial copies) (LIBRARIAN/ADMIN)")
    public ResponseEntity<BookResponse> createBook(@Valid @RequestBody CreateBookRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookCatalogService.createBook(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update book metadata and shelf location (LIBRARIAN/ADMIN)")
    public ResponseEntity<BookResponse> updateBook(
            @PathVariable Long id,
            @Valid @RequestBody UpdateBookRequest request
    ) {
        return ResponseEntity.ok(bookCatalogService.updateBook(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a book title if no copies are BORROWED or HELD (LIBRARIAN/ADMIN)")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id) {
        bookCatalogService.deleteBook(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/copies")
    @Operation(summary = "Add a physical copy barcode to an existing book (LIBRARIAN/ADMIN)")
    public ResponseEntity<BookCopyResponse> addCopyToBook(
            @PathVariable Long id,
            @Valid @RequestBody CreateCopyRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(copyInventoryService.addCopyToBook(id, request));
    }
}
