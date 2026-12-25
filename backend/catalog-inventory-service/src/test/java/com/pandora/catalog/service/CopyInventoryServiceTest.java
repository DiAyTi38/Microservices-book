package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Book;
import com.pandora.catalog.domain.entity.BookCopy;
import com.pandora.catalog.domain.enums.CopyStatus;
import com.pandora.catalog.dto.request.UpdateCopyStatusRequest;
import com.pandora.catalog.dto.response.CopyDetailResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.BookCopyRepository;
import com.pandora.catalog.repository.BookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CopyInventoryServiceTest {

    @Mock
    private BookCopyRepository bookCopyRepository;
    @Mock
    private BookRepository bookRepository;

    private CopyInventoryService copyInventoryService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        copyInventoryService = new CopyInventoryService(bookCopyRepository, bookRepository, fixedClock);
    }

    @Test
    void getCopyByBarcodeReturnsExpectedDetail() {
        Book book = Book.builder()
                .id(5L)
                .isbn("9781617294549")
                .title("Microservices Patterns")
                .shelfLocation("Floor 2 / Tech / Shelf 02")
                .build();
        BookCopy copy = BookCopy.builder()
                .id(9L)
                .book(book)
                .barcode("BC-0009")
                .status(CopyStatus.AVAILABLE)
                .build();

        when(bookCopyRepository.findByBarcodeWithBook("BC-0009")).thenReturn(Optional.of(copy));

        CopyDetailResponse response = copyInventoryService.getCopyByBarcode(" BC-0009 ");

        assertThat(response.copyId()).isEqualTo(9L);
        assertThat(response.barcode()).isEqualTo("BC-0009");
        assertThat(response.bookId()).isEqualTo(5L);
        assertThat(response.title()).isEqualTo("Microservices Patterns");
        assertThat(response.status()).isEqualTo("AVAILABLE");
        assertThat(response.shelfLocation()).isEqualTo("Floor 2 / Tech / Shelf 02");
    }

    @Test
    void updateCopyStatusWithExpectedStatusUpdatesAtomically() {
        Book book = Book.builder()
                .id(5L)
                .isbn("9781617294549")
                .title("Microservices Patterns")
                .shelfLocation("Floor 2 / Tech / Shelf 02")
                .build();
        BookCopy borrowedCopy = BookCopy.builder()
                .id(9L)
                .book(book)
                .barcode("BC-0009")
                .status(CopyStatus.BORROWED)
                .shelfLocation("Floor 2 / Tech / Shelf 02")
                .build();

        when(bookCopyRepository.updateStatusAtomically(
                eq("BC-0009"),
                eq(CopyStatus.AVAILABLE),
                eq(CopyStatus.BORROWED),
                any(OffsetDateTime.class)
        )).thenReturn(1);
        when(bookCopyRepository.findByBarcodeWithBook("BC-0009")).thenReturn(Optional.of(borrowedCopy));

        CopyDetailResponse response = copyInventoryService.updateCopyStatus(
                "BC-0009",
                new UpdateCopyStatusRequest(CopyStatus.AVAILABLE, CopyStatus.BORROWED)
        );

        assertThat(response.status()).isEqualTo("BORROWED");
        assertThat(response.barcode()).isEqualTo("BC-0009");
    }

    @Test
    void updateCopyStatusWhenExpectedStatusMismatchesThrowsConflict() {
        Book book = Book.builder().id(1L).isbn("9780134685991").title("Effective Java").shelfLocation("Shelf 01").build();
        BookCopy alreadyBorrowed = BookCopy.builder()
                .id(1L)
                .book(book)
                .barcode("BC-0001")
                .status(CopyStatus.BORROWED)
                .build();

        when(bookCopyRepository.updateStatusAtomically(
                eq("BC-0001"),
                eq(CopyStatus.AVAILABLE),
                eq(CopyStatus.BORROWED),
                any(OffsetDateTime.class)
        )).thenReturn(0);
        when(bookCopyRepository.findByBarcodeWithBook("BC-0001")).thenReturn(Optional.of(alreadyBorrowed));

        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(CopyStatus.AVAILABLE, CopyStatus.BORROWED)
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("COPY_STATUS_CONFLICT");
                });
    }

    @Test
    void updateCopyStatusWhenCopyMissingThrowsNotFound() {
        when(bookCopyRepository.updateStatusAtomically(
                eq("BC-9999"),
                eq(CopyStatus.AVAILABLE),
                eq(CopyStatus.BORROWED),
                any(OffsetDateTime.class)
        )).thenReturn(0);
        when(bookCopyRepository.findByBarcodeWithBook("BC-9999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-9999",
                new UpdateCopyStatusRequest(CopyStatus.AVAILABLE, CopyStatus.BORROWED)
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(be.getErrorCode()).isEqualTo("COPY_NOT_FOUND");
                });
    }

    @Test
    void manualStatusChangeOnBorrowedCopyWithoutExpectedThrowsConflict() {
        Book book = Book.builder().id(1L).isbn("9780134685991").title("Effective Java").shelfLocation("Shelf 01").build();
        BookCopy borrowed = BookCopy.builder()
                .id(1L)
                .book(book)
                .barcode("BC-0001")
                .status(CopyStatus.BORROWED)
                .build();
        when(bookCopyRepository.findByBarcodeWithBook("BC-0001")).thenReturn(Optional.of(borrowed));

        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(null, CopyStatus.MAINTENANCE),
                false
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getErrorCode()).isEqualTo("COPY_CURRENTLY_BORROWED");
                });
    }

    @Test
    void librarianCannotTransitionIntoOrOutOfBorrowedEvenWithExpectedStatus() {
        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(CopyStatus.AVAILABLE, CopyStatus.BORROWED),
                false
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(be.getErrorCode()).isEqualTo("FORBIDDEN_COPY_TRANSITION");
                });

        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(CopyStatus.BORROWED, CopyStatus.AVAILABLE),
                false
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(be.getErrorCode()).isEqualTo("FORBIDDEN_COPY_TRANSITION");
                });
    }

    @Test
    void librarianCanTransitionBetweenAvailableAndMaintenance() {
        Book book = Book.builder().id(1L).isbn("9780134685991").title("Effective Java").shelfLocation("Shelf 01").build();
        BookCopy available = BookCopy.builder()
                .id(1L)
                .book(book)
                .barcode("BC-0001")
                .status(CopyStatus.AVAILABLE)
                .build();
        when(bookCopyRepository.findByBarcodeWithBook("BC-0001")).thenReturn(Optional.of(available));
        when(bookCopyRepository.saveAndFlush(any(BookCopy.class))).thenAnswer(inv -> inv.getArgument(0));

        CopyDetailResponse response = copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(null, CopyStatus.MAINTENANCE),
                false
        );

        assertThat(response.status()).isEqualTo("MAINTENANCE");
    }

    @Test
    void librarianCannotPlaceCopyIntoUnsupportedHeldStatus_M7() {
        assertThatThrownBy(() -> copyInventoryService.updateCopyStatus(
                "BC-0001",
                new UpdateCopyStatusRequest(CopyStatus.AVAILABLE, CopyStatus.HELD),
                false
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(be.getErrorCode()).isEqualTo("HELD_STATUS_NOT_SUPPORTED");
                });
    }

    @Test
    void librarianCanReleaseLegacyHeldCopyBackToAvailable_M7() {
        Book book = Book.builder().id(10L).isbn("9780135957059").title("Pragmatic Programmer").shelfLocation("Shelf 01").build();
        BookCopy held = BookCopy.builder()
                .id(28L).book(book).barcode("BC-0028").status(CopyStatus.HELD).build();
        BookCopy released = BookCopy.builder()
                .id(28L).book(book).barcode("BC-0028").status(CopyStatus.AVAILABLE).build();

        when(bookCopyRepository.findByBarcodeWithBook("BC-0028")).thenReturn(Optional.of(held), Optional.of(released));
        when(bookCopyRepository.updateStatusAtomically(
                eq("BC-0028"), eq(CopyStatus.HELD), eq(CopyStatus.AVAILABLE), any(OffsetDateTime.class)
        )).thenReturn(1);

        CopyDetailResponse response = copyInventoryService.updateCopyStatus(
                "BC-0028",
                new UpdateCopyStatusRequest(CopyStatus.HELD, CopyStatus.AVAILABLE),
                false
        );

        assertThat(response.status()).isEqualTo("AVAILABLE");
    }
}
