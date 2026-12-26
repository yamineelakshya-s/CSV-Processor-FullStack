package com.csvprocessor.service;

import com.csvprocessor.dto.CsvProcessingResponse;
import com.csvprocessor.dto.CsvValidationResponse;
import com.csvprocessor.exception.CsvProcessingException;
import com.csvprocessor.model.CsvImport;
import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.model.ProcessingResult;
import com.csvprocessor.repository.CsvImportRepository;
import com.csvprocessor.repository.CsvRecordRepository;
import com.csvprocessor.repository.ProcessingResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implements ALL FIVE original AICTE-EduSkills internship CSV processing operations
 * using pure Core Java logic, plus validation report, duplicate detection, search,
 * filtering, and CSV export generation.
 *
 * Exact original JSON output formats preserved from the internship report:
 * 1. ROW_ECHO          -> [{"row":["101,John,Developer,Active"]},...]
 * 2. COLUMN_COUNTER    -> [{"cols":["4"]},...]
 * 3. NAME_EXTRACTOR    -> [{"name":["John"]},...] or {"name":[]}
 * 4. ACTIVE_FILTER     -> [{"status":["active"]}, {"status":[]},...]
 * 5. SUMMARY_PROCESSOR -> [{"csv":["101:John"]},...] or {"csv":[]}
 */
@Service
public class CsvProcessingService {

    private final CsvImportRepository importRepository;
    private final CsvRecordRepository recordRepository;
    private final ProcessingResultRepository resultRepository;
    private final CsvValidationService validationService;

    public CsvProcessingService(CsvImportRepository importRepository,
                                CsvRecordRepository recordRepository,
                                ProcessingResultRepository resultRepository,
                                CsvValidationService validationService) {
        this.importRepository = importRepository;
        this.recordRepository = recordRepository;
        this.resultRepository = resultRepository;
        this.validationService = validationService;
    }

    /**
     * Runs one of the 5 original tasks on a stored import, saves the JSON result in
     * MySQL (`processing_results`), and updates import status to PROCESSED.
     */
    @Transactional
    public CsvProcessingResponse processImport(Long importId, String operation) {
        CsvImport csvImport = getImportOrThrow(importId);
        List<CsvRecord> records = recordRepository.findByImportId(importId);
        List<String> headers = csvImport.getHeaders() != null ? csvImport.getHeaders() : List.of();

        String normalizedOp = normalizeOperation(operation);
        List<String> rawLines = new ArrayList<>(records.size());
        for (CsvRecord r : records) {
            rawLines.add(r.getRawLine());
        }

        CsvProcessingResponse response = executeOperationOnLines(headers, rawLines, records, normalizedOp);
        response.setImportId(importId);
        response.setFilename(csvImport.getOriginalFilename());

        // Persist result in MySQL
        ProcessingResult dbResult = new ProcessingResult();
        dbResult.setImportId(importId);
        dbResult.setOperationType(normalizedOp);
        dbResult.setResultJson(response.getRawJson());
        dbResult.setSummaryCount(response.getMatchedCount());
        resultRepository.save(dbResult);
        importRepository.updateStatus(importId, "PROCESSED");

        return response;
    }

    /**
     * Pure Core Java execution of all 5 original internship tasks.
     * Kept stateless so JUnit tests can verify every single task directly without a DB.
     */
    public CsvProcessingResponse executeOperationOnLines(List<String> headers,
                                                         List<String> rawLines,
                                                         List<CsvRecord> recordMeta,
                                                         String operation) {
        String normalizedOp = normalizeOperation(operation);
        if (rawLines == null) {
            rawLines = List.of();
        }

        return switch (normalizedOp) {
            case "ROW_ECHO" -> runRowEcho(rawLines, recordMeta);
            case "COLUMN_COUNTER" -> runColumnCounter(rawLines, recordMeta);
            case "NAME_EXTRACTOR" -> runNameExtractor(headers, rawLines, recordMeta);
            case "ACTIVE_FILTER" -> runActiveFilter(headers, rawLines, recordMeta);
            case "SUMMARY_PROCESSOR" -> runSummaryProcessor(rawLines, recordMeta);
            default -> throw new CsvProcessingException("Unsupported operation: " + operation);
        };
    }

