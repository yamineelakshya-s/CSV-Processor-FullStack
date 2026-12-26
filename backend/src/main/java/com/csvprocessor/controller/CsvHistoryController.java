package com.csvprocessor.controller;

import com.csvprocessor.dto.DashboardStatsResponse;
import com.csvprocessor.exception.CsvProcessingException;
import com.csvprocessor.model.CsvImport;
import com.csvprocessor.repository.CsvImportRepository;
import com.csvprocessor.repository.ProcessingResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for import history, dashboard summary metrics, and safe deletion.
 */
@RestController
@RequestMapping("/api/csv")
public class CsvHistoryController {

    private final CsvImportRepository importRepository;
    private final ProcessingResultRepository resultRepository;

    public CsvHistoryController(CsvImportRepository importRepository,
                                ProcessingResultRepository resultRepository) {
        this.importRepository = importRepository;
        this.resultRepository = resultRepository;
    }

    @GetMapping("/imports")
    public ResponseEntity<List<CsvImport>> getAllImports() {
        return ResponseEntity.ok(importRepository.findAll());
    }

    @GetMapping("/imports/{id}")
    public ResponseEntity<CsvImport> getImportById(@PathVariable("id") Long id) {
        CsvImport csvImport = importRepository.findById(id)
                .orElseThrow(() -> new CsvProcessingException(
                        "CSV import with ID " + id + " was not found.", HttpStatus.NOT_FOUND));
        return ResponseEntity.ok(csvImport);
    }

    @DeleteMapping("/imports/{id}")
    public ResponseEntity<Map<String, Object>> deleteImport(@PathVariable("id") Long id) {
        int deleted = importRepository.deleteById(id);
        if (deleted == 0) {
            throw new CsvProcessingException(
                    "CSV import with ID " + id + " was not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "Import #" + id + " and its associated records were deleted.");
        return ResponseEntity.ok(body);
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<DashboardStatsResponse> getDashboardStats() {
        List<CsvImport> all = importRepository.findAll();
        int totalRows = 0;
        int totalValid = 0;
        int totalInvalid = 0;
        int totalDuplicates = 0;
        int totalActive = 0;
        int totalInactive = 0;

        for (CsvImport imp : all) {
            totalRows += imp.getTotalRows();
            totalValid += imp.getValidCount();
            totalInvalid += imp.getInvalidCount();
            totalDuplicates += imp.getDuplicateCount();
            totalActive += imp.getActiveCount();
            totalInactive += imp.getInactiveCount();
        }

        DashboardStatsResponse stats = new DashboardStatsResponse();
        stats.setTotalImports(all.size());
        stats.setTotalRows(totalRows);
        stats.setTotalValid(totalValid);
        stats.setTotalInvalid(totalInvalid);
        stats.setTotalDuplicates(totalDuplicates);
        stats.setTotalActive(totalActive);
        stats.setTotalInactive(totalInactive);
        stats.setTotalOperationsRun(resultRepository.countAll());
        stats.setRecentImports(importRepository.findRecent(6));
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("service", "CSV Processor Backend");
        return ResponseEntity.ok(body);
    }
}
