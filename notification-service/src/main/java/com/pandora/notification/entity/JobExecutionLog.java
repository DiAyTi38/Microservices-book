package com.pandora.notification.entity;

import com.pandora.notification.common.TimeConstants;
import com.pandora.notification.enums.JobExecutionStatus;
import com.pandora.notification.enums.JobTriggerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "job_execution_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobExecutionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false, length = 100)
    private String jobName;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 20)
    private JobTriggerType triggerType;

    @Column(name = "scanned_count", nullable = false)
    private int scannedCount;

    @Column(name = "affected_count", nullable = false)
    private int affectedCount;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private JobExecutionStatus status;

    @Column(name = "message", columnDefinition = "TEXT")
    private String message;

    @Column(name = "executed_at", nullable = false, updatable = false)
    private OffsetDateTime executedAt;

    @PrePersist
    void prePersist() {
        if (this.executedAt == null) {
            this.executedAt = OffsetDateTime.now(TimeConstants.VN_ZONE);
        }
    }
}
