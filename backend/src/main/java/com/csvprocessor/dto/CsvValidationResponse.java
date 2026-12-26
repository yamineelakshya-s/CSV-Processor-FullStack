package com.csvprocessor.dto;

import java.util.List;
import java.util.Map;

/**
 * Response returned for validation and duplicate-detection checks.
 */
public class CsvValidationResponse {

    private Long importId;
    private String filename;
    private int totalRows;
    private int validCount;
    private int invalidCount;
    private int emptyCount;
    private int duplicateCount;
    private List<Map<String, Object>> issues;

    public Long getImportId() {
        return importId;
    }

    public void setImportId(Long importId) {
        this.importId = importId;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getValidCount() {
        return validCount;
    }

    public void setValidCount(int validCount) {
        this.validCount = validCount;
    }

    public int getInvalidCount() {
        return invalidCount;
    }

    public void setInvalidCount(int invalidCount) {
        this.invalidCount = invalidCount;
    }

    public int getEmptyCount() {
        return emptyCount;
    }

    public void setEmptyCount(int emptyCount) {
        this.emptyCount = emptyCount;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public void setDuplicateCount(int duplicateCount) {
        this.duplicateCount = duplicateCount;
    }

    public List<Map<String, Object>> getIssues() {
        return issues;
    }

    public void setIssues(List<Map<String, Object>> issues) {
        this.issues = issues;
    }
}
