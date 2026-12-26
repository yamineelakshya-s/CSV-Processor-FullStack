package com.csvprocessor;

import com.csvprocessor.dto.CsvUploadResponse;
import com.csvprocessor.model.CsvImport;
import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.repository.CsvImportRepository;
import com.csvprocessor.repository.CsvRecordRepository;
import com.csvprocessor.service.CsvDuplicateService;
import com.csvprocessor.service.CsvUploadService;
import com.csvprocessor.service.CsvValidationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Verifies the safe backend performance optimizations:
 * 1. Multipart upload framing overhead (5 MB file, 6 MB request) & rewriteBatchedStatements=true
 * 2. Chunked JDBC batch inserts (1,000 records per batch)
 * 3. Upload preview capped at 100 records while all records are validated & persisted
 */
class CsvPerformanceOptimizationsTest {

    @Test
    void testApplicationPropertiesLimitsAndJdbcBatchFlag() throws Exception {
        Properties props = new Properties();
        try (InputStream is = new ClassPathResource("application.properties").getInputStream()) {
            props.load(is);
        }

        assertEquals("5MB", props.getProperty("spring.servlet.multipart.max-file-size"));
        assertEquals("6MB", props.getProperty("spring.servlet.multipart.max-request-size"));
        assertEquals("5242880", props.getProperty("csv.storage.max-file-bytes"));

        String jdbcUrl = props.getProperty("spring.datasource.url", "");
        assertTrue(jdbcUrl.contains("rewriteBatchedStatements=true"),
                "JDBC URL should enable rewriteBatchedStatements=true");
        assertTrue(jdbcUrl.contains("${DB_URL:"),
                "JDBC URL should preserve DB_URL env placeholder");
    }

    @Test
    void testChunkedBatchInsertSplitsAt1000Records() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        List<Integer> batchSizes = new ArrayList<>();
        List<Integer> insertedRowNumbers = new ArrayList<>();

        when(jdbcTemplate.batchUpdate(anyString(), any(BatchPreparedStatementSetter.class)))
                .thenAnswer(invocation -> {
                    BatchPreparedStatementSetter setter = invocation.getArgument(1);
                    int size = setter.getBatchSize();
                    batchSizes.add(size);

                    PreparedStatement ps = mock(PreparedStatement.class);
                    doAnswer(psInv -> {
                        insertedRowNumbers.add(psInv.getArgument(1));
                        return null;
                    }).when(ps).setInt(eq(2), anyInt());

                    for (int i = 0; i < size; i++) {
                        setter.setValues(ps, i);
                    }
                    return new int[size];
                });

        CsvRecordRepository repo = new CsvRecordRepository(jdbcTemplate);
        List<CsvRecord> records = buildDummyRecords(2505);

        repo.saveAll(42L, records);