    // ------------------------------------------------------------------------
    // Task 1: CSV Row Echo
    // Exact format: [{"row":["101,John,Developer,Active"]},...]
    // ------------------------------------------------------------------------
    private CsvProcessingResponse runRowEcho(List<String> rawLines, List<CsvRecord> meta) {
        StringBuilder json = new StringBuilder("[");
        List<Map<String, Object>> items = new ArrayList<>();

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i) == null ? "" : rawLines.get(i);
            String escaped = CsvParser.escapeJson(line);
            if (i > 0) {
                json.append(",");
            }
            json.append("{\"row\":[\"").append(escaped).append("\"]}");

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rowNumber", rowNumberAt(meta, i));
            item.put("originalRow", line);
            item.put("jsonObject", "{\"row\":[\"" + escaped + "\"]}");
            items.add(item);
        }
        json.append("]");

        return buildResponse("ROW_ECHO", "Task 1: CSV Row Echo",
                "Reads each CSV row and returns it safely JSON-escaped in {\"row\":[\"...\"]} format.",
                rawLines.size(), rawLines.size(), json.toString(), items);
    }

    // ------------------------------------------------------------------------
    // Task 2: CSV Column Counter
    // Exact format: [{"cols":["4"]},...]
    // Uses quote-aware parsing and preserves empty trailing columns.
    // ------------------------------------------------------------------------
    private CsvProcessingResponse runColumnCounter(List<String> rawLines, List<CsvRecord> meta) {
        StringBuilder json = new StringBuilder("[");
        List<Map<String, Object>> items = new ArrayList<>();
        int nonEmptyCount = 0;

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i) == null ? "" : rawLines.get(i);
            CsvParser.ParseResult parsed = CsvParser.parseLine(line);
            int cols = parsed.empty() ? 0 : parsed.fields().size();
            if (!parsed.empty()) {
                nonEmptyCount++;
            }

            if (i > 0) {
                json.append(",");
            }
            json.append("{\"cols\":[\"").append(cols).append("\"]}");

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rowNumber", rowNumberAt(meta, i));
            item.put("originalRow", line);
            item.put("columnCount", cols);
            item.put("note", parsed.empty()
                    ? "Empty row"
                    : (line.endsWith(",") ? "Includes trailing empty column" : "OK"));
            item.put("jsonObject", "{\"cols\":[\"" + cols + "\"]}");
            items.add(item);
        }
        json.append("]");

        return buildResponse("COLUMN_COUNTER", "Task 2: CSV Column Counter",
                "Counts columns per row using quote-aware parsing while preserving empty trailing columns.",
                rawLines.size(), nonEmptyCount, json.toString(), items);
    }

    // ------------------------------------------------------------------------
    // Task 3: CSV Name Extractor
    // Original assumption: ID,Name,Role -> extract index 1 (or 'Name' header).
    // Exact format: [{"name":["John"]}, {"name":[]},...]
    // ------------------------------------------------------------------------
    private CsvProcessingResponse runNameExtractor(List<String> headers, List<String> rawLines, List<CsvRecord> meta) {
        int nameIndex = validationService.findNameColumnIndex(headers);
        StringBuilder json = new StringBuilder("[");
        List<Map<String, Object>> items = new ArrayList<>();
        int extractedCount = 0;

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i) == null ? "" : rawLines.get(i);
            CsvParser.ParseResult parsed = CsvParser.parseLine(line);
            String jsonObj;
            String extractedName = null;

            if (!parsed.empty() && parsed.fields().size() > nameIndex) {
                String rawName = parsed.fields().get(nameIndex).trim();
                if (!rawName.isEmpty()) {
                    extractedName = rawName;
                    extractedCount++;
                    jsonObj = "{\"name\":[\"" + CsvParser.escapeJson(rawName) + "\"]}";
                } else {
                    jsonObj = "{\"name\":[]}";
                }
            } else {
                jsonObj = "{\"name\":[]}";
            }

            if (i > 0) {
                json.append(",");
            }
            json.append(jsonObj);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rowNumber", rowNumberAt(meta, i));
            item.put("originalRow", line);
            item.put("extractedName", extractedName != null ? extractedName : "(missing)");
            item.put("found", extractedName != null);
            item.put("jsonObject", jsonObj);
            items.add(item);
        }
        json.append("]");

        return buildResponse("NAME_EXTRACTOR", "Task 3: CSV Name Extractor",
                "Extracts the Name field (column index " + nameIndex + ") and handles missing/malformed rows safely.",
                rawLines.size(), extractedCount, json.toString(), items);
    }

    // ------------------------------------------------------------------------
    // Task 4: CSV Active Filter
    // Original format: ID,Name,Status (index 2). Also auto-detects 'Status'
    // header (e.g. index 3 in employees.csv: ID,Name,Role,Status).
    // Exact format: [{"status":["active"]}, {"status":[]},...]
    // ------------------------------------------------------------------------
    private CsvProcessingResponse runActiveFilter(List<String> headers, List<String> rawLines, List<CsvRecord> meta) {
        int statusIndex = validationService.findStatusColumnIndex(headers);
        if (statusIndex < 0) {
            statusIndex = 2; // Preserve original report fallback when no Status header exists
        }

        StringBuilder json = new StringBuilder("[");
        List<Map<String, Object>> items = new ArrayList<>();
        int activeMatches = 0;

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i) == null ? "" : rawLines.get(i);
            CsvParser.ParseResult parsed = CsvParser.parseLine(line);
            String rawStatus = "";
            boolean isActive = false;

            if (!parsed.empty() && parsed.fields().size() > statusIndex) {
                rawStatus = parsed.fields().get(statusIndex).trim();
                isActive = rawStatus.equalsIgnoreCase("Active");
            }

            if (isActive) {
                activeMatches++;
            }
            String jsonObj = isActive ? "{\"status\":[\"active\"]}" : "{\"status\":[]}";

            if (i > 0) {
                json.append(",");
            }
            json.append(jsonObj);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rowNumber", rowNumberAt(meta, i));
            item.put("originalRow", line);
            item.put("rawStatus", rawStatus.isEmpty() ? "(empty)" : rawStatus);
            item.put("isActive", isActive);
            item.put("jsonObject", jsonObj);
            items.add(item);
        }
        json.append("]");

        return buildResponse("ACTIVE_FILTER", "Task 4: CSV Active Filter",
                "Filters records where Status equals 'Active' (case-insensitive, surrounding whitespace trimmed).",
                rawLines.size(), activeMatches, json.toString(), items);
    }

    // ------------------------------------------------------------------------
    // Task 5: CSV Summary Processor
    // Combines first two columns into ID:NAME format.
    // Exact format: [{"csv":["101:John"]}, {"csv":[]},...]
    // ------------------------------------------------------------------------
    private CsvProcessingResponse runSummaryProcessor(List<String> rawLines, List<CsvRecord> meta) {
        StringBuilder json = new StringBuilder("[");
        List<Map<String, Object>> items = new ArrayList<>();
        int summaryCount = 0;

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i) == null ? "" : rawLines.get(i);
            CsvParser.ParseResult parsed = CsvParser.parseLine(line);
            String summary = null;
            String jsonObj;

            if (!parsed.empty() && parsed.fields().size() >= 2) {
                String first = parsed.fields().get(0).trim();
                String second = parsed.fields().get(1).trim();
                summary = first + ":" + second;
                summaryCount++;
                jsonObj = "{\"csv\":[\"" + CsvParser.escapeJson(first) + ":" + CsvParser.escapeJson(second) + "\"]}";
            } else {
                jsonObj = "{\"csv\":[]}";
            }

            if (i > 0) {
                json.append(",");
            }
            json.append(jsonObj);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("rowNumber", rowNumberAt(meta, i));
            item.put("originalRow", line);
            item.put("summary", summary != null ? summary : "(insufficient columns)");
            item.put("found", summary != null);
            item.put("jsonObject", jsonObj);
            items.add(item);
        }
        json.append("]");

        return buildResponse("SUMMARY_PROCESSOR", "Task 5: CSV Summary Processor",
                "Combines the first two columns into concise ID:NAME format.",
                rawLines.size(), summaryCount, json.toString(), items);
    }

    // ------------------------------------------------------------------------
    // Validation & Duplicate Reports
    // ------------------------------------------------------------------------
    @Transactional
    public CsvValidationResponse getValidationReport(Long importId, boolean onlyDuplicates) {
        CsvImport csvImport = getImportOrThrow(importId);
        List<CsvRecord> records = recordRepository.findByImportId(importId);

        int validCount = 0;
        int invalidCount = 0;
        int emptyCount = 0;
        int duplicateCount = 0;
        List<Map<String, Object>> issues = new ArrayList<>();

        for (CsvRecord r : records) {
            if ("VALID".equals(r.getRecordStatus())) {
                validCount++;
            } else if ("EMPTY".equals(r.getRecordStatus())) {
                emptyCount++;
            } else if ("INVALID".equals(r.getRecordStatus())) {
                invalidCount++;
            }
            if (r.isDuplicate()) {
                duplicateCount++;
            }

            boolean include = onlyDuplicates
                    ? r.isDuplicate()
                    : (!"VALID".equals(r.getRecordStatus()) || r.isDuplicate());

            if (include) {
                Map<String, Object> issue = new LinkedHashMap<>();
                issue.put("rowNumber", r.getRowNumber());
                issue.put("status", r.getRecordStatus());
                issue.put("duplicate", r.isDuplicate());
                issue.put("rawLine", r.getRawLine());
                issue.put("message", r.getValidationMessage() != null ? r.getValidationMessage() : "");
                issues.add(issue);
            }
        }

        CsvValidationResponse res = new CsvValidationResponse();
        res.setImportId(importId);
        res.setFilename(csvImport.getOriginalFilename());
        res.setTotalRows(records.size());
        res.setValidCount(validCount);
        res.setInvalidCount(invalidCount);
        res.setEmptyCount(emptyCount);
        res.setDuplicateCount(duplicateCount);
        res.setIssues(issues);

        // Save snapshot in processing_results for audit history
        ProcessingResult dbRes = new ProcessingResult();
        dbRes.setImportId(importId);
        dbRes.setOperationType(onlyDuplicates ? "DUPLICATE_DETECTION" : "VALIDATION");
        dbRes.setResultJson("{\"totalRows\":" + records.size()
                + ",\"validCount\":" + validCount
                + ",\"invalidCount\":" + invalidCount
                + ",\"emptyCount\":" + emptyCount
                + ",\"duplicateCount\":" + duplicateCount
                + ",\"issueCount\":" + issues.size() + "}");
        dbRes.setSummaryCount(issues.size());
        resultRepository.save(dbRes);

        return res;
    }

    /**
     * Retrieves records for an import with optional search, record status, and active flag filters.
     */
    public List<CsvRecord> searchAndFilterRecords(Long importId, String search, String status, String activeFlag) {
        getImportOrThrow(importId);
        List<CsvRecord> all = recordRepository.findByImportId(importId);
        String q = search == null ? "" : search.trim().toLowerCase();
        String st = status == null ? "" : status.trim().toUpperCase();
        String af = activeFlag == null ? "" : activeFlag.trim().toUpperCase();

        List<CsvRecord> filtered = new ArrayList<>();
        for (CsvRecord r : all) {
            if (!st.isEmpty() && !st.equals("ALL") && !st.equalsIgnoreCase(r.getRecordStatus())) {
                continue;
            }
            if (!af.isEmpty() && !af.equals("ALL") && !af.equalsIgnoreCase(r.getActiveFlag())) {
                continue;
            }
            if (!q.isEmpty()) {
                String haystack = ((r.getRawLine() == null ? "" : r.getRawLine()) + " "
                        + (r.getValidationMessage() == null ? "" : r.getValidationMessage())).toLowerCase();
                if (!haystack.contains(q)) {
                    continue;
                }
            }
            filtered.add(r);
        }
        return filtered;
    }

    /**
     * Generates a downloadable processed CSV containing headers + row metadata + clean values.
     */
    public String generateProcessedCsv(Long importId) {
        CsvImport csvImport = getImportOrThrow(importId);
        List<CsvRecord> records = recordRepository.findByImportId(importId);
        List<String> headers = csvImport.getHeaders() != null ? csvImport.getHeaders() : List.of();

        StringBuilder sb = new StringBuilder();
        List<String> exportHeaders = new ArrayList<>(headers);
        exportHeaders.add("RowNumber");
        exportHeaders.add("RecordStatus");
        exportHeaders.add("ActiveFlag");
        exportHeaders.add("IsDuplicate");
        exportHeaders.add("ValidationMessage");
        sb.append(CsvParser.toCsvLine(exportHeaders)).append("\n");

        for (CsvRecord r : records) {
            List<String> row = new ArrayList<>();
            List<String> fields = r.getFields() != null ? r.getFields() : List.of();
            for (int i = 0; i < headers.size(); i++) {
                row.add(i < fields.size() ? fields.get(i) : "");
            }
            row.add(String.valueOf(r.getRowNumber()));
            row.add(r.getRecordStatus() != null ? r.getRecordStatus() : "");
            row.add(r.getActiveFlag() != null ? r.getActiveFlag() : "");
            row.add(String.valueOf(r.isDuplicate()));
            row.add(r.getValidationMessage() != null ? r.getValidationMessage() : "");
            sb.append(CsvParser.toCsvLine(row)).append("\n");
        }
        return sb.toString();
    }

    /**
     * Generates a downloadable validation error report CSV.
     */
    public String generateErrorReportCsv(Long importId) {
        getImportOrThrow(importId);
        List<CsvRecord> records = recordRepository.findByImportId(importId);

        StringBuilder sb = new StringBuilder();
        sb.append("RowNumber,RecordStatus,IsDuplicate,ErrorMessage,RawRow\n");
        for (CsvRecord r : records) {
            if (!"VALID".equals(r.getRecordStatus()) || r.isDuplicate()) {
                sb.append(CsvParser.toCsvLine(List.of(
                        String.valueOf(r.getRowNumber()),
                        r.getRecordStatus() != null ? r.getRecordStatus() : "",
                        String.valueOf(r.isDuplicate()),
                        r.getValidationMessage() != null ? r.getValidationMessage() : "",
                        r.getRawLine() != null ? r.getRawLine() : ""
                ))).append("\n");
            }
        }
        return sb.toString();
    }

    public List<ProcessingResult> getSavedResults(Long importId) {
        getImportOrThrow(importId);
        return resultRepository.findByImportId(importId);
    }

    public CsvImport getImportOrThrow(Long importId) {
        return importRepository.findById(importId)
                .orElseThrow(() -> new CsvProcessingException(
                        "CSV import with ID " + importId + " was not found.", HttpStatus.NOT_FOUND));
    }

    private String normalizeOperation(String operation) {
        if (operation == null || operation.isBlank()) {
            throw new CsvProcessingException("Please specify a processing operation.");
        }
        String op = operation.trim().toUpperCase().replace("-", "_");
        return switch (op) {
            case "1", "ECHO", "ROW_ECHO" -> "ROW_ECHO";
            case "2", "COUNT", "COLS", "COLUMN_COUNTER" -> "COLUMN_COUNTER";
            case "3", "NAME", "NAMES", "NAME_EXTRACTOR" -> "NAME_EXTRACTOR";
            case "4", "ACTIVE", "FILTER", "ACTIVE_FILTER" -> "ACTIVE_FILTER";
            case "5", "SUMMARY", "SUMMARY_PROCESSOR" -> "SUMMARY_PROCESSOR";
            default -> throw new CsvProcessingException(
                    "Invalid operation '" + operation + "'. Allowed: ROW_ECHO, COLUMN_COUNTER, NAME_EXTRACTOR, ACTIVE_FILTER, SUMMARY_PROCESSOR.");
        };
    }

    private CsvProcessingResponse buildResponse(String op, String label, String description,
                                                int totalProcessed, int matchedCount,
                                                String rawJson, List<Map<String, Object>> items) {
        CsvProcessingResponse response = new CsvProcessingResponse();
        response.setOperation(op);
        response.setOperationLabel(label);
        response.setDescription(description);
        response.setTotalProcessed(totalProcessed);
        response.setMatchedCount(matchedCount);
        response.setRawJson(rawJson);
        response.setItems(items);
        return response;
    }

    private int rowNumberAt(List<CsvRecord> meta, int index) {
        if (meta != null && index < meta.size()) {
            return meta.get(index).getRowNumber();
        }
        return index + 1;
    }
}
