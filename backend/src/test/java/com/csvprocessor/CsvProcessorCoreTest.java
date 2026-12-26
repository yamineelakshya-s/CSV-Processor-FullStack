package com.csvprocessor;

import com.csvprocessor.dto.CsvProcessingResponse;
import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.service.CsvDuplicateService;
import com.csvprocessor.service.CsvParser;
import com.csvprocessor.service.CsvProcessingService;
import com.csvprocessor.service.CsvValidationService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the Core Java CSV parser, validation, duplicate detection,
 * and ALL FIVE original AICTE-EduSkills internship CSV processing tasks.
 */
class CsvProcessorCoreTest {

    private final CsvValidationService validationService = new CsvValidationService();
    private final CsvDuplicateService duplicateService = new CsvDuplicateService();
    private final CsvProcessingService processingService =
            new CsvProcessingService(null, null, null, validationService);

    @Test
    void testCsvParserQuotedCommasAndTrailingEmptyColumn() {
        CsvParser.ParseResult quoted = CsvParser.parseLine("106,\"Patel, Priya\",\"Senior Developer, Java\", active ");
        assertFalse(quoted.malformed());
        assertEquals(4, quoted.fields().size());
        assertEquals("Patel, Priya", quoted.fields().get(1));
        assertEquals("Senior Developer, Java", quoted.fields().get(2));
        assertEquals(" active ", quoted.fields().get(3));

        CsvParser.ParseResult trailing = CsvParser.parseLine("101,John,Developer,");
        assertEquals(4, trailing.fields().size());
        assertEquals("", trailing.fields().get(3));

        CsvParser.ParseResult escapedQuote = CsvParser.parseLine("1,\"He said \"\"Hi\"\"\",Note");
        assertFalse(escapedQuote.malformed());
        assertEquals("He said \"Hi\"", escapedQuote.fields().get(1));

        CsvParser.ParseResult malformed = CsvParser.parseLine("1,\"Unclosed quote,Dev");
        assertTrue(malformed.malformed());
    }

    @Test
    void testJsonArrayRoundTrip() {
        List<String> input = List.of("106", "Patel, Priya", "He said \"Hi\"", "a\\b");
        String json = CsvParser.toJsonStringArray(input);
        List<String> decoded = CsvParser.fromJsonStringArray(json);
        assertEquals(input, decoded);
    }

    @Test
    void testTask1RowEchoExactFormatAndEscaping() {
        List<String> lines = List.of("101,John,Developer,Active", "102,\"A\\B\",Tester,Inactive");
        CsvProcessingResponse res = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Role", "Status"), lines, null, "ROW_ECHO");

        assertEquals(
                "[{\"row\":[\"101,John,Developer,Active\"]},{\"row\":[\"102,\\\"A\\\\B\\\",Tester,Inactive\"]}]",
                res.getRawJson()
        );
    }

    @Test
    void testTask1EmptyInput() {
        CsvProcessingResponse res = processingService.executeOperationOnLines(
                List.of("ID"), List.of(), null, "ROW_ECHO");
        assertEquals("[]", res.getRawJson());
        assertEquals(0, res.getTotalProcessed());
    }

    @Test
    void testTask2ColumnCounterPreservesTrailingEmptyColumns() {
        List<String> lines = List.of("101,John,Developer,", "106,\"Patel, Priya\",\"Senior, Java\",Active", "");
        CsvProcessingResponse res = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Role", "Status"), lines, null, "COLUMN_COUNTER");

        assertEquals("[{\"cols\":[\"4\"]},{\"cols\":[\"4\"]},{\"cols\":[\"0\"]}]", res.getRawJson());
    }

    @Test
    void testTask3NameExtractorHandlesMissingAndQuotedRows() {
        List<String> lines = List.of("101,John,Developer", "102", "103,,Tester", "104,\"Patel, Priya\",Lead");
        CsvProcessingResponse res = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Role"), lines, null, "NAME_EXTRACTOR");

        assertEquals("[{\"name\":[\"John\"]},{\"name\":[]},{\"name\":[]},{\"name\":[\"Patel, Priya\"]}]", res.getRawJson());
        assertEquals(2, res.getMatchedCount());
    }

