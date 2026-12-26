package com.csvprocessor.dto;

import java.util.List;
import java.util.Map;

/**
 * Response returned when executing any of the 5 original CSV processing tasks.
 * Contains BOTH:
 * - rawJson: the exact JSON format from the AICTE-EduSkills internship report
 * - items: structured rows so the dashboard can render clean interactive tables
 */
public class CsvProcessingResponse {

    private Long importId;
    private String filename;
    private String operation;
    private String operationLabel;
    private String description;
    private int totalProcessed;
    private int matchedCount;
    private String rawJson;
    private List<Map<String, Object>> items;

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

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public String getOperationLabel() {
        return operationLabel;
    }

    public void setOperationLabel(String operationLabel) {
        this.operationLabel = operationLabel;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getTotalProcessed() {
        return totalProcessed;
    }

    public void setTotalProcessed(int totalProcessed) {
        this.totalProcessed = totalProcessed;
    }

    public int getMatchedCount() {
        return matchedCount;
    }

    public void setMatchedCount(int matchedCount) {
        this.matchedCount = matchedCount;
    }

    public String getRawJson() {
        return rawJson;
    }

    public void setRawJson(String rawJson) {
        this.rawJson = rawJson;
    }

    public List<Map<String, Object>> getItems() {
        return items;
    }

    public void setItems(List<Map<String, Object>> items) {
        this.items = items;
    }
}
