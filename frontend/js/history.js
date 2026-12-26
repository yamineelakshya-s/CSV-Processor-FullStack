/* ============================================================================
   Import History Page Controller (pages/history.html)
   Lists all MySQL imports with search, filter, details modal, and delete modal.
   ============================================================================ */

let allImports = [];
let pendingDeleteId = null;

document.addEventListener("DOMContentLoaded", () => {
    loadHistory();

    document.getElementById("refreshHistoryBtn").addEventListener("click", () => {
        updateBackendStatus();
        loadHistory();
    });

    document.getElementById("historySearchInput").addEventListener("input", applyHistoryFilters);
    document.getElementById("historyStatusFilter").addEventListener("change", applyHistoryFilters);
    document.getElementById("historyResetFilterBtn").addEventListener("click", () => {
        document.getElementById("historySearchInput").value = "";
        document.getElementById("historyStatusFilter").value = "ALL";
        applyHistoryFilters();
    });

    // Details modal handlers
    document.getElementById("closeDetailsModalBtn").addEventListener("click", closeDetailsModal);
    document.getElementById("detailsModal").addEventListener("click", (e) => {
        if (e.target.id === "detailsModal") closeDetailsModal();
    });

    // Delete modal handlers
    document.getElementById("cancelDeleteBtn").addEventListener("click", closeDeleteModal);
    document.getElementById("closeDeleteModalBtn").addEventListener("click", closeDeleteModal);
    document.getElementById("deleteModal").addEventListener("click", (e) => {
        if (e.target.id === "deleteModal") closeDeleteModal();
    });
    document.getElementById("confirmDeleteBtn").addEventListener("click", confirmDelete);

    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape") {
            closeDetailsModal();
            closeDeleteModal();
        }
    });
});

async function loadHistory() {
    clearAlert("historyAlert");
    showLoading("historyTableContainer", "Loading import history from MySQL...");
    try {
        const imports = await apiFetch("/imports");
        allImports = imports || [];
        updateSummaryKpis(allImports);
        applyHistoryFilters();
    } catch (err) {
        showAlert("historyAlert", err.message, "error");
        document.getElementById("histTotalImports").textContent = "—";
        document.getElementById("histTotalRows").textContent = "—";
        document.getElementById("histTotalValid").textContent = "—";
        document.getElementById("histTotalInvalid").textContent = "—";
        showEmptyState(
            "historyTableContainer",
            "Could not load import history",
            "Ensure the Spring Boot backend is running on http://localhost:8080 and MySQL is reachable."
        );
    }
}

function updateSummaryKpis(imports) {
    let totalRows = 0;
    let totalValid = 0;
    let totalInvalid = 0;
    imports.forEach(imp => {
        totalRows += imp.totalRows || 0;
        totalValid += imp.validCount || 0;
        totalInvalid += imp.invalidCount || 0;
    });
    document.getElementById("histTotalImports").textContent = formatNumber(imports.length);
    document.getElementById("histTotalRows").textContent = formatNumber(totalRows);
    document.getElementById("histTotalValid").textContent = formatNumber(totalValid);
    document.getElementById("histTotalInvalid").textContent = formatNumber(totalInvalid);
}

function applyHistoryFilters() {
    const query = document.getElementById("historySearchInput").value.trim().toLowerCase();
    const status = document.getElementById("historyStatusFilter").value;

    const filtered = allImports.filter(imp => {
        const matchQuery = !query
            || String(imp.importId).includes(query)
            || String(imp.originalFilename || "").toLowerCase().includes(query);
        const matchStatus = status === "ALL"
            || String(imp.processingStatus || "").toUpperCase() === status;
        return matchQuery && matchStatus;
    });

    document.getElementById("historyCountMeta").textContent =
        allImports.length
            ? `Showing ${formatNumber(filtered.length)} of ${formatNumber(allImports.length)} import(s)`
            : "Inspect dataset details, launch processing, export CSV, or manage existing imports.";

    renderHistoryTable(filtered);
}

