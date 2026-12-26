/* ============================================================================
   Results & Analytics Page Controller (pages/results.html)
   Live search, filtering, diagnostics (validation/duplicates), and CSV export.
   ============================================================================ */

let savedOpsCache = [];
let modalRawJson = "";

document.addEventListener("DOMContentLoaded", () => {
    loadImportsAndData();

    document.getElementById("resultsImportSelect").addEventListener("change", (e) => {
        setActiveImportId(e.target.value);
        document.getElementById("diagnosticsSection").classList.add("hidden");
        loadSelectedImportRecords();
    });

    document.getElementById("applyFiltersBtn").addEventListener("click", loadSelectedImportRecords);
    document.getElementById("searchInput").addEventListener("keydown", (e) => {
        if (e.key === "Enter") loadSelectedImportRecords();
    });
    document.getElementById("statusFilter").addEventListener("change", loadSelectedImportRecords);
    document.getElementById("activeFilter").addEventListener("change", loadSelectedImportRecords);

    document.getElementById("resetFiltersBtn").addEventListener("click", () => {
        document.getElementById("searchInput").value = "";
        document.getElementById("statusFilter").value = "ALL";
        document.getElementById("activeFilter").value = "ALL";
        loadSelectedImportRecords();
    });

    document.getElementById("inspectValidationBtn").addEventListener("click", () => loadDiagnostics("validate"));
    document.getElementById("inspectDuplicatesBtn").addEventListener("click", () => loadDiagnostics("duplicates"));
    document.getElementById("closeDiagnosticsBtn").addEventListener("click", () => {
        document.getElementById("diagnosticsSection").classList.add("hidden");
    });

    document.getElementById("downloadProcessedBtn").addEventListener("click", () => {
        const id = document.getElementById("resultsImportSelect").value;
        if (!id) {
            showToast("Please select a dataset first.", "warning", "No Dataset");
            return;
        }
        downloadFileUrl(`/export/${id}`);
        showToast(`Downloading processed CSV for Import #${id}.`, "info", "Export Started");
    });

    document.getElementById("downloadErrorsBtn").addEventListener("click", () => {
        const id = document.getElementById("resultsImportSelect").value;
        if (!id) {
            showToast("Please select a dataset first.", "warning", "No Dataset");
            return;
        }
        downloadFileUrl(`/errors/${id}`);
        showToast(`Downloading error report CSV for Import #${id}.`, "info", "Export Started");
    });

    // JSON Modal controls
    const closeJsonModal = () => document.getElementById("jsonModal").classList.add("hidden");
    document.getElementById("closeJsonModalBtn").addEventListener("click", closeJsonModal);
    document.getElementById("dismissJsonModalBtn").addEventListener("click", closeJsonModal);
    document.getElementById("jsonModal").addEventListener("click", (e) => {
        if (e.target.id === "jsonModal") closeJsonModal();
    });
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape") closeJsonModal();
    });
    document.getElementById("copyModalJsonBtn").addEventListener("click", () => {
        if (!modalRawJson) return;
        navigator.clipboard.writeText(modalRawJson)
            .then(() => showToast("JSON copied to clipboard.", "success", "Copied"))
            .catch(() => showToast("Unable to copy automatically.", "warning"));
    });
});

async function loadImportsAndData() {
    try {
        const imports = await apiFetch("/imports");
        const activeId = getActiveImportId() || (imports[0] ? String(imports[0].importId) : "");
        populateImportSelect("resultsImportSelect", imports, activeId);
        if (activeId) {
            setActiveImportId(activeId);
            await loadSelectedImportRecords();
        } else {
            showEmptyState(
                "recordsTableContainer",
                "No CSV imports yet",
                "Upload a file or load a sample dataset from the Upload page.",
                `<a href="upload.html" class="btn btn-primary btn-sm">Upload CSV</a>`
            );
            document.getElementById("resultsKpis").innerHTML = "";
        }
    } catch (err) {
        showAlert("resultsAlert", err.message, "error");
        showEmptyState(
            "recordsTableContainer",
            "Could not load datasets",
            "Verify that the Spring Boot backend is running on http://localhost:8080."
        );
    }
}

