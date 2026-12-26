# CSV Processor – Java Full-Stack Data Processing and Analytics System

A portfolio-grade full-stack web application built on top of the **AICTE–EduSkills Java Full Stack Virtual Internship** console assignment (`CSV Processor Project`).

- **Original Internship Project:** Core Java console app reading CSV streams and emitting JSON for **5 independent processing tasks**.
- **Enhanced Full-Stack Version (this repository):** Adds **Spring Boot REST APIs**, **Spring JDBC (`JdbcTemplate`)**, **MySQL 8.4 LTS**, **quote-aware Core Java CSV parsing**, **data validation**, **duplicate detection**, **search & filtering**, **CSV/error report exports**, **chunked JDBC batch inserts**, **upload preview capping**, and a redesigned **Enterprise SaaS Dashboard** using pure HTML5, CSS3, and Vanilla JavaScript.

---

## Technology Stack

- **Backend:** Java 21 LTS, Spring Boot `3.5.16`, Spring Web / MVC, Spring JDBC (`JdbcTemplate`), Maven `3.9.16`
- **Database:** MySQL Community Server `8.4 LTS` (`csv_processor_db`)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript, Fetch API, inline SVG icons & interactive SVG charts
- **By Design (Not Used):** React, Angular, Vue, Hibernate, Spring Data JPA, Spring Security, JWT, Node.js, Python

---

## Architecture

```text
Frontend (HTML5 / CSS3 / Vanilla JS / Fetch API / Inline SVG Charts)
   ↓  http://localhost:8080/api/csv/**
Spring Boot REST Controllers (CsvUploadController, CsvProcessingController, CsvHistoryController)
   ↓
Service Layer & Core Java Logic (CsvUploadService, CsvProcessingService, CsvParser, CsvValidationService, CsvDuplicateService)
   ↓
Parameterized SQL via JdbcTemplate (CsvImportRepository, CsvRecordRepository, ProcessingResultRepository)
   ↓  rewriteBatchedStatements=true + 1,000-row chunked batches
MySQL 8.4 LTS (csv_processor_db: csv_imports, csv_records, processing_results)
```

Spring Boot serves the standalone `frontend/` directory directly via `WebConfig`, so no separate frontend dev server is required.

---

## Main Features

- **Analytics Dashboard:** Live KPI cards (`Total Imports`, `Total Rows`, `Valid Records`, `Invalid Records`, `Duplicate Records`, `Processing Ops`), Active/Inactive ratio bar, interactive SVG Record Distribution donut chart, Import Activity grouped bar chart, Recent Imports table, and quick sample loader.
- **CSV Upload & Preview:** Drag-and-drop & file-picker upload (`.csv`, max `5 MB`), client-side pre-upload preview (first 10 rows), real XHR upload progress bar, server-side validation, and built-in sample datasets (`employees.csv`, `students.csv`, `sales.csv`).
- **5 Independent Processing Operations:** Dedicated workspace cards with execution status, saved-run indicators, structured table output, and exact copyable JSON output.
- **Results & Diagnostics:** Live search, validation status filtering (`VALID`, `INVALID`, `DUPLICATE`, `EMPTY`), active/inactive filtering, expandable validation & duplicate reports, saved operation history with JSON inspection modal, processed CSV export, and error report export.
- **Import History:** Summary KPIs, search by filename or Import ID, status filtering, Import Details modal (headers, counts, saved operations), CSV download, and safe delete confirmation modal (cascades child records).

---

## The 5 Original Internship Tasks Preserved

| # | Operation | Exact JSON Output Format |
| --- | --- | --- |
| 1 | **CSV Row Echo** (`ROW_ECHO`) | `[{"row":["101,John,Developer,Active"]}]` |
| 2 | **CSV Column Counter** (`COLUMN_COUNTER`) | `[{"cols":["4"]}]` *(preserves trailing empty columns)* |
| 3 | **CSV Name Extractor** (`NAME_EXTRACTOR`) | `[{"name":["John"]}]` or `{"name":[]}` |
| 4 | **CSV Active Filter** (`ACTIVE_FILTER`) | `[{"status":["active"]}]` or `{"status":[]}` *(trimmed, case-insensitive)* |
| 5 | **CSV Summary Processor** (`SUMMARY_PROCESSOR`) | `[{"csv":["101:John"]}]` or `{"csv":[]}` |

---

## Performance Optimizations

