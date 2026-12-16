package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Book;
import com.pandora.catalog.domain.entity.BookCopy;
import com.pandora.catalog.domain.enums.CopyStatus;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateCopyRequest;
import com.pandora.catalog.dto.request.UpdateCopyStatusRequest;
import com.pandora.catalog.dto.response.BookCopyResponse;
import com.pandora.catalog.dto.response.CopyDetailResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.BookCopyRepository;
import com.pandora.catalog.repository.BookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CopyInventoryService {

    private final BookCopyRepository bookCopyRepository;
    private final BookRepository bookRepository;
    private final Clock clock;

    /**
     * Exact contract consumed by borrowing-reservation-service (Dev 3) and Circulation Desk POS.
     */
    @Transactional(readOnly = true)
    public CopyDetailResponse getCopyByBarcode(String barcode) {
        String cleanBarcode = barcode.trim();
        BookCopy copy = findCopyOrThrow(cleanBarcode);
        return toCopyDetailResponse(copy);
    }

    @Transactional(readOnly = true)
    public List<BookCopyResponse> getCopiesByBookId(Long bookId) {
        if (!bookRepository.existsById(bookId)) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "BOOK_NOT_FOUND",
                    "Book not found with id: " + bookId
            );
        }
        return bookCopyRepository.findAllByBookIdOrderByBarcodeAsc(bookId).stream()
                .map(this::toBookCopyResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PagedResponse<BookCopyResponse> searchCopies(
            Long bookId,
            CopyStatus status,
            String keyword,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        boolean hasBookId = bookId != null;
        Long safeBookId = hasBookId ? bookId : 0L;
        boolean hasStatus = status != null;
        CopyStatus safeStatus = hasStatus ? status : CopyStatus.AVAILABLE;
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String keywordPattern = hasKeyword ? "%" + keyword.trim().toLowerCase() + "%" : "";

        Page<BookCopyResponse> result = bookCopyRepository.searchCopies(
                        hasBookId,
                        safeBookId,
                        hasStatus,
                        safeStatus,
                        hasKeyword,
                        keywordPattern,
                        PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "barcode"))
                )
                .map(this::toBookCopyResponse);
        return PagedResponse.from(result);
    }

    @Transactional
    public BookCopyResponse addCopyToBook(Long bookId, CreateCopyRequest request) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "BOOK_NOT_FOUND",
                        "Book not found with id: " + bookId
                ));

        String cleanBarcode = request.barcode().trim();
        if (bookCopyRepository.existsByBarcode(cleanBarcode)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COPY_BARCODE_EXISTS",
                    "Physical copy barcode already exists: " + cleanBarcode
            );
        }

        String effectiveShelf = (request.shelfLocation() != null && !request.shelfLocation().isBlank())
                ? request.shelfLocation().trim()
                : book.getShelfLocation();

        BookCopy copy = BookCopy.builder()
                .book(book)
                .barcode(cleanBarcode)
                .status(CopyStatus.AVAILABLE)
                .shelfLocation(effectiveShelf)
                .conditionNote(trimToNull(request.conditionNote()))
                .acquiredDate(LocalDate.now(clock))
                .build();

        BookCopy saved = bookCopyRepository.saveAndFlush(copy);
        return toBookCopyResponse(saved);
    }

    /**
     * Race-condition safe status transition used by borrowing-reservation-service (Dev 3)
     * during check-out (AVAILABLE -> BORROWED), check-in (BORROWED -> AVAILABLE), and compensating rollback.
     */
    @Transactional
    public CopyDetailResponse updateCopyStatus(String barcode, UpdateCopyStatusRequest request) {
        String cleanBarcode = barcode.trim();
        CopyStatus newStatus = request.newStatus();

        if (request.expectedCurrentStatus() != null) {
            int updated = bookCopyRepository.updateStatusAtomically(
                    cleanBarcode,
                    request.expectedCurrentStatus(),
                    newStatus,
                    OffsetDateTime.now(clock)
            );
            if (updated == 0) {
                BookCopy existing = findCopyOrThrow(cleanBarcode);
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "COPY_STATUS_CONFLICT",
                        "Book copy " + cleanBarcode + " is currently " + existing.getStatus()
                                + " (expected " + request.expectedCurrentStatus() + ")"
                );
            }
            return toCopyDetailResponse(findCopyOrThrow(cleanBarcode));
        }

        BookCopy copy = findCopyOrThrow(cleanBarcode);
        if (copy.getStatus() == CopyStatus.BORROWED && newStatus != CopyStatus.BORROWED) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COPY_CURRENTLY_BORROWED",
                    "Cannot manually change status of BORROWED copy " + cleanBarcode + " without expectedCurrentStatus"
            );
        }

        copy.setStatus(newStatus);
        copy.setUpdatedAt(OffsetDateTime.now(clock));
        BookCopy saved = bookCopyRepository.saveAndFlush(copy);
        return toCopyDetailResponse(saved);
    }

    private BookCopy findCopyOrThrow(String cleanBarcode) {
        return bookCopyRepository.findByBarcodeWithBook(cleanBarcode)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "COPY_NOT_FOUND",
                        "Physical book copy not found: " + cleanBarcode
                ));
    }

    private CopyDetailResponse toCopyDetailResponse(BookCopy copy) {
        return new CopyDetailResponse(
                copy.getId(),
                copy.getBarcode(),
                copy.getBook().getId(),
                copy.getBook().getIsbn(),
                copy.getBook().getTitle(),
                copy.getStatus().name(),
                copy.resolveEffectiveShelfLocation()
        );
    }

    private BookCopyResponse toBookCopyResponse(BookCopy copy) {
        return new BookCopyResponse(
                copy.getId(),
                copy.getBarcode(),
                copy.getBook().getId(),
                copy.getBook().getIsbn(),
                copy.getBook().getTitle(),
                copy.getStatus().name(),
                copy.resolveEffectiveShelfLocation(),
                copy.getConditionNote(),
                copy.getAcquiredDate(),
                copy.getUpdatedAt()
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