async function loadSelectedImportRecords() {
    const id = document.getElementById("resultsImportSelect").value;
    if (!id) return;

    const search = document.getElementById("searchInput").value.trim();
    const status = document.getElementById("statusFilter").value;
    const active = document.getElementById("activeFilter").value;

    const qs = new URLSearchParams();
    if (search) qs.set("search", search);
    if (status && status !== "ALL") qs.set("status", status);
    if (active && active !== "ALL") qs.set("active", active);

    document.getElementById("resultsProcessLink").href = `processing.html?id=${id}`;
    showLoading("recordsTableContainer", "Loading records from MySQL...");
    clearAlert("resultsAlert");

    try {
        const [data, savedOps] = await Promise.all([
            apiFetch(`/imports/${id}/records?${qs.toString()}`),
            apiFetch(`/results/${id}`)
        ]);
        savedOpsCache = savedOps || [];
        renderImportInfo(data.importInfo);
        renderKpis(data.importInfo);
        renderRecordsTable(data);
        renderSavedOperations(savedOpsCache);
    } catch (err) {
        showAlert("resultsAlert", err.message, "error");
        document.getElementById("recordsTableContainer").innerHTML = "";
    }
}

function renderImportInfo(imp) {
    const strip = document.getElementById("importInfoStrip");
    strip.classList.remove("hidden");
    strip.innerHTML = `
        <span class="meta-pill">Import <strong>#${imp.importId}</strong></span>
        <span class="meta-pill">File: <strong>${escapeHtml(imp.originalFilename)}</strong></span>
        <span class="meta-pill">Columns: <strong>${formatNumber(imp.totalColumns)}</strong></span>
        <span class="meta-pill">Uploaded: <strong>${escapeHtml(formatDate(imp.uploadDate))}</strong></span>
        <span class="meta-pill">${statusBadge(imp.processingStatus)}</span>
    `;
}

function renderKpis(imp) {
    document.getElementById("resultsKpis").innerHTML = `
        <article class="kpi-card kpi-navy">
            <div class="kpi-label">Total Processed</div>
            <div class="kpi-value">${formatNumber(imp.totalRows)}</div>
            <div class="kpi-sub">${formatNumber(imp.totalColumns)} header columns</div>
        </article>
        <article class="kpi-card kpi-success">
            <div class="kpi-label">Valid Records</div>
            <div class="kpi-value">${formatNumber(imp.validCount)}</div>
            <div class="kpi-sub">Passed validation</div>
        </article>
        <article class="kpi-card kpi-danger">
            <div class="kpi-label">Invalid Records</div>
            <div class="kpi-value">${formatNumber(imp.invalidCount)}</div>
            <div class="kpi-sub">Schema / empty errors</div>
        </article>
        <article class="kpi-card kpi-warning">
            <div class="kpi-label">Duplicate Records</div>
            <div class="kpi-value">${formatNumber(imp.duplicateCount)}</div>
            <div class="kpi-sub">Repeated rows detected</div>
        </article>
        <article class="kpi-card kpi-primary">
            <div class="kpi-label">Active / Inactive</div>
            <div class="kpi-value">${formatNumber(imp.activeCount)} / ${formatNumber(imp.inactiveCount)}</div>
            <div class="kpi-sub">Status breakdown</div>
        </article>
    `;
}

async function loadDiagnostics(type) {
    const id = document.getElementById("resultsImportSelect").value;
    if (!id) {
        showToast("Please select a dataset first.", "warning", "No Dataset");
        return;
    }

    const section = document.getElementById("diagnosticsSection");
    section.classList.remove("hidden");
    const title = type === "duplicates" ? "Duplicate Detection Results" : "Validation Issues Report";
    document.getElementById("diagnosticsTitle").textContent = title;
    document.getElementById("diagnosticsDesc").textContent = "Querying backend...";
    showLoading("diagnosticsBody", `Fetching ${title.toLowerCase()}...`);

    try {
        const res = await apiFetch(`/${type}/${id}`);
        document.getElementById("diagnosticsDesc").textContent =
            `${res.filename} · Valid: ${res.validCount} · Invalid: ${res.invalidCount} · Empty: ${res.emptyCount} · Duplicates: ${res.duplicateCount}`;

        if (!res.issues || !res.issues.length) {
            showEmptyState("diagnosticsBody", "No issues found", `Zero flagged rows returned for ${type === "duplicates" ? "duplicate detection" : "validation"}.`);
        } else {
            document.getElementById("diagnosticsBody").innerHTML = `
                <div class="table-wrap" style="max-height:300px; overflow:auto;">
                    <table class="data-table">
                        <thead><tr><th>Line #</th><th>Status</th><th>Issue Details</th><th>Raw Row</th></tr></thead>
                        <tbody>
                            ${res.issues.map(iss => `
                                <tr class="${iss.status === "DUPLICATE" ? "row-duplicate" : "row-invalid"}">
                                    <td class="num-cell">${iss.rowNumber}</td>
                                    <td>${statusBadge(iss.status)}</td>
                                    <td style="font-size:12.5px;">${escapeHtml(iss.message)}</td>
                                    <td><code style="font-size:11.5px;">${escapeHtml(iss.rawLine || "(empty)")}</code></td>
                                </tr>
                            `).join("")}
                        </tbody>
                    </table>
                </div>
            `;
        }
        section.scrollIntoView({ behavior: "smooth", block: "nearest" });
    } catch (err) {
        showAlert("resultsAlert", err.message, "error");
        section.classList.add("hidden");
    }
}

