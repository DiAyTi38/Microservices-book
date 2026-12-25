package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Author;
import com.pandora.catalog.domain.entity.Book;
import com.pandora.catalog.domain.entity.BookCopy;
import com.pandora.catalog.domain.entity.Category;
import com.pandora.catalog.domain.enums.CopyStatus;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateBookRequest;
import com.pandora.catalog.dto.request.UpdateBookRequest;
import com.pandora.catalog.dto.response.BookResponse;
import com.pandora.catalog.dto.response.CatalogStatsResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.AuthorRepository;
import com.pandora.catalog.repository.BookCopyCountProjection;
import com.pandora.catalog.repository.BookCopyRepository;
import com.pandora.catalog.repository.BookRepository;
import com.pandora.catalog.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookCatalogService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "title", "isbn", "publishedYear", "ddcCode", "createdAt"
    );

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;
    private final BookCopyRepository bookCopyRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<BookResponse> searchBooks(
            String keyword,
            Long categoryId,
            Boolean featured,
            boolean availableOnly,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Sort sort = buildSort(sortBy, sortDir);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String keywordPattern = hasKeyword ? "%" + keyword.trim().toLowerCase() + "%" : "";
        boolean hasCategory = categoryId != null;
        Long safeCategoryId = hasCategory ? categoryId : 0L;
        boolean hasFeatured = featured != null;
        boolean safeFeatured = hasFeatured && featured;

        Page<Book> booksPage = bookRepository.searchBooks(
                hasKeyword,
                keywordPattern,
                hasCategory,
                safeCategoryId,
                hasFeatured,
                safeFeatured,
                availableOnly,
                pageable
        );

        List<Long> bookIds = booksPage.getContent().stream().map(Book::getId).toList();
        Map<Long, BookCopyCountProjection> countsByBookId = bookIds.isEmpty()
                ? Map.of()
                : bookCopyRepository.countCopiesByBookIds(bookIds).stream()
                        .collect(Collectors.toMap(BookCopyCountProjection::getBookId, Function.identity()));

        Page<BookResponse> mapped = booksPage.map(book -> toResponse(book, countsByBookId.get(book.getId())));
        return PagedResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public BookResponse getBookById(Long id) {
        Book book = bookRepository.findDetailById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "BOOK_NOT_FOUND",
                        "Book not found with id: " + id
                ));

        BookCopyCountProjection counts = bookCopyRepository.countCopiesByBookIds(List.of(id))
                .stream()
                .findFirst()
                .orElse(null);

        return toResponse(book, counts);
    }

    @Transactional(readOnly = true)
    public CatalogStatsResponse getCatalogStats() {
        long totalTitles = bookRepository.countByDeletedAtIsNull();
        long totalCopies = bookCopyRepository.countByDeletedAtIsNull();
        long availableCopies = bookCopyRepository.countByStatusAndDeletedAtIsNull(CopyStatus.AVAILABLE);
        long borrowedCopies = bookCopyRepository.countByStatusAndDeletedAtIsNull(CopyStatus.BORROWED);
        long heldCopies = bookCopyRepository.countByStatusAndDeletedAtIsNull(CopyStatus.HELD);
        long maintenanceCopies = bookCopyRepository.countByStatusAndDeletedAtIsNull(CopyStatus.MAINTENANCE);
        long lostCopies = bookCopyRepository.countByStatusAndDeletedAtIsNull(CopyStatus.LOST);
        long outOfStockTitles = bookCopyRepository.countBooksWithNoAvailableCopies();

        return new CatalogStatsResponse(
                totalTitles,
                totalCopies,
                availableCopies,
                borrowedCopies,
                heldCopies,
                maintenanceCopies,
                lostCopies,
                outOfStockTitles
        );
    }

    @Transactional
    public BookResponse createBook(CreateBookRequest request) {
        String isbn = request.isbn().trim();
        if (bookRepository.existsByIsbnAndDeletedAtIsNull(isbn)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "BOOK_ISBN_EXISTS",
                    "A book already exists with ISBN: " + isbn
            );
        }

        Author author = authorRepository.findById(request.authorId())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "AUTHOR_NOT_FOUND",
                        "Author not found with id: " + request.authorId()
                ));

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Category not found with id: " + request.categoryId()
                ));

        Book book = Book.builder()
                .isbn(isbn)
                .title(request.title().trim())
                .subtitle(trimToNull(request.subtitle()))
                .author(author)
                .category(category)
                .publisher(trimToNull(request.publisher()))
                .publishedYear(request.publishedYear())
                .ddcCode(request.ddcCode().trim())
                .shelfLocation(request.shelfLocation().trim())
                .description(trimToNull(request.description()))
                .coverImageUrl(trimToNull(request.coverImageUrl()))
                .featured(Boolean.TRUE.equals(request.featured()))
                .build();

        Book savedBook = bookRepository.saveAndFlush(book);

        int initialCopies = request.initialCopies() != null ? request.initialCopies() : 0;
        if (initialCopies > 0) {
            LocalDate today = LocalDate.now(clock);
            for (int i = 0; i < initialCopies; i++) {
                String barcode = allocateNextBarcode();
                BookCopy copy = BookCopy.builder()
                        .book(savedBook)
                        .barcode(barcode)
                        .status(CopyStatus.AVAILABLE)
                        .shelfLocation(savedBook.getShelfLocation())
                        .conditionNote("New")
                        .acquiredDate(today)
                        .build();
                bookCopyRepository.save(copy);
            }
            bookCopyRepository.flush();
        }

        BookCopyCountProjection counts = bookCopyRepository.countCopiesByBookIds(List.of(savedBook.getId()))
                .stream()
                .findFirst()
                .orElse(null);

        return toResponse(savedBook, counts);
    }

    @Transactional
    public BookResponse updateBook(Long id, UpdateBookRequest request) {
        Book book = bookRepository.findDetailById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "BOOK_NOT_FOUND",
                        "Book not found with id: " + id
                ));

        String isbn = request.isbn().trim();
        if (bookRepository.existsByIsbnAndIdNotAndDeletedAtIsNull(isbn, id)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "BOOK_ISBN_EXISTS",
                    "Another book already exists with ISBN: " + isbn
            );
        }

        Author author = authorRepository.findById(request.authorId())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "AUTHOR_NOT_FOUND",
                        "Author not found with id: " + request.authorId()
                ));

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Category not found with id: " + request.categoryId()
                ));

        book.setIsbn(isbn);
        book.setTitle(request.title().trim());
        book.setSubtitle(trimToNull(request.subtitle()));
        book.setAuthor(author);
        book.setCategory(category);
        book.setPublisher(trimToNull(request.publisher()));
        book.setPublishedYear(request.publishedYear());
        book.setDdcCode(request.ddcCode().trim());
        book.setShelfLocation(request.shelfLocation().trim());
        book.setDescription(trimToNull(request.description()));
        book.setCoverImageUrl(trimToNull(request.coverImageUrl()));
        if (request.featured() != null) {
            book.setFeatured(request.featured());
        }

        Book saved = bookRepository.saveAndFlush(book);
        BookCopyCountProjection counts = bookCopyRepository.countCopiesByBookIds(List.of(saved.getId()))
                .stream()
                .findFirst()
                .orElse(null);

        return toResponse(saved, counts);
    }

    /**
     * Soft-deletes a book and its non-active copies under PESSIMISTIC_WRITE row locks on all active copies (M6).
     * Prevents race conditions with concurrent S3 checkouts and preserves LOST/MAINTENANCE copy history.
     */
    @Transactional
    public void deleteBook(Long id) {
        Book book = bookRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "BOOK_NOT_FOUND",
                        "Book not found with id: " + id
                ));

        List<BookCopy> lockedCopies = bookCopyRepository.findAllActiveByBookIdForUpdate(id);
        boolean hasActiveCopies = lockedCopies.stream()
                .anyMatch(copy -> copy.getStatus() == CopyStatus.BORROWED || copy.getStatus() == CopyStatus.HELD);
        if (hasActiveCopies) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "BOOK_HAS_ACTIVE_COPIES",
                    "Cannot delete book id " + id + " while copies are BORROWED or HELD"
            );
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        for (BookCopy copy : lockedCopies) {
            copy.setDeletedAt(now);
            copy.setUpdatedAt(now);
        }
        if (!lockedCopies.isEmpty()) {
            bookCopyRepository.saveAll(lockedCopies);
        }
        book.setDeletedAt(now);
        book.setUpdatedAt(now);
        bookRepository.saveAndFlush(book);
    }

    private String allocateNextBarcode() {
        Long seq = bookCopyRepository.nextBarcodeSequenceValue();
        long candidate = (seq != null && seq > 0L) ? seq : Math.max(bookCopyRepository.count() + 1L, 1L);
        String barcode = formatBarcode(candidate);
        while (bookCopyRepository.existsByBarcode(barcode)) {
            Long nextSeq = bookCopyRepository.nextBarcodeSequenceValue();
            candidate = (nextSeq != null && nextSeq > candidate) ? nextSeq : (candidate + 1L);
            barcode = formatBarcode(candidate);
        }
        return barcode;
    }

    private String formatBarcode(long seq) {
        return String.format("BC-%04d", seq);
    }

    private Sort buildSort(String sortBy, String sortDir) {
        String field = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy)) ? sortBy : "id";
        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(direction, field);
    }

    private BookResponse toResponse(Book book, BookCopyCountProjection counts) {
        long totalCopies = counts != null ? counts.getTotalCopies() : 0L;
        long availableCopies = counts != null ? counts.getAvailableCopies() : 0L;
        long borrowedCopies = counts != null ? counts.getBorrowedCopies() : 0L;
        long heldCopies = counts != null ? counts.getHeldCopies() : 0L;

        return new BookResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getSubtitle(),
                book.getAuthor().getId(),
                book.getAuthor().getName(),
                book.getCategory().getId(),
                book.getCategory().getName(),
                book.getCategory().getSlug(),
                book.getPublisher(),
                book.getPublishedYear(),
                book.getDdcCode(),
                book.getShelfLocation(),
                book.getDescription(),
                book.getCoverImageUrl(),
                book.isFeatured(),
                totalCopies,
                availableCopies,
                borrowedCopies,
                heldCopies,
                false, // M7: Reservations are disabled in Spec v1.1; never advertise books as reservable
                book.getCreatedAt(),
                book.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
