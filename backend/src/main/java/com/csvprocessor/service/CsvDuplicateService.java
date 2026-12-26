package com.csvprocessor.service;

import com.csvprocessor.model.CsvRecord;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Detects duplicate non-empty records inside a CSV import.
 * Uses normalized field comparison (trimmed, case-insensitive) so rows like
 * "101,John,Developer,Active" appearing twice are reliably flagged with the
 * original row number where they first appeared.
 */
@Service
public class CsvDuplicateService {

    /**
     * Marks duplicate records in-place and returns the total number of duplicate rows found.
     */
    public int detectDuplicates(List<CsvRecord> records) {
        Map<String, Integer> firstSeenRow = new HashMap<>();
        int duplicateCount = 0;

        for (CsvRecord record : records) {
            if ("EMPTY".equals(record.getRecordStatus())) {
                record.setDuplicate(false);
                continue;
            }

            String key = buildNormalizedKey(record);
            if (firstSeenRow.containsKey(key)) {
                int originalRow = firstSeenRow.get(key);
                record.setDuplicate(true);
                duplicateCount++;

                String dupMsg = "Duplicate of row " + originalRow + ".";
                if (record.getValidationMessage() == null || record.getValidationMessage().isBlank()) {
                    record.setValidationMessage(dupMsg);
                } else if (!record.getValidationMessage().contains("Duplicate of row")) {
                    record.setValidationMessage(record.getValidationMessage() + " " + dupMsg);
                }

                // Keep INVALID status if row also has validation errors; otherwise mark DUPLICATE
                if ("VALID".equals(record.getRecordStatus())) {
                    record.setRecordStatus("DUPLICATE");
                }
            } else {
                firstSeenRow.put(key, record.getRowNumber());
                record.setDuplicate(false);
            }
        }
        return duplicateCount;
    }

    private String buildNormalizedKey(CsvRecord record) {
        List<String> fields = record.getFields();
        if (fields == null || fields.isEmpty()) {
            return record.getRawLine() == null ? "" : record.getRawLine().trim().toLowerCase();
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append('\u001F'); // Unit separator avoids false matches from commas
            }
            sb.append(fields.get(i).trim().toLowerCase());
        }
        return sb.toString();
    }
}