function renderHistoryTable(imports) {
    const container = document.getElementById("historyTableContainer");
    if (!allImports.length) {
        showEmptyState(
            "historyTableContainer",
            "No imports found",
            "Upload a CSV file or load a sample dataset to start building your history.",
            `<a href="upload.html" class="btn btn-primary btn-sm">Upload First CSV</a>`
        );
        return;
    }

    if (!imports.length) {
        showEmptyState(
            "historyTableContainer",
            "No matching imports",
            "Try clearing your search or selecting a different processing status."
        );
        return;
    }

    const rowsHtml = imports.map(imp => `
        <tr>
            <td class="num-cell" style="color:var(--text-muted);">#${imp.importId}</td>
            <td><strong>${escapeHtml(imp.originalFilename)}</strong></td>
            <td style="white-space:nowrap; font-size:12px; color:var(--text-muted);">${escapeHtml(formatDate(imp.uploadDate))}</td>
            <td class="num-cell">${formatNumber(imp.totalRows)}</td>
            <td class="num-cell text-success">${formatNumber(imp.validCount)}</td>
            <td class="num-cell ${imp.invalidCount > 0 ? "text-danger" : ""}">${formatNumber(imp.invalidCount)}</td>
            <td class="num-cell ${imp.duplicateCount > 0 ? "text-warning" : ""}">${formatNumber(imp.duplicateCount)}</td>
            <td>${statusBadge(imp.processingStatus)}</td>
            <td>
                <div class="row-actions">
                    <button type="button" class="btn btn-secondary btn-sm" onclick="openDetailsModal(${imp.importId})">View Details</button>
                    <a href="processing.html?id=${imp.importId}" class="btn btn-primary btn-sm">Process</a>
                    <button type="button" class="btn btn-secondary btn-sm" onclick="downloadFileUrl('/export/${imp.importId}')">CSV</button>
                    <button type="button" class="btn btn-danger-outline btn-sm" onclick="openDeleteModal(${imp.importId})">Delete</button>
                </div>
            </td>
        </tr>
    `).join("");

    container.innerHTML = `
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>Import ID</th>
                        <th>Filename</th>
                        <th>Upload Date</th>
                        <th>Total</th>
                        <th>Valid</th>
                        <th>Invalid</th>
                        <th>Dupes</th>
                        <th>Status</th>
                        <th>Actions</th>
                    </tr>
                </thead>
                <tbody>${rowsHtml}</tbody>
            </table>
        </div>
    `;
}

