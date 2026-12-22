package com.pandora.catalog.repository;

public interface BookCopyCountProjection {
    Long getBookId();

    long getTotalCopies();

    long getAvailableCopies();

    long getBorrowedCopies();

    long getHeldCopies();
}
