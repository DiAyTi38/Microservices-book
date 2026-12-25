package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Author;
import com.pandora.catalog.domain.entity.Book;
import com.pandora.catalog.domain.entity.BookCopy;
import com.pandora.catalog.domain.entity.Category;
import com.pandora.catalog.domain.enums.CopyStatus;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateBookRequest;
import com.pandora.catalog.dto.response.BookResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.AuthorRepository;
import com.pandora.catalog.repository.BookCopyCountProjection;
import com.pandora.catalog.repository.BookCopyRepository;
import com.pandora.catalog.repository.BookRepository;
import com.pandora.catalog.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookCatalogServiceTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private AuthorRepository authorRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private BookCopyRepository bookCopyRepository;

    private BookCatalogService bookCatalogService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        bookCatalogService = new BookCatalogService(
                bookRepository, authorRepository, categoryRepository, bookCopyRepository, fixedClock
        );
    }

    @Test
    void searchBooksAggregatesCopyCountsAndSetsReservableFlag() {
        Author author = Author.builder().id(10L).name("Andrew Hunt").build();
        Category category = Category.builder().id(1L).name("Software").slug("software").build();
        Book book = Book.builder()
                .id(10L)
                .isbn("9780135957059")
                .title("The Pragmatic Programmer")
                .author(author)
                .category(category)
                .ddcCode("005.1")
                .shelfLocation("Floor 2 / Tech / Shelf 01")
                .featured(false)
                .build();

        when(bookRepository.searchBooks(anyBoolean(), anyString(), anyBoolean(), anyLong(), anyBoolean(), anyBoolean(), anyBoolean(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(book)));

        BookCopyCountProjection counts = new BookCopyCountProjection() {
            @Override public Long getBookId() { return 10L; }
            @Override public long getTotalCopies() { return 3L; }
            @Override public long getAvailableCopies() { return 0L; }
            @Override public long getBorrowedCopies() { return 1L; }
            @Override public long getHeldCopies() { return 2L; }
        };
        when(bookCopyRepository.countCopiesByBookIds(List.of(10L))).thenReturn(List.of(counts));

        PagedResponse<BookResponse> response = bookCatalogService.searchBooks(
                "pragmatic", null, null, false, 0, 20, "title", "asc"
        );

        assertThat(response.items()).hasSize(1);
        BookResponse item = response.items().getFirst();
        assertThat(item.totalCopies()).isEqualTo(3L);
        assertThat(item.availableCopies()).isZero();
        // M7: Spec v1.1 has no reservation flow; reservable must always be false
        assertThat(item.reservable()).isFalse();
    }

    @Test
    void createBookWithInitialCopiesGeneratesSequentialBarcodes() {
        Author author = Author.builder().id(5L).name("Chris Richardson").build();
        Category category = Category.builder().id(2L).name("Microservices").slug("microservices").build();

        when(bookRepository.existsByIsbnAndDeletedAtIsNull("9781617294549")).thenReturn(false);
        when(authorRepository.findById(5L)).thenReturn(Optional.of(author));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(category));
        when(bookRepository.saveAndFlush(any(Book.class))).thenAnswer(inv -> {
            Book b = inv.getArgument(0);
            b.setId(5L);
            return b;
        });
        when(bookCopyRepository.nextBarcodeSequenceValue()).thenReturn(31L, 32L);
        when(bookCopyRepository.existsByBarcode(anyString())).thenReturn(false);
        when(bookCopyRepository.countCopiesByBookIds(List.of(5L))).thenReturn(List.of());

        CreateBookRequest request = new CreateBookRequest(
                "9781617294549",
                "Microservices Patterns",
                null,
                5L,
                2L,
                "Manning",
                2018,
                "004.65",
                "Floor 2 / Tech / Shelf 02",
                null,
                null,
                true,
                2
        );

        BookResponse created = bookCatalogService.createBook(request);

        assertThat(created.id()).isEqualTo(5L);
        assertThat(created.isbn()).isEqualTo("9781617294549");
        verify(bookCopyRepository, times(2)).save(any(BookCopy.class));
        verify(bookCopyRepository).flush();
    }

    @Test
    void createBookDuplicateIsbnThrowsConflict() {
        when(bookRepository.existsByIsbnAndDeletedAtIsNull("9780134685991")).thenReturn(true);

        CreateBookRequest request = new CreateBookRequest(
                "9780134685991", "Effective Java", null, 1L, 1L,
                null, 2018, "005.133", "Floor 2 / Tech / Shelf 01",
                null, null, false, 0
        );

        assertThatThrownBy(() -> bookCatalogService.createBook(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("BOOK_ISBN_EXISTS");
                });
    }

    @Test
    void deleteBookWithBorrowedCopiesThrowsConflict() {
        Book book = Book.builder().id(1L).title("Effective Java").build();
        BookCopy borrowed = BookCopy.builder().id(11L).book(book).barcode("BC-0001").status(CopyStatus.BORROWED).build();
        when(bookRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(book));
        when(bookCopyRepository.findAllActiveByBookIdForUpdate(1L)).thenReturn(List.of(borrowed));

        assertThatThrownBy(() -> bookCatalogService.deleteBook(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("BOOK_HAS_ACTIVE_COPIES");
                });

        verify(bookRepository, never()).delete(any());
        verify(bookRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteBookSoftDeletesBookAndNonActiveCopiesUnderRowLock_M6() {
        Book book = Book.builder().id(2L).title("Clean Code").build();
        BookCopy available = BookCopy.builder().id(21L).book(book).barcode("BC-0021").status(CopyStatus.AVAILABLE).build();
        BookCopy lost = BookCopy.builder().id(22L).book(book).barcode("BC-0022").status(CopyStatus.LOST).build();
        when(bookRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(book));
        when(bookCopyRepository.findAllActiveByBookIdForUpdate(2L)).thenReturn(List.of(available, lost));

        bookCatalogService.deleteBook(2L);

        assertThat(book.getDeletedAt()).isNotNull();
        assertThat(available.getDeletedAt()).isNotNull();
        assertThat(lost.getDeletedAt()).isNotNull();
        verify(bookCopyRepository).saveAll(List.of(available, lost));
        verify(bookRepository).saveAndFlush(book);
        verify(bookRepository, never()).delete(any());
    }
}