    @Test
    void testTask4ActiveFilterThreeColumnAndFourColumnFormats() {
        // Original 3-column internship format: ID,Name,Status
        List<String> threeCol = List.of("101,John,Active", "102,David,Inactive", "103,Sarah, active ", "104,Emily,ACTIVE");
        CsvProcessingResponse res3 = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Status"), threeCol, null, "ACTIVE_FILTER");
        assertEquals("[{\"status\":[\"active\"]},{\"status\":[]},{\"status\":[\"active\"]},{\"status\":[\"active\"]}]", res3.getRawJson());
        assertEquals(3, res3.getMatchedCount());

        // Enhanced 4-column employees.csv format: ID,Name,Role,Status
        List<String> fourCol = List.of("101,John,Developer,Active", "102,David,Tester,Inactive", "106,\"Patel, Priya\",\"Dev, Java\", active ");
        CsvProcessingResponse res4 = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Role", "Status"), fourCol, null, "ACTIVE_FILTER");
        assertEquals("[{\"status\":[\"active\"]},{\"status\":[]},{\"status\":[\"active\"]}]", res4.getRawJson());
        assertEquals(2, res4.getMatchedCount());
    }

    @Test
    void testTask5SummaryProcessor() {
        List<String> lines = List.of("101,John,Developer", "T001,Wireless Mouse,5,2495.00", "OnlyOne");
        CsvProcessingResponse res = processingService.executeOperationOnLines(
                List.of("ID", "Name", "Role"), lines, null, "SUMMARY_PROCESSOR");

        assertEquals("[{\"csv\":[\"101:John\"]},{\"csv\":[\"T001:Wireless Mouse\"]},{\"csv\":[]}]", res.getRawJson());
        assertEquals(2, res.getMatchedCount());
    }

    @Test
    void testRealSampleDatasetsValidationAndDuplicates() throws Exception {
        // employees.csv
        List<String> empLines = loadSample("employees.csv");
        List<String> empHeaders = CsvParser.parseLine(empLines.get(0)).fields();
        List<CsvRecord> empData = buildRecords(empHeaders, empLines.subList(1, empLines.size()));
        int empDupes = duplicateService.detectDuplicates(empData);
        assertEquals(1, empDupes);
        assertTrue(empData.stream().anyMatch(r -> "EMPTY".equals(r.getRecordStatus())));
        assertTrue(empData.stream().anyMatch(r -> "INVALID".equals(r.getRecordStatus())));

        CsvProcessingResponse empActive = processingService.executeOperationOnLines(
                empHeaders, empLines.subList(1, empLines.size()), empData, "ACTIVE_FILTER");
        // Rows: 101(Active), 103(Active), 104(Active), 106( active ), 107(ACTIVE), 109(Active), 111(Active), dup 101(Active) = 8
        assertEquals(8, empActive.getMatchedCount());

        // students.csv — should flag ABC marks, 115 out-of-range marks, missing name, dup 201
        List<String> stuLines = loadSample("students.csv");
        List<String> stuHeaders = CsvParser.parseLine(stuLines.get(0)).fields();
        List<CsvRecord> stuData = buildRecords(stuHeaders, stuLines.subList(1, stuLines.size()));
        int stuDupes = duplicateService.detectDuplicates(stuData);
        assertEquals(1, stuDupes);
        assertTrue(stuData.stream().anyMatch(r -> r.getValidationMessage() != null && r.getValidationMessage().contains("ABC")));
        assertTrue(stuData.stream().anyMatch(r -> r.getValidationMessage() != null && r.getValidationMessage().contains("out of range")));

        // sales.csv — should flag "two", "invalid", missing product, dup T001
        List<String> salesLines = loadSample("sales.csv");
        List<String> salesHeaders = CsvParser.parseLine(salesLines.get(0)).fields();
        List<CsvRecord> salesData = buildRecords(salesHeaders, salesLines.subList(1, salesLines.size()));
        int salesDupes = duplicateService.detectDuplicates(salesData);
        assertEquals(1, salesDupes);
        assertTrue(salesData.stream().anyMatch(r -> r.getValidationMessage() != null && r.getValidationMessage().contains("two")));
        assertTrue(salesData.stream().anyMatch(r -> r.getValidationMessage() != null && r.getValidationMessage().contains("invalid")));
    }

    private List<String> loadSample(String name) throws Exception {
        ClassPathResource res = new ClassPathResource("sample-data/" + name);
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    private List<CsvRecord> buildRecords(List<String> headers, List<String> dataLines) {
        List<CsvRecord> records = new ArrayList<>();
        for (int i = 0; i < dataLines.size(); i++) {
            CsvRecord r = new CsvRecord();
            r.setRowNumber(i + 2);
            r.setRawLine(dataLines.get(i));
            validationService.validateRecord(r, headers, CsvParser.parseLine(dataLines.get(i)));
            records.add(r);
        }
        return records;
    }
}
