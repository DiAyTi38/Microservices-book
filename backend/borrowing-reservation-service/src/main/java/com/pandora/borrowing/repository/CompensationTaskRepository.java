package com.pandora.borrowing.repository;

import com.pandora.borrowing.domain.entity.CompensationTask;
import com.pandora.borrowing.domain.enums.CompensationTaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface CompensationTaskRepository extends JpaRepository<CompensationTask, Long> {

    List<CompensationTask> findTop20ByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
            CompensationTaskStatus status,
            OffsetDateTime now
    );

    List<CompensationTask> findByStatusInOrderByCreatedAtDesc(Collection<CompensationTaskStatus> statuses);
}
