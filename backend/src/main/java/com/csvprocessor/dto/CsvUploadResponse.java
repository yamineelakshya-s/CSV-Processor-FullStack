package com.csvprocessor.dto;

import com.csvprocessor.model.CsvImport;
import com.csvprocessor.model.CsvRecord;

import java.util.List;

/**
 * Response returned after uploading a CSV file or loading a sample dataset.
 */
public class CsvUploadResponse {

    private boolean success;
    private String message;
    private CsvImport importInfo;
    private List<String> headers;
    private List<CsvRecord> previewRecords;

    public CsvUploadResponse() {
    }

    public CsvUploadResponse(boolean success, String message, CsvImport importInfo,
                             List<String> headers, List<CsvRecord> previewRecords) {
        this.success = success;
        this.message = message;
        this.importInfo = importInfo;
        this.headers = headers;
        this.previewRecords = previewRecords;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public CsvImport getImportInfo() {
        return importInfo;
    }

    public void setImportInfo(CsvImport importInfo) {
        this.importInfo = importInfo;
    }

    public List<String> getHeaders() {
        return headers;
    }

    public void setHeaders(List<String> headers) {
        this.headers = headers;
    }

    public List<CsvRecord> getPreviewRecords() {
        return previewRecords;
    }

    public void setPreviewRecords(List<CsvRecord> previewRecords) {
        this.previewRecords = previewRecords;
    }
}
