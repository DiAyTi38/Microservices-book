package com.pandora.identity.repository;

import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.MemberCard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface MemberCardRepository extends JpaRepository<MemberCard, Long> {

    Optional<MemberCard> findByCardNumber(String cardNumber);

    Optional<MemberCard> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    boolean existsByCardNumber(String cardNumber);

    long countByStatus(CardStatus status);

    @Query("""
            SELECT COUNT(mc) FROM MemberCard mc
            WHERE mc.status = com.pandora.identity.domain.CardStatus.ACTIVE
              AND mc.expiryDate >= :today
            """)
    long countEffectiveActiveCards(@Param("today") LocalDate today);

    @Query("""
            SELECT COUNT(mc) FROM MemberCard mc
            WHERE mc.status = com.pandora.identity.domain.CardStatus.EXPIRED
               OR (mc.status = com.pandora.identity.domain.CardStatus.ACTIVE AND mc.expiryDate < :today)
            """)
    long countEffectiveExpiredCards(@Param("today") LocalDate today);

    @Query("""
            SELECT mc.cardNumber AS cardNumber,
                   mc.status AS status,
                   mc.issuedDate AS issuedDate,
                   mc.expiryDate AS expiryDate,
                   mc.lockReason AS lockReason,
                   u.id AS patronId,
                   u.fullName AS fullName,
                   u.username AS username,
                   u.email AS email
            FROM MemberCard mc
            JOIN mc.user u
            WHERE mc.cardNumber = :cardNumber
            """)
    Optional<CardValidationProjection> findValidationProjectionByCardNumber(@Param("cardNumber") String cardNumber);

    @Query("""
            SELECT mc.cardNumber AS cardNumber,
                   mc.status AS status,
                   mc.issuedDate AS issuedDate,
                   mc.expiryDate AS expiryDate,
                   mc.lockReason AS lockReason,
                   u.id AS patronId,
                   u.fullName AS fullName,
                   u.username AS username,
                   u.email AS email
            FROM MemberCard mc
            JOIN mc.user u
            WHERE u.id = :userId
            """)
    Optional<CardValidationProjection> findValidationProjectionByUserId(@Param("userId") Long userId);

    @Query(
            value = """
                    SELECT mc FROM MemberCard mc
                    JOIN FETCH mc.user u
                    WHERE (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    )
                    """,
            countQuery = """
                    SELECT COUNT(mc) FROM MemberCard mc
                    JOIN mc.user u
                    WHERE (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    )
                    """
    )
    Page<MemberCard> searchPatrons(@Param("keyword") String keyword, Pageable pageable);

    @Query(
            value = """
                    SELECT mc FROM MemberCard mc
                    JOIN FETCH mc.user u
                    WHERE mc.status = :status
                      AND (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(mc) FROM MemberCard mc
                    JOIN mc.user u
                    WHERE mc.status = :status
                      AND (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """
    )
    Page<MemberCard> searchPatronsByStatus(@Param("status") CardStatus status,
                                           @Param("keyword") String keyword,
                                           Pageable pageable);
}
