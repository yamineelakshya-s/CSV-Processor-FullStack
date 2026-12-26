/* ============================================================================
   Processing Workspace Controller (pages/processing.html)
   Executes all 5 original CSV operations + Validation + Duplicate Detection.
   ============================================================================ */

const ALL_OPERATIONS = [
    "ROW_ECHO",
    "COLUMN_COUNTER",
    "NAME_EXTRACTOR",
    "ACTIVE_FILTER",
    "SUMMARY_PROCESSOR"
];

let importsCache = [];
let lastRawJson = "";

document.addEventListener("DOMContentLoaded", () => {
    loadImportsDropdown();

    document.getElementById("importSelect").addEventListener("change", (e) => {
        const id = e.target.value;
        setActiveImportId(id);
        updateDatasetContext(id);
        resetCardStatuses();
        if (id) loadSavedOpStatuses(id);
    });

    document.querySelectorAll(".run-op-btn").forEach(btn => {
        btn.addEventListener("click", () => runOperation(btn.dataset.op));
    });

    document.getElementById("runValidationBtn").addEventListener("click", () => runReport("validate"));
    document.getElementById("runDuplicatesBtn").addEventListener("click", () => runReport("duplicates"));

    document.getElementById("exportProcessedBtn").addEventListener("click", () => {
        const id = getSelectedId();
        if (id) {
            downloadFileUrl(`/export/${id}`);
            showToast(`Downloading processed CSV for Import #${id}.`, "info", "Export Started");
        }
    });

    document.getElementById("exportErrorsBtn").addEventListener("click", () => {
        const id = getSelectedId();
        if (id) {
            downloadFileUrl(`/errors/${id}`);
            showToast(`Downloading error report CSV for Import #${id}.`, "info", "Export Started");
        }
    });

    document.getElementById("copyJsonBtn").addEventListener("click", () => {
        if (!lastRawJson) return;
        navigator.clipboard.writeText(lastRawJson)
            .then(() => showToast("Exact JSON output copied to clipboard.", "success", "Copied"))
            .catch(() => showAlert("processingAlert", "Could not copy automatically. Please select and copy the JSON text.", "warning"));
    });
});

async function loadImportsDropdown() {
    try {
        const imports = await apiFetch("/imports");
        importsCache = imports || [];
        const activeId = getActiveImportId() || (importsCache[0] ? String(importsCache[0].importId) : "");
        populateImportSelect("importSelect", importsCache, activeId);

        if (activeId) {
            setActiveImportId(activeId);
            updateDatasetContext(activeId);
            loadSavedOpStatuses(activeId);
        } else {
            showAlert("processingAlert", "No datasets found yet. Go to Upload CSV to upload a file or load a sample dataset.", "info");
        }
    } catch (err) {
        showAlert("processingAlert", err.message, "error");
        populateImportSelect("importSelect", [], "");
        setExecStatus("error", "Could not load datasets from backend.");
    }
}

function updateDatasetContext(id) {
    const strip = document.getElementById("datasetMetaStrip");
    const link = document.getElementById("viewAllResultsLink");
    const imp = importsCache.find(item => String(item.importId) === String(id));

    if (!imp) {
        strip.classList.add("hidden");
        if (link) link.href = "results.html";
        return;
    }

    if (link) link.href = `results.html?id=${imp.importId}`;
    strip.classList.remove("hidden");
    strip.innerHTML = `
        <span class="meta-pill">Import <strong>#${imp.importId}</strong></span>
        <span class="meta-pill">Rows: <strong>${formatNumber(imp.totalRows)}</strong></span>
        <span class="meta-pill">Columns: <strong>${formatNumber(imp.totalColumns)}</strong></span>
        <span class="meta-pill">Valid: <strong class="text-success">${formatNumber(imp.validCount)}</strong></span>
        <span class="meta-pill">Invalid: <strong class="${imp.invalidCount > 0 ? "text-danger" : ""}">${formatNumber(imp.invalidCount)}</strong></span>
        <span class="meta-pill">Duplicates: <strong class="${imp.duplicateCount > 0 ? "text-warning" : ""}">${formatNumber(imp.duplicateCount)}</strong></span>
        <span class="meta-pill">${statusBadge(imp.processingStatus)}</span>
    `;
}

function resetCardStatuses() {
    ALL_OPERATIONS.forEach(op => {
        const card = document.getElementById(`opCard-${op}`);
        const statusEl = document.getElementById(`opStatus-${op}`);
        const countEl = document.getElementById(`opCount-${op}`);
        if (card) card.classList.remove("selected");
        if (statusEl) statusEl.innerHTML = `<span class="badge badge-neutral">Idle</span>`;
        if (countEl) countEl.textContent = "—";
    });
}