| Optimization | Implementation | Location |
| --- | --- | --- |
| **Multipart framing overhead** | `max-file-size=5MB`, `max-request-size=6MB` (1 MB headroom for `multipart/form-data` headers/boundaries so exact 5 MB files are not prematurely rejected) | `backend/src/main/resources/application.properties` |
| **MySQL batch rewriting** | `rewriteBatchedStatements=true` appended to the default JDBC URL | `backend/src/main/resources/application.properties` |
| **Chunked JDBC batch inserts** | `CsvRecordRepository.saveAll()` inserts in chunks of **`1,000` records** (`BATCH_SIZE = 1000`) inside the existing `@Transactional` boundary | `backend/src/main/java/com/csvprocessor/repository/CsvRecordRepository.java` |
| **Upload preview cap** | `CsvUploadResponse.previewRecords` is capped at the first **`100` records** (`MAX_PREVIEW_RECORDS = 100`), while **100% of rows** are still validated, deduplicated, counted, and persisted in MySQL | `backend/src/main/java/com/csvprocessor/service/CsvUploadService.java` |

*Verified live with a 1,205-row valid CSV (`Import #6`, `test_1205_valid.csv`): all 1,205 records persisted in MySQL, upload preview returned 100 records, and processed CSV export returned 1,206 lines (header + 1,205 data rows).*

---

## Database Setup

Execute `database/schema.sql` in MySQL Workbench or PowerShell (idempotent — uses `IF NOT EXISTS`):

```powershell
mysql -u root -p < "C:\Users\Hp\.gemini\antigravity\scratch\CSV-Processor-FullStack\database\schema.sql"
```

Tables created in `csv_processor_db`:
- `csv_imports` — one summary row per uploaded file or sample dataset.
- `csv_records` — parsed rows with validation status, active flag, duplicate indicator, and error message (`ON DELETE CASCADE`).
- `processing_results` — saved JSON outputs for all 5 processing tasks plus validation and duplicate-detection runs (`ON DELETE CASCADE`).

---

## Application Configuration

Database credentials are **never hardcoded**. Override defaults using environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/csv_processor_db?...&rewriteBatchedStatements=true` | MySQL JDBC URL |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | *(empty — required at runtime)* | MySQL password (set in terminal session only) |

Key upload settings in `backend/src/main/resources/application.properties`:
- `server.port=8080`
- `spring.servlet.multipart.max-file-size=5MB`
- `spring.servlet.multipart.max-request-size=6MB`
- `csv.storage.max-file-bytes=5242880`
- `csv.storage.uploads-dir=../uploads`
- `csv.storage.exports-dir=../exports`
- `csv.storage.frontend-dir=../frontend`

---

## Backend Startup Instructions

### Option A: Run via packaged JAR (recommended)
```powershell
cd "C:\Users\Hp\.gemini\antigravity\scratch\CSV-Processor-FullStack\backend"
mvn package -DskipTests
$sec = Read-Host "Enter MySQL DB_PASSWORD (hidden)" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    java -jar target\csv-processor-backend-1.0.0.jar
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Variable sec, bstr -ErrorAction SilentlyContinue
}
```

### Option B: Run via Maven
```powershell
cd "C:\Users\Hp\.gemini\antigravity\scratch\CSV-Processor-FullStack\backend"
$env:DB_PASSWORD="YOUR_MYSQL_ROOT_PASSWORD"
mvn spring-boot:run
```

---

## Frontend Access URLs

Once Spring Boot is running on port `8080`:

| Page | URL |
| --- | --- |
| **Dashboard** | `http://localhost:8080/` |
| **Upload CSV** | `http://localhost:8080/pages/upload.html` |
| **Processing** | `http://localhost:8080/pages/processing.html` |
| **Results** | `http://localhost:8080/pages/results.html` |
| **Import History** | `http://localhost:8080/pages/history.html` |

---

