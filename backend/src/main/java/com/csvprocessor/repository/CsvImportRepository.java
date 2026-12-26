package com.csvprocessor.repository;

import com.csvprocessor.model.CsvImport;
import com.csvprocessor.service.CsvParser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository for the `csv_imports` table using Spring JdbcTemplate.
 * All queries use parameterized placeholders (?) to prevent SQL injection.
 */
@Repository
public class CsvImportRepository {

    private final JdbcTemplate jdbcTemplate;

    private final RowMapper<CsvImport> rowMapper = (rs, rowNum) -> {
        CsvImport imp = new CsvImport();
        imp.setImportId(rs.getLong("import_id"));
        imp.setOriginalFilename(rs.getString("original_filename"));
        imp.setStoredFilename(rs.getString("stored_filename"));
        imp.setUploadDate(rs.getTimestamp("upload_date"));
        imp.setTotalRows(rs.getInt("total_rows"));
        imp.setTotalColumns(rs.getInt("total_columns"));
        imp.setActiveCount(rs.getInt("active_count"));
        imp.setInactiveCount(rs.getInt("inactive_count"));
        imp.setValidCount(rs.getInt("valid_count"));
        imp.setInvalidCount(rs.getInt("invalid_count"));
        imp.setDuplicateCount(rs.getInt("duplicate_count"));
        imp.setProcessingStatus(rs.getString("processing_status"));
        String headerJson = rs.getString("header_json");
        imp.setHeaderJson(headerJson);
        imp.setHeaders(CsvParser.fromJsonStringArray(headerJson));
        return imp;
    };

    public CsvImportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long save(CsvImport imp) {
        String sql = """
                INSERT INTO csv_imports (
                    original_filename, stored_filename, total_rows, total_columns,
                    active_count, inactive_count, valid_count, invalid_count,
                    duplicate_count, processing_status, header_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, imp.getOriginalFilename());
            ps.setString(2, imp.getStoredFilename());
            ps.setInt(3, imp.getTotalRows());
            ps.setInt(4, imp.getTotalColumns());
            ps.setInt(5, imp.getActiveCount());
            ps.setInt(6, imp.getInactiveCount());
            ps.setInt(7, imp.getValidCount());
            ps.setInt(8, imp.getInvalidCount());
            ps.setInt(9, imp.getDuplicateCount());
            ps.setString(10, imp.getProcessingStatus());
            ps.setString(11, imp.getHeaderJson());
            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();
        return key != null ? key.longValue() : null;
    }

    public List<CsvImport> findAll() {
        String sql = """
                SELECT import_id, original_filename, stored_filename, upload_date,
                       total_rows, total_columns, active_count, inactive_count,
                       valid_count, invalid_count, duplicate_count, processing_status, header_json
                FROM csv_imports
                ORDER BY upload_date DESC, import_id DESC
                """;
        return jdbcTemplate.query(sql, rowMapper);
    }

    public List<CsvImport> findRecent(int limit) {
        String sql = """
                SELECT import_id, original_filename, stored_filename, upload_date,
                       total_rows, total_columns, active_count, inactive_count,
                       valid_count, invalid_count, duplicate_count, processing_status, header_json
                FROM csv_imports
                ORDER BY upload_date DESC, import_id DESC
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, rowMapper, limit);
    }

    public Optional<CsvImport> findById(Long importId) {
        String sql = """
                SELECT import_id, original_filename, stored_filename, upload_date,
                       total_rows, total_columns, active_count, inactive_count,
                       valid_count, invalid_count, duplicate_count, processing_status, header_json
                FROM csv_imports
                WHERE import_id = ?
                """;
        List<CsvImport> list = jdbcTemplate.query(sql, rowMapper, importId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public void updateStatus(Long importId, String status) {
        String sql = "UPDATE csv_imports SET processing_status = ? WHERE import_id = ?";
        jdbcTemplate.update(sql, status, importId);
    }

    public int deleteById(Long importId) {
        String sql = "DELETE FROM csv_imports WHERE import_id = ?";
        return jdbcTemplate.update(sql, importId);
    }
}
