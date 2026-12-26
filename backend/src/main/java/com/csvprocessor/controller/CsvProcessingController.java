package com.csvprocessor.controller;

import com.csvprocessor.dto.CsvProcessingResponse;
import com.csvprocessor.dto.CsvValidationResponse;
import com.csvprocessor.model.CsvImport;
import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.model.ProcessingResult;
import com.csvprocessor.service.CsvProcessingService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for executing the 5 original internship CSV operations,
 * validation, duplicate detection, search/filtering, and CSV downloads.
 */
@RestController
@RequestMapping("/api/csv")
public class CsvProcessingController {

    private final CsvProcessingService processingService;

    public CsvProcessingController(CsvProcessingService processingService) {
        this.processingService = processingService;
    }

    @PostMapping("/process/{id}")
    public ResponseEntity<CsvProcessingResponse> processCsv(
            @PathVariable("id") Long id,
            @RequestParam(value = "operation", required = false) String operationParam,
            @RequestBody(required = false) Map<String, String> body) {
        String operation = operationParam;
        if ((operation == null || operation.isBlank()) && body != null) {
            operation = body.get("operation");
        }
        CsvProcessingResponse response = processingService.processImport(id, operation);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/results/{id}")
    public ResponseEntity<List<ProcessingResult>> getSavedResults(@PathVariable("id") Long id) {
        return ResponseEntity.ok(processingService.getSavedResults(id));
    }

    @GetMapping("/validate/{id}")
    public ResponseEntity<CsvValidationResponse> validateImport(@PathVariable("id") Long id) {
        return ResponseEntity.ok(processingService.getValidationReport(id, false));
    }

    @GetMapping("/duplicates/{id}")
    public ResponseEntity<CsvValidationResponse> detectDuplicates(@PathVariable("id") Long id) {
        return ResponseEntity.ok(processingService.getValidationReport(id, true));
    }

    @GetMapping("/imports/{id}/records")
    public ResponseEntity<Map<String, Object>> getRecords(
            @PathVariable("id") Long id,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "active", required = false) String activeFlag) {
        CsvImport csvImport = processingService.getImportOrThrow(id);
        List<CsvRecord> records = processingService.searchAndFilterRecords(id, search, status, activeFlag);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("importInfo", csvImport);
        body.put("headers", csvImport.getHeaders());
        body.put("totalMatched", records.size());
        body.put("records", records);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/statistics/{id}")
    public ResponseEntity<CsvImport> getImportStatistics(@PathVariable("id") Long id) {
        return ResponseEntity.ok(processingService.getImportOrThrow(id));
    }

    @GetMapping("/export/{id}")
    public ResponseEntity<byte[]> exportProcessedCsv(@PathVariable("id") Long id) {
        CsvImport csvImport = processingService.getImportOrThrow(id);
        String csv = processingService.generateProcessedCsv(id);
        String baseName = csvImport.getOriginalFilename().replaceAll("(?i)\\.csv$", "");
        String downloadName = "processed_" + baseName + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/errors/{id}")
    public ResponseEntity<byte[]> exportErrorReport(@PathVariable("id") Long id) {
        CsvImport csvImport = processingService.getImportOrThrow(id);
        String csv = processingService.generateErrorReportCsv(id);
        String baseName = csvImport.getOriginalFilename().replaceAll("(?i)\\.csv$", "");
        String downloadName = "errors_" + baseName + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
