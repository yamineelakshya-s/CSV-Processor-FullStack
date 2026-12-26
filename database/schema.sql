-- ============================================================================
-- CSV Processor - Java Full-Stack Data Processing and Analytics System
-- Database Schema Script (MySQL 8.4 LTS)
-- Uses plain SQL + Spring JdbcTemplate (no Hibernate / no JPA).
-- Safe to run multiple times (uses IF NOT EXISTS).
-- ============================================================================

CREATE DATABASE IF NOT EXISTS csv_processor_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE csv_processor_db;

-- ----------------------------------------------------------------------------
-- Table 1: csv_imports
-- Stores one summary row per uploaded CSV file or loaded sample dataset.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS csv_imports (
    import_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename   VARCHAR(255) NULL,
    upload_date       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total_rows        INT NOT NULL DEFAULT 0,
    total_columns     INT NOT NULL DEFAULT 0,
    active_count      INT NOT NULL DEFAULT 0,
    inactive_count    INT NOT NULL DEFAULT 0,
    valid_count       INT NOT NULL DEFAULT 0,
    invalid_count     INT NOT NULL DEFAULT 0,
    duplicate_count   INT NOT NULL DEFAULT 0,
    processing_status VARCHAR(30) NOT NULL DEFAULT 'UPLOADED',
    header_json       TEXT NULL,
    CONSTRAINT chk_import_status
        CHECK (processing_status IN ('UPLOADED', 'PROCESSED', 'FAILED')),
    CONSTRAINT chk_import_counts
        CHECK (total_rows >= 0 AND total_columns >= 0 AND active_count >= 0
               AND inactive_count >= 0 AND valid_count >= 0
               AND invalid_count >= 0 AND duplicate_count >= 0),
    INDEX idx_csv_imports_upload_date (upload_date DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Table 2: csv_records
-- Stores every parsed row from an imported CSV file.
-- Deleting a csv_imports row automatically deletes its child rows (CASCADE).
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS csv_records (
    record_id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    import_id          BIGINT NOT NULL,
    source_row_number  INT NOT NULL,
    raw_line           TEXT NOT NULL,
    record_data        JSON NULL,
    column_count       INT NOT NULL DEFAULT 0,
    record_status      VARCHAR(20) NOT NULL DEFAULT 'VALID',
    active_flag        VARCHAR(20) NULL,
    is_duplicate       BOOLEAN NOT NULL DEFAULT FALSE,
    validation_message VARCHAR(500) NULL,
    CONSTRAINT fk_records_import
        FOREIGN KEY (import_id) REFERENCES csv_imports (import_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_record_status
        CHECK (record_status IN ('VALID', 'INVALID', 'EMPTY', 'DUPLICATE')),
    CONSTRAINT chk_active_flag
        CHECK (active_flag IS NULL OR active_flag IN ('ACTIVE', 'INACTIVE', 'UNKNOWN')),
    INDEX idx_csv_records_import_row (import_id, source_row_number),
    INDEX idx_csv_records_import_status (import_id, record_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Table 3: processing_results
-- Stores saved JSON outputs of the 5 original internship tasks plus
-- validation and duplicate-detection runs.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS processing_results (
    result_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    import_id      BIGINT NOT NULL,
    operation_type VARCHAR(40) NOT NULL,
    result_json    LONGTEXT NOT NULL,
    summary_count  INT NOT NULL DEFAULT 0,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_results_import
        FOREIGN KEY (import_id) REFERENCES csv_imports (import_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_operation_type
        CHECK (operation_type IN (
            'ROW_ECHO',
            'COLUMN_COUNTER',
            'NAME_EXTRACTOR',
            'ACTIVE_FILTER',
            'SUMMARY_PROCESSOR',
            'VALIDATION',
            'DUPLICATE_DETECTION'
        )),
    INDEX idx_processing_results_import_op (import_id, operation_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Verification queries (run in MySQL Workbench or CLI after executing schema):
-- SHOW DATABASES;
-- USE csv_processor_db;
-- SHOW TABLES;
-- DESCRIBE csv_imports;
-- DESCRIBE csv_records;
-- DESCRIBE processing_results;
-- ----------------------------------------------------------------------------