async function loadSavedOpStatuses(importId) {
    try {
        const saved = await apiFetch(`/results/${importId}`);
        if (!saved || !saved.length) return;
        // Keep latest entry per operation type
        const latestByOp = {};
        saved.forEach(r => {
            if (r.operationType && !latestByOp[r.operationType]) {
                latestByOp[r.operationType] = r;
            }
        });
        ALL_OPERATIONS.forEach(op => {
            const match = latestByOp[op];
            if (match) {
                document.getElementById(`opStatus-${op}`).innerHTML = `<span class="badge badge-processed">Saved</span>`;
                document.getElementById(`opCount-${op}`).textContent = `${formatNumber(match.summaryCount)} matched`;
            }
        });
    } catch {
        // Non-fatal: cards remain in Idle state
    }
}

function setExecStatus(state, message, meta = "") {
    const el = document.getElementById("execStatusText");
    const metaEl = document.getElementById("execMetaRight");
    let badgeHtml = `<span class="badge badge-neutral">Ready</span>`;
    if (state === "running") {
        badgeHtml = `<span class="badge badge-info badge-no-dot"><span class="spinner spinner-sm"></span> Running</span>`;
    } else if (state === "success") {
        badgeHtml = `<span class="badge badge-success">Completed</span>`;
    } else if (state === "error") {
        badgeHtml = `<span class="badge badge-failed">Failed</span>`;
    }
    el.innerHTML = `${badgeHtml}<span>${escapeHtml(message)}</span>`;
    metaEl.textContent = meta;
}

function getSelectedId() {
    const id = document.getElementById("importSelect").value;
    if (!id) {
        const msg = "Please select or import a CSV dataset first.";
        showAlert("processingAlert", msg, "warning");
        showToast(msg, "warning", "No Dataset Selected");
        return null;
    }
    setActiveImportId(id);
    return id;
}

async function runOperation(op) {
    const id = getSelectedId();
    if (!id) return;

    clearAlert("processingAlert");
    const card = document.getElementById(`opCard-${op}`);
    const statusEl = document.getElementById(`opStatus-${op}`);
    const countEl = document.getElementById(`opCount-${op}`);
    const runBtn = card ? card.querySelector(".run-op-btn") : null;
    const originalBtnLabel = runBtn ? runBtn.textContent : `Run ${op}`;

    document.querySelectorAll(".op-card").forEach(c => c.classList.toggle("selected", c.dataset.op === op));
    if (statusEl) statusEl.innerHTML = `<span class="badge badge-info badge-no-dot"><span class="spinner spinner-sm"></span> Running</span>`;
    if (runBtn) {
        runBtn.disabled = true;
        runBtn.innerHTML = `<span class="spinner spinner-sm spinner-light"></span> Processing...`;
    }

    setExecStatus("running", `Executing ${op} on Import #${id}...`);
    const outputSection = document.getElementById("outputSection");
    outputSection.classList.remove("hidden");
    showLoading("outputTableContainer", `Running ${op}...`);
    document.getElementById("outputJsonViewer").textContent = "Processing...";

    const startedAt = performance.now();
    try {
        const res = await apiFetch(`/process/${id}?operation=${encodeURIComponent(op)}`, {
            method: "POST"
        });
        const elapsed = `${Math.round(performance.now() - startedAt)} ms`;

        if (statusEl) statusEl.innerHTML = `<span class="badge badge-success">Success</span>`;
        if (countEl) countEl.textContent = `${formatNumber(res.matchedCount)} / ${formatNumber(res.totalProcessed)} matched`;

        setExecStatus("success", `${res.operationLabel} completed on '${res.filename}'`, `Duration: ${elapsed}`);
        renderOperationOutput(res);
        showToast(`${op} finished (${res.matchedCount}/${res.totalProcessed} matched).`, "success", "Operation Completed");
        outputSection.scrollIntoView({ behavior: "smooth", block: "nearest" });
    } catch (err) {
        if (statusEl) statusEl.innerHTML = `<span class="badge badge-failed">Failed</span>`;
        setExecStatus("error", `${op} failed: ${err.message}`);
        showAlert("processingAlert", err.message, "error");
        showToast(err.message, "error", "Operation Failed");
        document.getElementById("outputTableContainer").innerHTML = "";
        document.getElementById("outputJsonViewer").textContent = "";
    } finally {
        if (runBtn) {
            runBtn.disabled = false;
            runBtn.textContent = originalBtnLabel;
        }
    }
}

