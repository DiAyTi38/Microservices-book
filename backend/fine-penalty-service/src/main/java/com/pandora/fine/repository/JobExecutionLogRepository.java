package com.pandora.fine.repository;

import com.pandora.fine.entity.JobExecutionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JobExecutionLogRepository extends JpaRepository<JobExecutionLog, Long> {

    Optional<JobExecutionLog> findFirstByJobNameOrderByExecutedAtDesc(String jobName);

    Page<JobExecutionLog> findByJobNameOrderByExecutedAtDesc(String jobName, Pageable pageable);

    Page<JobExecutionLog> findAllByOrderByExecutedAtDesc(Pageable pageable);
}
