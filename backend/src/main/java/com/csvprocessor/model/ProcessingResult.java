package com.csvprocessor.model;

import java.sql.Timestamp;

/**
 * Represents one row in the MySQL table `processing_results`.
 * Stores the exact JSON output from any of the 5 original internship tasks,
 * validation, or duplicate detection runs.
 */
public class ProcessingResult {

    private Long resultId;
    private Long importId;
    private String operationType;
    private String resultJson;
    private int summaryCount;
    private Timestamp createdAt;

    public Long getResultId() {
        return resultId;
    }

    public void setResultId(Long resultId) {
        this.resultId = resultId;
    }

    public Long getImportId() {
        return importId;
    }

    public void setImportId(Long importId) {
        this.importId = importId;
    }

    public String getOperationType() {
        return operationType;
    }

    public void setOperationType(String operationType) {
        this.operationType = operationType;
    }

    public String getResultJson() {
        return resultJson;
    }

    public void setResultJson(String resultJson) {
        this.resultJson = resultJson;
    }

    public int getSummaryCount() {
        return summaryCount;
    }

    public void setSummaryCount(int summaryCount) {
        this.summaryCount = summaryCount;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }
}