function renderOperationOutput(res) {
    document.getElementById("outputTitle").textContent = `${res.operationLabel} — ${res.filename}`;
    document.getElementById("outputDesc").textContent = res.description;
    document.getElementById("outputCountBadge").textContent = `${formatNumber(res.matchedCount)} / ${formatNumber(res.totalProcessed)} matched`;

    lastRawJson = res.rawJson || "[]";
    try {
        document.getElementById("outputJsonViewer").textContent = JSON.stringify(JSON.parse(lastRawJson), null, 2);
    } catch {
        document.getElementById("outputJsonViewer").textContent = lastRawJson;
    }

    const items = res.items || [];
    if (!items.length) {
        showEmptyState("outputTableContainer", "No rows returned", "This operation produced zero output rows for the selected dataset.");
        return;
    }

    let headersHtml = "";
    let bodyHtml = "";

    if (res.operation === "ROW_ECHO") {
        headersHtml = `<th>Line #</th><th>Original Row</th><th>JSON Object</th>`;
        bodyHtml = items.map(it => `
            <tr>
                <td class="num-cell">${it.rowNumber}</td>
                <td>${it.originalRow ? escapeHtml(it.originalRow) : '<span class="empty-cell">(empty)</span>'}</td>
                <td><code style="font-size:11.5px;">${escapeHtml(it.jsonObject)}</code></td>
            </tr>
        `).join("");
    } else if (res.operation === "COLUMN_COUNTER") {
        headersHtml = `<th>Line #</th><th>Original Row</th><th>Columns</th><th>Note</th>`;
        bodyHtml = items.map(it => `
            <tr>
                <td class="num-cell">${it.rowNumber}</td>
                <td>${it.originalRow ? escapeHtml(it.originalRow) : '<span class="empty-cell">(empty)</span>'}</td>
                <td class="num-cell"><strong>${it.columnCount}</strong></td>
                <td style="font-size:12px; color:var(--text-secondary);">${escapeHtml(it.note)}</td>
            </tr>
        `).join("");
    } else if (res.operation === "NAME_EXTRACTOR") {
        headersHtml = `<th>Line #</th><th>Extracted Name</th><th>JSON Object</th>`;
        bodyHtml = items.map(it => `
            <tr>
                <td class="num-cell">${it.rowNumber}</td>
                <td>${it.found ? `<strong>${escapeHtml(it.extractedName)}</strong>` : `<span class="empty-cell">${escapeHtml(it.extractedName)}</span>`}</td>
                <td><code style="font-size:11.5px;">${escapeHtml(it.jsonObject)}</code></td>
            </tr>
        `).join("");
    } else if (res.operation === "ACTIVE_FILTER") {
        headersHtml = `<th>Line #</th><th>Original Row</th><th>Status Value</th><th>Match</th>`;
        bodyHtml = items.map(it => `
            <tr>
                <td class="num-cell">${it.rowNumber}</td>
                <td>${it.originalRow ? escapeHtml(it.originalRow) : '<span class="empty-cell">(empty)</span>'}</td>
                <td>${escapeHtml(it.rawStatus)}</td>
                <td>${it.isActive ? statusBadge("ACTIVE") : statusBadge("INACTIVE")}</td>
            </tr>
        `).join("");
    } else {
        headersHtml = `<th>Line #</th><th>Summary (ID:NAME)</th><th>JSON Object</th>`;
        bodyHtml = items.map(it => `
            <tr>
                <td class="num-cell">${it.rowNumber}</td>
                <td>${it.found ? `<strong>${escapeHtml(it.summary)}</strong>` : `<span class="empty-cell">${escapeHtml(it.summary)}</span>`}</td>
                <td><code style="font-size:11.5px;">${escapeHtml(it.jsonObject)}</code></td>
            </tr>
        `).join("");
    }

    document.getElementById("outputTableContainer").innerHTML = `
        <div class="table-wrap" style="max-height:360px; overflow:auto;">
            <table class="data-table">
                <thead><tr>${headersHtml}</tr></thead>
                <tbody>${bodyHtml}</tbody>
            </table>
        </div>
    `;
}

async function runReport(type) {
    const id = getSelectedId();
    if (!id) return;

    clearAlert("processingAlert");
    const label = type === "duplicates" ? "Duplicate Detection" : "Data Validation";
    setExecStatus("running", `Running ${label} on Import #${id}...`);

    const outputSection = document.getElementById("outputSection");
    outputSection.classList.remove("hidden");
    showLoading("outputTableContainer", `Running ${label.toLowerCase()}...`);

    try {
        const res = await apiFetch(`/${type}/${id}`);
        document.getElementById("outputTitle").textContent = `${label} Report — ${res.filename}`;
        document.getElementById("outputDesc").textContent =
            `Valid: ${res.validCount} · Invalid: ${res.invalidCount} · Empty: ${res.emptyCount} · Duplicates: ${res.duplicateCount}`;
        document.getElementById("outputCountBadge").textContent = `${formatNumber(res.issues.length)} flagged row(s)`;

        lastRawJson = JSON.stringify(res, null, 2);
        document.getElementById("outputJsonViewer").textContent = lastRawJson;

        if (!res.issues.length) {
            showEmptyState("outputTableContainer", "No issues detected", "All rows in this dataset passed the check cleanly.");
        } else {
            document.getElementById("outputTableContainer").innerHTML = `
                <div class="table-wrap" style="max-height:360px; overflow:auto;">
                    <table class="data-table">
                        <thead><tr><th>Line #</th><th>Status</th><th>Message</th><th>Raw Row</th></tr></thead>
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
        setExecStatus("success", `${label} completed on '${res.filename}'`, `${res.issues.length} flagged`);
        outputSection.scrollIntoView({ behavior: "smooth", block: "nearest" });
    } catch (err) {
        setExecStatus("error", `${label} failed: ${err.message}`);
        showAlert("processingAlert", err.message, "error");
        showToast(err.message, "error", `${label} Failed`);
    }
}
