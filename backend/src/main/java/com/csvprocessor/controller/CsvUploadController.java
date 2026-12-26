package com.csvprocessor.controller;

import com.csvprocessor.dto.CsvUploadResponse;
import com.csvprocessor.service.CsvUploadService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * REST Controller for uploading CSV files and loading the three built-in sample datasets.
 */
@RestController
@RequestMapping("/api/csv")
public class CsvUploadController {

    private final CsvUploadService uploadService;

    public CsvUploadController(CsvUploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping("/upload")
    public ResponseEntity<CsvUploadResponse> uploadCsv(@RequestParam("file") MultipartFile file) {
        CsvUploadResponse response = uploadService.uploadCsvFile(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/samples")
    public ResponseEntity<List<Map<String, String>>> listSamples() {
        return ResponseEntity.ok(uploadService.listSampleDatasets());
    }

    @PostMapping("/samples/{filename}")
    public ResponseEntity<CsvUploadResponse> loadSample(@PathVariable("filename") String filename) {
        CsvUploadResponse response = uploadService.loadSampleDataset(filename);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
