package com.pandora.identity.repository;

import com.pandora.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    @Query("""
            SELECT COUNT(u)
            FROM User u
            LEFT JOIN MemberCard mc ON mc.user = u
            WHERE u.role.name = com.pandora.identity.domain.RoleName.READER
               OR mc.id IS NOT NULL
            """)
    long countAllPatrons();

    @Query(
            value = """
                    SELECT u.id AS patronId,
                           u.username AS username,
                           u.fullName AS fullName,
                           u.email AS email,
                           u.phone AS phone,
                           mc.cardNumber AS cardNumber,
                           mc.status AS cardStatus,
                           mc.issuedDate AS issuedDate,
                           mc.expiryDate AS expiryDate,
                           mc.lockReason AS lockReason
                    FROM User u
                    LEFT JOIN MemberCard mc ON mc.user = u
                    WHERE (u.role.name = com.pandora.identity.domain.RoleName.READER OR mc.id IS NOT NULL)
                      AND (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR (mc.cardNumber IS NOT NULL AND LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                      AND (
                        :filterMode = 'ALL'
                        OR (:filterMode = 'ACTIVE' AND mc.id IS NOT NULL
                            AND mc.status = com.pandora.identity.domain.CardStatus.ACTIVE
                            AND mc.expiryDate >= :today)
                        OR (:filterMode = 'LOCKED' AND mc.id IS NOT NULL
                            AND mc.status = com.pandora.identity.domain.CardStatus.LOCKED)
                        OR (:filterMode = 'EXPIRED' AND mc.id IS NOT NULL AND (
                            mc.status = com.pandora.identity.domain.CardStatus.EXPIRED
                            OR (mc.status = com.pandora.identity.domain.CardStatus.ACTIVE AND mc.expiryDate < :today)
                        ))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(u)
                    FROM User u
                    LEFT JOIN MemberCard mc ON mc.user = u
                    WHERE (u.role.name = com.pandora.identity.domain.RoleName.READER OR mc.id IS NOT NULL)
                      AND (
                        LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                        OR (mc.cardNumber IS NOT NULL AND LOWER(mc.cardNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                      AND (
                        :filterMode = 'ALL'
                        OR (:filterMode = 'ACTIVE' AND mc.id IS NOT NULL
                            AND mc.status = com.pandora.identity.domain.CardStatus.ACTIVE
                            AND mc.expiryDate >= :today)
                        OR (:filterMode = 'LOCKED' AND mc.id IS NOT NULL
                            AND mc.status = com.pandora.identity.domain.CardStatus.LOCKED)
                        OR (:filterMode = 'EXPIRED' AND mc.id IS NOT NULL AND (
                            mc.status = com.pandora.identity.domain.CardStatus.EXPIRED
                            OR (mc.status = com.pandora.identity.domain.CardStatus.ACTIVE AND mc.expiryDate < :today)
                        ))
                      )
                    """
    )
    Page<PatronDirectoryProjection> searchPatronDirectory(
            @Param("keyword") String keyword,
            @Param("filterMode") String filterMode,
            @Param("today") LocalDate today,
            Pageable pageable
    );
}
