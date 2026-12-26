package com.csvprocessor.service;

import com.csvprocessor.dto.CsvUploadResponse;
import com.csvprocessor.exception.CsvProcessingException;
import com.csvprocessor.model.CsvImport;
import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.repository.CsvImportRepository;
import com.csvprocessor.repository.CsvRecordRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles CSV file uploads, built-in sample dataset loading, parsing,
 * validation, duplicate detection, and transactional MySQL persistence.
 */
@Service
public class CsvUploadService {

    public static final int MAX_PREVIEW_RECORDS = 100;

    private static final Set<String> ALLOWED_SAMPLES = Set.of(
            "employees.csv",
            "students.csv",
            "sales.csv"
    );

    private final CsvImportRepository importRepository;
    private final CsvRecordRepository recordRepository;
    private final CsvValidationService validationService;
    private final CsvDuplicateService duplicateService;

    @Value("${csv.storage.uploads-dir:../uploads}")
    private String uploadsDir;

    @Value("${csv.storage.max-file-bytes:5242880}")
    private long maxFileBytes;

    public CsvUploadService(CsvImportRepository importRepository,
                            CsvRecordRepository recordRepository,
                            CsvValidationService validationService,
                            CsvDuplicateService duplicateService) {
        this.importRepository = importRepository;
        this.recordRepository = recordRepository;
        this.validationService = validationService;
        this.duplicateService = duplicateService;
    }

    /**
     * Metadata list of the three built-in sample datasets inside resources/sample-data/.
     */
    public List<Map<String, String>> listSampleDatasets() {
        List<Map<String, String>> samples = new ArrayList<>();
        samples.add(sampleMeta("employees.csv", "Employees Dataset",
                "ID, Name, Role, Status — Best for Name Extractor, Active Filter, quoted commas & trailing empty columns."));
        samples.add(sampleMeta("students.csv", "Students Dataset",
                "ID, Name, Department, Marks — Best for Row Echo, Column Counter & numeric validation."));
        samples.add(sampleMeta("sales.csv", "Sales Dataset",
                "TransactionID, Product, Quantity, Amount — Best for Summary Processor, filtering & numeric checks."));
        return samples;
    }

