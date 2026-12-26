package com.csvprocessor.dto;

import com.csvprocessor.model.CsvImport;

import java.util.List;

/**
 * Aggregated statistics displayed on the main dashboard (computed from MySQL).
 */
public class DashboardStatsResponse {

    private int totalImports;
    private int totalRows;
    private int totalValid;
    private int totalInvalid;
    private int totalDuplicates;
    private int totalActive;
    private int totalInactive;
    private int totalOperationsRun;
    private List<CsvImport> recentImports;

    public int getTotalImports() {
        return totalImports;
    }

    public void setTotalImports(int totalImports) {
        this.totalImports = totalImports;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getTotalValid() {
        return totalValid;
    }

    public void setTotalValid(int totalValid) {
        this.totalValid = totalValid;
    }

    public int getTotalInvalid() {
        return totalInvalid;
    }

    public void setTotalInvalid(int totalInvalid) {
        this.totalInvalid = totalInvalid;
    }

    public int getTotalDuplicates() {
        return totalDuplicates;
    }

    public void setTotalDuplicates(int totalDuplicates) {
        this.totalDuplicates = totalDuplicates;
    }

    public int getTotalActive() {
        return totalActive;
    }

    public void setTotalActive(int totalActive) {
        this.totalActive = totalActive;
    }

    public int getTotalInactive() {
        return totalInactive;
    }

    public void setTotalInactive(int totalInactive) {
        this.totalInactive = totalInactive;
    }

    public int getTotalOperationsRun() {
        return totalOperationsRun;
    }

    public void setTotalOperationsRun(int totalOperationsRun) {
        this.totalOperationsRun = totalOperationsRun;
    }

    public List<CsvImport> getRecentImports() {
        return recentImports;
    }

    public void setRecentImports(List<CsvImport> recentImports) {
        this.recentImports = recentImports;
    }
}
