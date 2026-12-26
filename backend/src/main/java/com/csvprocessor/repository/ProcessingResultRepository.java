package com.csvprocessor.repository;

import com.csvprocessor.model.ProcessingResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

/**
 * JDBC repository for the `processing_results` table using Spring JdbcTemplate.
 */
@Repository
public class ProcessingResultRepository {

    private final JdbcTemplate jdbcTemplate;

    private final RowMapper<ProcessingResult> rowMapper = (rs, rowNum) -> {
        ProcessingResult res = new ProcessingResult();
        res.setResultId(rs.getLong("result_id"));
        res.setImportId(rs.getLong("import_id"));
        res.setOperationType(rs.getString("operation_type"));
        res.setResultJson(rs.getString("result_json"));
        res.setSummaryCount(rs.getInt("summary_count"));
        res.setCreatedAt(rs.getTimestamp("created_at"));
        return res;
    };

    public ProcessingResultRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long save(ProcessingResult result) {
        String sql = """
                INSERT INTO processing_results (import_id, operation_type, result_json, summary_count)
                VALUES (?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, result.getImportId());
            ps.setString(2, result.getOperationType());
            ps.setString(3, result.getResultJson());
            ps.setInt(4, result.getSummaryCount());
            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();
        return key != null ? key.longValue() : null;
    }

    public List<ProcessingResult> findByImportId(Long importId) {
        String sql = """
                SELECT result_id, import_id, operation_type, result_json, summary_count, created_at
                FROM processing_results
                WHERE import_id = ?
                ORDER BY created_at DESC, result_id DESC
                """;
        return jdbcTemplate.query(sql, rowMapper, importId);
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM processing_results", Integer.class);
        return count != null ? count : 0;
    }
}
