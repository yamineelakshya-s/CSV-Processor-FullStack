package com.csvprocessor.service;

import com.csvprocessor.model.CsvRecord;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates parsed CSV records for common data-quality issues:
 * - Empty rows
 * - Malformed CSV syntax (e.g., unclosed quotes)
 * - Inconsistent column counts compared to header row
 * - Missing / blank required field values
 * - Invalid numeric values for Marks (0-100), Quantity (>= 0), or Amount (>= 0)
 *
 * Also determines each record's ACTIVE / INACTIVE / UNKNOWN flag for dashboard analytics.
 */
@Service
public class CsvValidationService {

    /**
     * Validates a single data row and populates its status, activeFlag, and validationMessage.
     */
    public void validateRecord(CsvRecord record, List<String> headers, CsvParser.ParseResult parsed) {
        if (parsed.empty()) {
            record.setColumnCount(0);
            record.setFields(List.of());
            record.setRecordData("[]");
            record.setRecordStatus("EMPTY");
            record.setActiveFlag("UNKNOWN");
            record.setValidationMessage("Empty row detected.");
            return;
        }

        List<String> fields = parsed.fields();
        int expectedColumns = headers.size();
        record.setFields(fields);
        record.setColumnCount(fields.size());
        record.setRecordData(CsvParser.toJsonStringArray(fields));

        List<String> errors = new ArrayList<>();

        if (parsed.malformed()) {
            errors.add("Malformed CSV: " + parsed.errorMessage());
        }

        if (expectedColumns > 0 && fields.size() != expectedColumns) {
            if (fields.size() < expectedColumns) {
                errors.add("Missing column(s): expected " + expectedColumns + " columns, found " + fields.size() + ".");
            } else {
                errors.add("Extra column(s): expected " + expectedColumns + " columns, found " + fields.size() + ".");
            }
        }

        // Check for missing / blank values across available columns
        for (int i = 0; i < Math.min(fields.size(), Math.max(expectedColumns, fields.size())); i++) {
            String value = fields.get(i).trim();
            String colName = (i < headers.size() && !headers.get(i).isBlank())
                    ? headers.get(i).trim()
                    : "Column " + (i + 1);

            if (value.isEmpty()) {
                errors.add("Missing value in '" + colName + "'.");
            } else {
                // Header-aware numeric validation for known dataset columns
                String lowerCol = colName.toLowerCase();
                if (lowerCol.equals("marks") || lowerCol.equals("score")) {
                    validateNumber(value, colName, 0, 100, errors);
                } else if (lowerCol.equals("quantity") || lowerCol.equals("qty")) {
                    validateNumber(value, colName, 0, Double.MAX_VALUE, errors);
                } else if (lowerCol.equals("amount") || lowerCol.equals("price") || lowerCol.equals("salary")) {
                    validateNumber(value, colName, 0, Double.MAX_VALUE, errors);
                }
            }
        }

        // Detect Active / Inactive flag using Status header (or column index 2 if 3-col ID,Name,Status)
        int statusIndex = findStatusColumnIndex(headers);
        if (statusIndex >= 0 && statusIndex < fields.size()) {
            String statusVal = fields.get(statusIndex).trim();
            if (statusVal.equalsIgnoreCase("Active")) {
                record.setActiveFlag("ACTIVE");
            } else if (statusVal.equalsIgnoreCase("Inactive")) {
                record.setActiveFlag("INACTIVE");
            } else {
                record.setActiveFlag("UNKNOWN");
            }
        } else {
            record.setActiveFlag("UNKNOWN");
        }

        if (errors.isEmpty()) {
            record.setRecordStatus("VALID");
            record.setValidationMessage(null);
        } else {
            record.setRecordStatus("INVALID");
            record.setValidationMessage(String.join(" ", errors));
        }
    }

    /**
     * Finds the index of the Status column (case-insensitive).
     * Returns -1 if the dataset has no Status column.
     */
    public int findStatusColumnIndex(List<String> headers) {
        if (headers == null) {
            return -1;
        }
        for (int i = 0; i < headers.size(); i++) {
            String h = headers.get(i).trim().toLowerCase();
            if (h.equals("status")) {
                return i;
            }
        }
        // Preserve original 3-column internship format (ID,Name,Status) when no header matches
        if (headers.size() == 3) {
            return 2;
        }
        return -1;
    }

    /**
     * Finds the index of the Name column (case-insensitive), falling back to index 1
     * to preserve the original ID,Name,Role assumption from the internship report.
     */
    public int findNameColumnIndex(List<String> headers) {
        if (headers != null) {
            for (int i = 0; i < headers.size(); i++) {
                if (headers.get(i).trim().equalsIgnoreCase("name")) {
                    return i;
                }
            }
        }
        return 1;
    }

    private void validateNumber(String value, String colName, double min, double max, List<String> errors) {
        try {
            double num = Double.parseDouble(value);
            if (Double.isNaN(num) || Double.isInfinite(num)) {
                errors.add("Invalid numeric value '" + value + "' in '" + colName + "'.");
            } else if (num < min || num > max) {
                if (max < Double.MAX_VALUE) {
                    errors.add("Value " + value + " in '" + colName + "' is out of range (" + (int) min + "-" + (int) max + ").");
                } else {
                    errors.add("Value " + value + " in '" + colName + "' must be >= " + (int) min + ".");
                }
            }
        } catch (NumberFormatException ex) {
            errors.add("Invalid numeric value '" + value + "' in '" + colName + "'.");
        }
    }
}
