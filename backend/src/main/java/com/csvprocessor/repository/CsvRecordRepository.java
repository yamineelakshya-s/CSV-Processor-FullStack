package com.csvprocessor.repository;

import com.csvprocessor.model.CsvRecord;
import com.csvprocessor.service.CsvParser;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

/**
 * JDBC repository for the `csv_records` table using Spring JdbcTemplate.
 */
@Repository
public class CsvRecordRepository {

    public static final int BATCH_SIZE = 1000;

    private final JdbcTemplate jdbcTemplate;

    private final RowMapper<CsvRecord> rowMapper = (rs, rowNum) -> {
        CsvRecord r = new CsvRecord();
        r.setRecordId(rs.getLong("record_id"));
        r.setImportId(rs.getLong("import_id"));
        r.setRowNumber(rs.getInt("source_row_number"));
        r.setRawLine(rs.getString("raw_line"));
        String data = rs.getString("record_data");
        r.setRecordData(data);
        r.setFields(CsvParser.fromJsonStringArray(data));
        r.setColumnCount(rs.getInt("column_count"));
        r.setRecordStatus(rs.getString("record_status"));
        r.setActiveFlag(rs.getString("active_flag"));
        r.setDuplicate(rs.getBoolean("is_duplicate"));
        r.setValidationMessage(rs.getString("validation_message"));
        return r;
    };

    public CsvRecordRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void saveAll(Long importId, List<CsvRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO csv_records (
                    import_id, source_row_number, raw_line, record_data,
                    column_count, record_status, active_flag, is_duplicate, validation_message
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        for (int start = 0; start < records.size(); start += BATCH_SIZE) {
            int end = Math.min(start + BATCH_SIZE, records.size());
            List<CsvRecord> batch = records.subList(start, end);
            jdbcTemplate.batchUpdate(sql, new BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement ps, int i) throws SQLException {
                    CsvRecord r = batch.get(i);
                    ps.setLong(1, importId);
                    ps.setInt(2, r.getRowNumber());
                    ps.setString(3, r.getRawLine());
                    ps.setString(4, r.getRecordData());
                    ps.setInt(5, r.getColumnCount());
                    ps.setString(6, r.getRecordStatus());
                    ps.setString(7, r.getActiveFlag());
                    ps.setBoolean(8, r.isDuplicate());
                    ps.setString(9, r.getValidationMessage());
                }

                @Override
                public int getBatchSize() {
                    return batch.size();
                }
            });
        }
    }

    public List<CsvRecord> findByImportId(Long importId) {
        String sql = """
                SELECT record_id, import_id, source_row_number, raw_line, record_data,
                       column_count, record_status, active_flag, is_duplicate, validation_message
                FROM csv_records
                WHERE import_id = ?
                ORDER BY source_row_number ASC
                """;
        return jdbcTemplate.query(sql, rowMapper, importId);
    }

    public List<CsvRecord> findByImportIdAndStatus(Long importId, String status) {
        String sql = """
                SELECT record_id, import_id, source_row_number, raw_line, record_data,
                       column_count, record_status, active_flag, is_duplicate, validation_message
                FROM csv_records
                WHERE import_id = ? AND record_status = ?
                ORDER BY source_row_number ASC
                """;
        return jdbcTemplate.query(sql, rowMapper, importId, status);
    }
}