function renderRecordsTable(data) {
    const headers = data.headers || [];
    const records = data.records || [];
    document.getElementById("recordsMatchedMeta").textContent =
        `Showing ${formatNumber(data.totalMatched)} of ${formatNumber(data.importInfo.totalRows)} row(s) for '${data.importInfo.originalFilename}'`;

    if (!records.length) {
        showEmptyState("recordsTableContainer", "No matching records", "Try adjusting your search query or resetting the filters.");
        return;
    }

    const headCols = headers.map(h => `<th>${escapeHtml(h || "(blank)")}</th>`).join("");
    const rowsHtml = records.map(r => {
        const fields = r.fields || [];
        const rowCls = r.recordStatus === "INVALID" || r.recordStatus === "EMPTY" ? "row-invalid"
            : r.recordStatus === "DUPLICATE" ? "row-duplicate" : "";
        const cells = headers.map((_, idx) => {
            const v = idx < fields.length ? fields[idx] : "";
            return v === "" ? `<td class="empty-cell">(empty)</td>` : `<td>${escapeHtml(v)}</td>`;
        }).join("");
        return `
            <tr class="${rowCls}">
                <td class="num-cell">${r.rowNumber}</td>
                ${cells}
                <td class="num-cell">${r.columnCount}</td>
                <td>${statusBadge(r.recordStatus)}</td>
                <td>${statusBadge(r.activeFlag)}</td>
                <td style="font-size:12px; color:var(--text-secondary);">${escapeHtml(r.validationMessage || "—")}</td>
            </tr>
        `;
    }).join("");

    document.getElementById("recordsTableContainer").innerHTML = `
        <div class="table-wrap" style="max-height:480px; overflow:auto;">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>Line #</th>
                        ${headCols}
                        <th>Cols</th>
                        <th>Status</th>
                        <th>Active</th>
                        <th>Validation Issues</th>
                    </tr>
                </thead>
                <tbody>${rowsHtml}</tbody>
            </table>
        </div>
    `;
}

function renderSavedOperations(ops) {
    const container = document.getElementById("savedResultsContainer");
    if (!ops || !ops.length) {
        showEmptyState(
            "savedResultsContainer",
            "No saved operation outputs yet",
            "Execute any of the 5 CSV operations on the Processing page to save results here.",
            `<a href="processing.html?id=${encodeURIComponent(document.getElementById("resultsImportSelect").value || "")}" class="btn btn-primary btn-sm">Open Processing</a>`
        );
        return;
    }

    container.innerHTML = `
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>Result ID</th>
                        <th>Operation</th>
                        <th>Matched Count</th>
                        <th>Executed At</th>
                        <th>JSON Preview</th>
                        <th>Action</th>
                    </tr>
                </thead>
                <tbody>
                    ${ops.map((op, idx) => {
                        const raw = op.resultJson || "";
                        const snippet = raw.slice(0, 90) + (raw.length > 90 ? "…" : "");
                        return `
                            <tr>
                                <td class="num-cell" style="color:var(--text-muted);">#${op.resultId}</td>
                                <td><span class="badge badge-info badge-no-dot">${escapeHtml(op.operationType)}</span></td>
                                <td class="num-cell">${formatNumber(op.summaryCount)}</td>
                                <td style="white-space:nowrap; font-size:12px; color:var(--text-muted);">${escapeHtml(formatDate(op.createdAt))}</td>
                                <td class="truncate-cell"><code style="font-size:11.5px;">${escapeHtml(snippet)}</code></td>
                                <td>
                                    <button type="button" class="btn btn-secondary btn-sm" onclick="openJsonModal(${idx})">Inspect JSON</button>
                                </td>
                            </tr>
                        `;
                    }).join("")}
                </tbody>
            </table>
        </div>
    `;
}

function openJsonModal(idx) {
    const op = savedOpsCache[idx];
    if (!op) return;
    modalRawJson = op.resultJson || "[]";
    document.getElementById("jsonModalTitle").textContent = `${op.operationType} (Result #${op.resultId})`;
    document.getElementById("jsonModalSubtitle").textContent =
        `${formatNumber(op.summaryCount)} matched · Executed ${formatDate(op.createdAt)}`;
    try {
        document.getElementById("jsonModalContent").textContent = JSON.stringify(JSON.parse(modalRawJson), null, 2);
    } catch {
        document.getElementById("jsonModalContent").textContent = modalRawJson;
    }
    document.getElementById("jsonModal").classList.remove("hidden");
}
