package com.taskflow.job;

import com.taskflow.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {
    private final JobService jobs;
    public JobController(JobService jobs) { this.jobs = jobs; }
    @PostMapping
    public ResponseEntity<JobResponse> create(@Valid @RequestBody JobRequest request) {
        var response = jobs.create(request);
        return ResponseEntity.created(URI.create("/api/v1/jobs/" + response.id())).body(response);
    }
    @GetMapping
    public PageResponse<JobResponse> list(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return jobs.list(page, size);
    }
    @GetMapping("/{id}") public JobResponse get(@PathVariable UUID id) { return jobs.get(id); }
    @PutMapping("/{id}") public JobResponse update(@PathVariable UUID id, @Valid @RequestBody JobRequest request) {
        return jobs.update(id, request);
    }
    @PostMapping("/{id}/enable") public JobResponse enable(@PathVariable UUID id) { return jobs.enable(id, true); }
    @PostMapping("/{id}/disable") public JobResponse disable(@PathVariable UUID id) { return jobs.enable(id, false); }
}