        assertEquals(List.of(1000, 1000, 505), batchSizes);
        assertEquals(2505, insertedRowNumbers.size());
        assertEquals(2, insertedRowNumbers.get(0));
        assertEquals(2506, insertedRowNumbers.get(2504));
    }

    @Test
    void testChunkedBatchInsertHandlesExactBoundaryAndEmpty() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        List<Integer> batchSizes = new ArrayList<>();

        when(jdbcTemplate.batchUpdate(anyString(), any(BatchPreparedStatementSetter.class)))
                .thenAnswer(invocation -> {
                    BatchPreparedStatementSetter setter = invocation.getArgument(1);
                    batchSizes.add(setter.getBatchSize());
                    return new int[setter.getBatchSize()];
                });

        CsvRecordRepository repo = new CsvRecordRepository(jdbcTemplate);
        repo.saveAll(1L, List.of());
        repo.saveAll(1L, null);
        assertTrue(batchSizes.isEmpty());

        repo.saveAll(1L, buildDummyRecords(1000));
        assertEquals(List.of(1000), batchSizes);
    }

    @Test
    void testUploadPreviewLimitedTo100WhileSavingAllRecords(@TempDir Path tempDir) {
        CsvImportRepository importRepo = mock(CsvImportRepository.class);
        CsvRecordRepository recordRepo = mock(CsvRecordRepository.class);
        List<CsvRecord> savedRecords = new ArrayList<>();

        when(importRepo.save(any(CsvImport.class))).thenReturn(99L);
        when(importRepo.findById(99L)).thenReturn(Optional.empty());
        doAnswer(inv -> {
            List<CsvRecord> recs = inv.getArgument(1);
            savedRecords.addAll(recs);
            return null;
        }).when(recordRepo).saveAll(eq(99L), anyList());

        CsvUploadService uploadService = new CsvUploadService(
                importRepo, recordRepo, new CsvValidationService(), new CsvDuplicateService());
        ReflectionTestUtils.setField(uploadService, "uploadsDir", tempDir.toString());
        ReflectionTestUtils.setField(uploadService, "maxFileBytes", 5242880L);

        String csv = buildCsvContent(250);
        MockMultipartFile file = new MockMultipartFile(
                "file", "bulk_250.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        CsvUploadResponse response = uploadService.uploadCsvFile(file);

        assertTrue(response.isSuccess());
        assertEquals(250, response.getImportInfo().getTotalRows());
        assertEquals(250, response.getImportInfo().getValidCount());
        assertEquals(250, savedRecords.size(), "All 250 records must be persisted to MySQL");
        assertEquals(100, response.getPreviewRecords().size(), "Upload preview must be capped at 100 records");
        assertEquals(2, response.getPreviewRecords().get(0).getRowNumber());
        assertEquals(101, response.getPreviewRecords().get(99).getRowNumber());
    }

    @Test
    void testUploadPreviewReturnsAllRecordsWhenUnderLimit(@TempDir Path tempDir) {
        CsvImportRepository importRepo = mock(CsvImportRepository.class);
        CsvRecordRepository recordRepo = mock(CsvRecordRepository.class);
        List<CsvRecord> savedRecords = new ArrayList<>();

        when(importRepo.save(any(CsvImport.class))).thenReturn(100L);
        when(importRepo.findById(100L)).thenReturn(Optional.empty());
        doAnswer(inv -> {
            List<CsvRecord> recs = inv.getArgument(1);
            savedRecords.addAll(recs);
            return null;
        }).when(recordRepo).saveAll(eq(100L), anyList());

        CsvUploadService uploadService = new CsvUploadService(
                importRepo, recordRepo, new CsvValidationService(), new CsvDuplicateService());
        ReflectionTestUtils.setField(uploadService, "uploadsDir", tempDir.toString());
        ReflectionTestUtils.setField(uploadService, "maxFileBytes", 5242880L);

        String csv = buildCsvContent(25);
        MockMultipartFile file = new MockMultipartFile(
                "file", "small_25.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        CsvUploadResponse response = uploadService.uploadCsvFile(file);

        assertEquals(25, response.getImportInfo().getTotalRows());
        assertEquals(25, savedRecords.size());
        assertEquals(25, response.getPreviewRecords().size());
    }

    private List<CsvRecord> buildDummyRecords(int count) {
        List<CsvRecord> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            CsvRecord r = new CsvRecord();
            r.setRowNumber(i + 2);
            r.setRawLine((i + 1) + ",User" + i + ",Dev,Active");
            r.setRecordData("[\"" + (i + 1) + "\",\"User" + i + "\",\"Dev\",\"Active\"]");
            r.setColumnCount(4);
            r.setRecordStatus("VALID");
            r.setActiveFlag("ACTIVE");
            r.setDuplicate(false);
            r.setValidationMessage(null);
            list.add(r);
        }
        return list;
    }

    private String buildCsvContent(int dataRows) {
        StringBuilder sb = new StringBuilder("ID,Name,Role,Status\n");
        for (int i = 1; i <= dataRows; i++) {
            sb.append(i).append(",User").append(i).append(",Developer,Active\n");
        }
        return sb.toString();
    }
}