    private Map<String, String> sampleMeta(String filename, String title, String description) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("filename", filename);
        map.put("title", title);
        map.put("description", description);
        return map;
    }

    /**
     * Reads raw lines of a built-in sample CSV (for preview/info without requiring upload).
     */
    public List<String> readSampleLines(String filename) {
        String safeName = validateSampleName(filename);
        ClassPathResource resource = new ClassPathResource("sample-data/" + safeName);
        if (!resource.exists()) {
            throw new CsvProcessingException("Sample dataset not found: " + safeName, HttpStatus.NOT_FOUND);
        }
        try (InputStream is = resource.getInputStream()) {
            return readAllLines(is);
        } catch (IOException ex) {
            throw new CsvProcessingException("Failed to read sample dataset: " + safeName, ex);
        }
    }

    /**
     * Validates and imports a user-uploaded CSV file into MySQL inside a transaction.
     */
    @Transactional
    public CsvUploadResponse uploadCsvFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new CsvProcessingException("Please select a non-empty CSV file to upload.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new CsvProcessingException("Uploaded file has no valid filename.");
        }

        // Strip any client path prefix for safety
        originalName = Paths.get(originalName).getFileName().toString();
        if (!originalName.toLowerCase().endsWith(".csv")) {
            throw new CsvProcessingException("Invalid file type. Only .csv files are allowed.");
        }

        if (file.getSize() > maxFileBytes) {
            throw new CsvProcessingException("File size exceeds the 5 MB limit.", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        String storedName = UUID.randomUUID().toString().substring(0, 8) + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path uploadPath = saveUploadedFile(file, storedName);

        List<String> lines;
        try (InputStream is = Files.newInputStream(uploadPath)) {
            lines = readAllLines(is);
        } catch (IOException ex) {
            throw new CsvProcessingException("Failed to read uploaded CSV file.", ex);
        }

        return processAndPersist(originalName, storedName, lines);
    }

    /**
     * Loads one of the built-in sample CSV datasets into MySQL so users can
     * immediately run all 5 original tasks without manually uploading a file.
     */
    @Transactional
    public CsvUploadResponse loadSampleDataset(String filename) {
        String safeName = validateSampleName(filename);
        List<String> lines = readSampleLines(safeName);
        return processAndPersist(safeName, "sample:" + safeName, lines);
    }

    private CsvUploadResponse processAndPersist(String originalFilename, String storedFilename, List<String> lines) {
        if (lines == null || lines.isEmpty() || lines.stream().allMatch(l -> l == null || l.trim().isEmpty())) {
            throw new CsvProcessingException("The CSV file is empty and contains no header or records.");
        }

        // Find the first non-empty line as header
        int headerLineIdx = 0;
        while (headerLineIdx < lines.size() && lines.get(headerLineIdx).trim().isEmpty()) {
            headerLineIdx++;
        }

        String headerRaw = CsvParser.stripBom(lines.get(headerLineIdx));
        CsvParser.ParseResult parsedHeader = CsvParser.parseLine(headerRaw);
        List<String> headers = new ArrayList<>();
        for (String h : parsedHeader.fields()) {
            headers.add(h.trim());
        }

        if (headers.isEmpty()) {
            throw new CsvProcessingException("Could not parse header columns from the CSV file.");
        }

        List<CsvRecord> records = new ArrayList<>();
        int validCount = 0;
        int invalidCount = 0;
        int activeCount = 0;
        int inactiveCount = 0;

        for (int i = headerLineIdx + 1; i < lines.size(); i++) {
            String rawLine = lines.get(i);
            CsvParser.ParseResult parsed = CsvParser.parseLine(rawLine);

            CsvRecord record = new CsvRecord();
            record.setRowNumber(i + 1); // 1-based CSV line number matching Excel / editor
            record.setRawLine(rawLine == null ? "" : rawLine);

            validationService.validateRecord(record, headers, parsed);
            records.add(record);
        }

        // Detect duplicates across all parsed rows
        int duplicateCount = duplicateService.detectDuplicates(records);

        // Compute import summary counts
        for (CsvRecord r : records) {
            if ("VALID".equals(r.getRecordStatus())) {
                validCount++;
            } else {
                // INVALID, EMPTY, and DUPLICATE rows are counted as non-clean records
                invalidCount++;
            }
            if ("ACTIVE".equals(r.getActiveFlag())) {
                activeCount++;
            } else if ("INACTIVE".equals(r.getActiveFlag())) {
                inactiveCount++;
            }
        }

        CsvImport csvImport = new CsvImport();
        csvImport.setOriginalFilename(originalFilename);
        csvImport.setStoredFilename(storedFilename);
        csvImport.setTotalRows(records.size());
        csvImport.setTotalColumns(headers.size());
        csvImport.setActiveCount(activeCount);
        csvImport.setInactiveCount(inactiveCount);
        csvImport.setValidCount(validCount);
        csvImport.setInvalidCount(invalidCount);
        csvImport.setDuplicateCount(duplicateCount);
        csvImport.setProcessingStatus("UPLOADED");
        csvImport.setHeaderJson(CsvParser.toJsonStringArray(headers));
        csvImport.setHeaders(headers);

        Long importId = importRepository.save(csvImport);
        csvImport.setImportId(importId);
        recordRepository.saveAll(importId, records);

        // Re-fetch to include database-generated upload_date timestamp
        CsvImport saved = importRepository.findById(importId).orElse(csvImport);
        List<CsvRecord> previewRecords = records.size() > MAX_PREVIEW_RECORDS
                ? new ArrayList<>(records.subList(0, MAX_PREVIEW_RECORDS))
                : records;
        return new CsvUploadResponse(
                true,
                "Successfully imported '" + originalFilename + "' (" + records.size() + " rows, "
                        + headers.size() + " columns).",
                saved,
                headers,
                previewRecords
        );
    }

    private Path saveUploadedFile(MultipartFile file, String storedName) {
        try {
            Path dir = Paths.get(uploadsDir).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path target = dir.resolve(storedName).normalize();
            if (!target.startsWith(dir)) {
                throw new CsvProcessingException("Invalid upload file path.");
            }
            try (InputStream is = file.getInputStream()) {
                Files.copy(is, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        } catch (IOException ex) {
            throw new CsvProcessingException("Could not save uploaded file to server disk.", ex);
        }
    }

    private List<String> readAllLines(InputStream is) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    private String validateSampleName(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new CsvProcessingException("Sample filename is required.");
        }
        String normalized = filename.trim().toLowerCase();
        if (!ALLOWED_SAMPLES.contains(normalized)) {
            throw new CsvProcessingException("Unknown sample dataset '" + filename
                    + "'. Allowed: employees.csv, students.csv, sales.csv.", HttpStatus.NOT_FOUND);
        }
        return normalized;
    }
}