async function openDetailsModal(id) {
    const modal = document.getElementById("detailsModal");
    const body = document.getElementById("detailsModalBody");
    document.getElementById("detailsModalTitle").textContent = `Import #${id}`;
    document.getElementById("detailsModalSubtitle").textContent = "Loading metadata from MySQL...";
    document.getElementById("detailsProcessLink").href = `processing.html?id=${id}`;
    document.getElementById("detailsResultsLink").href = `results.html?id=${id}`;
    body.innerHTML = `<div class="loading-state"><span class="spinner"></span><span>Fetching import details...</span></div>`;
    modal.classList.remove("hidden");

    try {
        const [imp, ops] = await Promise.all([
            apiFetch(`/imports/${id}`),
            apiFetch(`/results/${id}`)
        ]);
        document.getElementById("detailsModalTitle").textContent = `${imp.originalFilename}`;
        document.getElementById("detailsModalSubtitle").textContent =
            `Import #${imp.importId} · Uploaded ${formatDate(imp.uploadDate)}`;

        const headers = (imp.headers || []).map(h =>
            `<span class="header-chip">${escapeHtml(h || "(blank)")}</span>`
        ).join("");

        const opsHtml = (ops && ops.length)
            ? `<div class="table-wrap mt-1" style="max-height:190px; overflow:auto;">
                <table class="data-table">
                    <thead><tr><th>ID</th><th>Operation</th><th>Matched</th><th>Executed</th></tr></thead>
                    <tbody>
                        ${ops.map(op => `
                            <tr>
                                <td class="num-cell">#${op.resultId}</td>
                                <td><span class="badge badge-info badge-no-dot">${escapeHtml(op.operationType)}</span></td>
                                <td class="num-cell">${formatNumber(op.summaryCount)}</td>
                                <td style="font-size:12px; color:var(--text-muted); white-space:nowrap;">${escapeHtml(formatDate(op.createdAt))}</td>
                            </tr>
                        `).join("")}
                    </tbody>
                </table>
               </div>`
            : `<p class="text-muted mt-1" style="font-size:12.5px;">No processing operations have been executed on this dataset yet.</p>`;

        body.innerHTML = `
            <div style="display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-bottom:10px;">
                ${statusBadge(imp.processingStatus)}
                <span class="text-muted" style="font-size:12px;">Stored as <code>${escapeHtml(imp.storedFilename || "—")}</code></span>
            </div>
            <div class="detail-grid">
                <div class="detail-stat"><div class="detail-stat-label">Total Rows</div><div class="detail-stat-value">${formatNumber(imp.totalRows)}</div></div>
                <div class="detail-stat"><div class="detail-stat-label">Columns</div><div class="detail-stat-value">${formatNumber(imp.totalColumns)}</div></div>
                <div class="detail-stat"><div class="detail-stat-label">Valid</div><div class="detail-stat-value text-success">${formatNumber(imp.validCount)}</div></div>
                <div class="detail-stat"><div class="detail-stat-label">Invalid</div><div class="detail-stat-value text-danger">${formatNumber(imp.invalidCount)}</div></div>
                <div class="detail-stat"><div class="detail-stat-label">Duplicates</div><div class="detail-stat-value text-warning">${formatNumber(imp.duplicateCount)}</div></div>
                <div class="detail-stat"><div class="detail-stat-label">Active / Inactive</div><div class="detail-stat-value">${formatNumber(imp.activeCount)} / ${formatNumber(imp.inactiveCount)}</div></div>
            </div>
            <div class="mt-2">
                <div class="section-label">Detected CSV Headers</div>
                <div class="header-chip-list">${headers || '<span class="empty-cell">No headers recorded</span>'}</div>
            </div>
            <div class="mt-2">
                <div class="section-label">Saved Processing Operations (${ops ? ops.length : 0})</div>
                ${opsHtml}
            </div>
        `;
    } catch (err) {
        body.innerHTML = `<div class="alert alert-error"><div class="alert-body">${escapeHtml(err.message)}</div></div>`;
    }
}

function closeDetailsModal() {
    document.getElementById("detailsModal").classList.add("hidden");
}

function openDeleteModal(id) {
    const imp = allImports.find(item => String(item.importId) === String(id));
    const filename = imp ? imp.originalFilename : `Import #${id}`;
    pendingDeleteId = id;
    document.getElementById("deleteModalText").textContent =
        `Delete Import #${id} (${filename})? This permanently removes all associated rows and saved processing results from MySQL.`;
    document.getElementById("deleteModal").classList.remove("hidden");
}

function closeDeleteModal() {
    pendingDeleteId = null;
    document.getElementById("deleteModal").classList.add("hidden");
}

async function confirmDelete() {
    if (!pendingDeleteId) return;
    const id = pendingDeleteId;
    const btn = document.getElementById("confirmDeleteBtn");
    btn.disabled = true;
    btn.innerHTML = `<span class="spinner spinner-sm spinner-light"></span> Deleting...`;

    try {
        const res = await apiFetch(`/imports/${id}`, { method: "DELETE" });
        if (String(getActiveImportId()) === String(id)) {
            sessionStorage.removeItem(ACTIVE_IMPORT_KEY);
        }
        closeDeleteModal();
        showAlert("historyAlert", res.message, "success");
        showToast(res.message, "success", "Import Deleted");
        await loadHistory();
    } catch (err) {
        closeDeleteModal();
        showAlert("historyAlert", err.message, "error");
        showToast(err.message, "error", "Delete Failed");
    } finally {
        btn.disabled = false;
        btn.textContent = "Delete Import";
    }
}
