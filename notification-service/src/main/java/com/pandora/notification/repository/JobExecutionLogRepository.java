package com.pandora.notification.repository;

import com.pandora.notification.entity.JobExecutionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobExecutionLogRepository extends JpaRepository<JobExecutionLog, Long> {

    Page<JobExecutionLog> findAllByOrderByExecutedAtDesc(Pageable pageable);
}
