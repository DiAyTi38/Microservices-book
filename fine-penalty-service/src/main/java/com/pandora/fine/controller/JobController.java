package com.pandora.fine.controller;

import com.pandora.fine.common.PagedResponse;
import com.pandora.fine.dto.response.JobExecutionLogResponse;
import com.pandora.fine.dto.response.JobStatusResponse;
import com.pandora.fine.enums.JobTriggerType;
import com.pandora.fine.service.OverdueScanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fines/jobs")
@RequiredArgsConstructor
@Tag(name = "Background Jobs", description = "Overdue fine scanner monitoring and manual Trigger Run Now")
public class JobController {

    private final OverdueScanService overdueScanService;

    @PostMapping("/overdue-scan/trigger")
    @Operation(summary = "Trigger Run Now: manually execute overdue fine scanner and card lock job")
    public JobExecutionLogResponse triggerOverdueScan() {
        return overdueScanService.runOverdueScan(JobTriggerType.MANUAL);
    }

    @GetMapping("/status")
    @Operation(summary = "Get current status and latest execution summary of the overdue fine scanner")
    public JobStatusResponse getJobStatus() {
        return overdueScanService.getJobStatus();
    }

    @GetMapping("/logs")
    @Operation(summary = "Get paginated execution logs for the overdue fine scanner")
    public PagedResponse<JobExecutionLogResponse> getJobLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return overdueScanService.getJobLogs(pageable);
    }
}