## REST API Overview

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/csv/health` | Backend health check |
| `GET` | `/api/csv/dashboard/stats` | Aggregated KPI metrics + recent imports from MySQL |
| `GET` | `/api/csv/samples` | List built-in sample CSV datasets |
| `POST` | `/api/csv/samples/{filename}` | Load sample CSV into MySQL |
| `POST` | `/api/csv/upload` | Upload `.csv` file (multipart, max `5 MB` file / `6 MB` request, preview capped at `100` rows) |
| `GET` | `/api/csv/imports` | List all import history |
| `GET` | `/api/csv/imports/{id}` | Get import metadata & headers |
| `DELETE` | `/api/csv/imports/{id}` | Delete import & cascaded records/results |
| `GET` | `/api/csv/imports/{id}/records` | Retrieve/filter records (`?search=&status=&active=`) |
| `GET` | `/api/csv/statistics/{id}` | Get import statistics |
| `POST` | `/api/csv/process/{id}?operation=...` | Execute any of the 5 original tasks |
| `GET` | `/api/csv/results/{id}` | List saved operation outputs from MySQL |
| `GET` | `/api/csv/validate/{id}` | Run & save validation report snapshot |
| `GET` | `/api/csv/duplicates/{id}` | Run & save duplicate detection snapshot |
| `GET` | `/api/csv/export/{id}` | Download processed CSV |
| `GET` | `/api/csv/errors/{id}` | Download validation error report CSV |

---

## Testing Instructions

Run the JUnit 5 automated test suite (no MySQL connection required):

```powershell
cd "C:\Users\Hp\.gemini\antigravity\scratch\CSV-Processor-FullStack\backend"
mvn test
```

Test coverage (14 tests total):
- `CsvProcessorCoreTest` (9 tests): quote-aware CSV parsing, trailing empty columns, JSON array round-trip escaping, all 5 original internship tasks, and validation/duplicate checks across all 3 real sample datasets (`employees.csv`, `students.csv`, `sales.csv`).
- `CsvPerformanceOptimizationsTest` (5 tests): `application.properties` limits & `rewriteBatchedStatements=true`, chunked `batchUpdate` splitting (`[1000, 1000, 505]` for 2,505 rows, boundary `1,000`, empty/null lists), and 100-row upload preview capping while persisting all records.

---

## Project Folder Structure

```text
CSV-Processor-FullStack/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/csvprocessor/
│       │   │   ├── CsvProcessorApplication.java
│       │   │   ├── config/WebConfig.java
│       │   │   ├── controller/   (CsvUploadController, CsvProcessingController, CsvHistoryController)
│       │   │   ├── dto/          (CsvUploadResponse, CsvProcessingResponse, CsvValidationResponse, DashboardStatsResponse)
│       │   │   ├── exception/    (CsvProcessingException, GlobalExceptionHandler)
│       │   │   ├── model/        (CsvImport, CsvRecord, ProcessingResult)
│       │   │   ├── repository/   (CsvImportRepository, CsvRecordRepository, ProcessingResultRepository)
│       │   │   └── service/      (CsvParser, CsvUploadService, CsvProcessingService, CsvValidationService, CsvDuplicateService)
│       │   └── resources/
│       │       ├── application.properties
│       │       └── sample-data/  (employees.csv, students.csv, sales.csv)
│       └── test/java/com/csvprocessor/
│           ├── CsvProcessorCoreTest.java
│           └── CsvPerformanceOptimizationsTest.java
├── database/
│   └── schema.sql
├── frontend/
│   ├── index.html
│   ├── pages/                    (upload.html, processing.html, results.html, history.html)
│   ├── css/                      (style.css, dashboard.css, responsive.css)
│   └── js/                       (app.js, dashboard.js, upload.js, processing.js, results.js, history.js)
├── uploads/                      (stored uploaded CSV files)
├── exports/                      (export directory)
└── README.md
```

---

## Known Limitations & Future Scaling Ideas

- **In-memory processing:** Reading (`readAllLines`), duplicate detection (`HashMap`), task execution (`rawJson` + `items`), search/filtering, and CSV exports load the import into JVM heap — well suited for the current `5 MB` limit, but `10–100 MB+` files would benefit from line-by-line streaming, SQL-side duplicate hashing, and `StreamingResponseBody` exports.
- **Unpaginated list endpoints:** `GET /api/csv/imports`, `GET /api/csv/imports/{id}/records`, and `GET /api/csv/results/{id}` currently return full arrays/results (safe future path: add optional `?page=&size=` endpoints backed by SQL `LIMIT`/`OFFSET`).
- **Schema sizing:** `csv_records.validation_message` is `VARCHAR(500)` and `raw_line` is `TEXT` (64 KB); `processing_results.result_json` is bounded by MySQL's `max_allowed_packet` (64 MB default).
- **Local-only security posture:** No authentication/Spring Security by design (local portfolio project); CORS allows localhost origins and `"null"` for local file testing.
