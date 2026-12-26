/* ============================================================================
   Upload CSV Page Controller (pages/upload.html)
   Drag-and-drop, pre-upload preview, XHR progress, and built-in sample API.
   ============================================================================ */

const MAX_FILE_BYTES = 5 * 1024 * 1024;
let selectedFile = null;

document.addEventListener("DOMContentLoaded", () => {
    setupDropzone();
    loadSampleCards();
});

function setupDropzone() {
    const dropzone = document.getElementById("dropzone");
    const fileInput = document.getElementById("csvFileInput");
    const browseBtn = document.getElementById("browseBtn");
    const uploadBtn = document.getElementById("uploadBtn");
    const clearBtn = document.getElementById("clearFileBtn");

    browseBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        fileInput.click();
    });

    dropzone.addEventListener("click", () => fileInput.click());
    dropzone.addEventListener("keydown", (e) => {
        if (e.key === "Enter" || e.key === " ") {
            e.preventDefault();
            fileInput.click();
        }
    });

    fileInput.addEventListener("change", () => {
        if (fileInput.files && fileInput.files[0]) {
            selectFile(fileInput.files[0]);
        }
    });

    ["dragenter", "dragover"].forEach(evt => {
        dropzone.addEventListener(evt, (e) => {
            e.preventDefault();
            dropzone.classList.add("dragover");
        });
    });

    ["dragleave", "drop"].forEach(evt => {
        dropzone.addEventListener(evt, (e) => {
            e.preventDefault();
            dropzone.classList.remove("dragover");
        });
    });

    dropzone.addEventListener("drop", (e) => {
        if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0]) {
            selectFile(e.dataTransfer.files[0]);
        }
    });

    clearBtn.addEventListener("click", clearSelection);
    uploadBtn.addEventListener("click", handleUpload);
}

function clearSelection() {
    selectedFile = null;
    document.getElementById("csvFileInput").value = "";
    document.getElementById("selectedFileCard").classList.add("hidden");
    document.getElementById("localPreviewSection").classList.add("hidden");
    document.getElementById("uploadProgressWrap").classList.add("hidden");
    document.getElementById("uploadBtn").disabled = true;
    document.getElementById("uploadHintText").textContent = "Select a .csv file or choose a sample dataset below.";
    clearAlert("uploadAlert");
}

function selectFile(file) {
    clearAlert("uploadAlert");
    if (!file.name.toLowerCase().endsWith(".csv")) {
        const msg = "Invalid file type. Only .csv files are accepted by the backend.";
        showAlert("uploadAlert", msg, "error");
        showToast(msg, "error", "Unsupported File");
        return;
    }
    if (file.size === 0) {
        const msg = "The selected CSV file is empty (0 bytes).";
        showAlert("uploadAlert", msg, "error");
        showToast(msg, "error", "Empty File");
        return;
    }
    if (file.size > MAX_FILE_BYTES) {
        const msg = `File size (${formatBytes(file.size)}) exceeds the 5 MB backend upload limit.`;
        showAlert("uploadAlert", msg, "error");
        showToast(msg, "error", "File Too Large");
        return;
    }

    selectedFile = file;
    document.getElementById("selectedFileCard").classList.remove("hidden");
    document.getElementById("selectedFileName").textContent = file.name;
    document.getElementById("selectedFileMeta").textContent = `${formatBytes(file.size)} · Ready to preview & upload`;
    document.getElementById("uploadBtn").disabled = false;
    document.getElementById("uploadHintText").textContent = "Review the preview below, then click Upload & Analyze CSV.";
    document.getElementById("uploadProgressWrap").classList.add("hidden");

    renderLocalCsvPreview(file);
}

/**
 * Lightweight quote-aware CSV line parser for client-side pre-upload preview.
 */
function parseCsvLine(line) {
    const fields = [];
    let current = "";
    let inQuotes = false;

    for (let i = 0; i < line.length; i++) {
        const ch = line[i];
        if (inQuotes) {
            if (ch === '"') {
                if (i + 1 < line.length && line[i + 1] === '"') {
                    current += '"';
                    i++;
                } else {
                    inQuotes = false;
                }
            } else {
                current += ch;
            }
        } else if (ch === '"') {
            inQuotes = true;
        } else if (ch === ",") {
            fields.push(current);
            current = "";
        } else {
            current += ch;
        }
    }
    fields.push(current);
    return fields;
}

function renderLocalCsvPreview(file) {
    const section = document.getElementById("localPreviewSection");
    const container = document.getElementById("localPreviewTableContainer");
    const meta = document.getElementById("localPreviewMeta");

    const reader = new FileReader();
    reader.onload = (e) => {
        const text = String(e.target.result || "").replace(/^\uFEFF/, "");
        const allLines = text.split(/\r?\n/);
        // Drop single trailing newline artifact
        if (allLines.length && allLines[allLines.length - 1] === "") {
            allLines.pop();
        }
        if (!allLines.length) {
            section.classList.add("hidden");
            return;
        }

        const headers = parseCsvLine(allLines[0]);
        const dataLines = allLines.slice(1);
        const previewLines = dataLines.slice(0, 10);

        document.getElementById("selectedFileMeta").textContent =
            `${formatBytes(file.size)} · ${headers.length} column(s) · ~${formatNumber(dataLines.length)} row(s) detected`;

        meta.textContent = dataLines.length > 10
            ? `Showing first 10 of ${formatNumber(dataLines.length)} row(s) from '${file.name}'`
            : `Showing all ${formatNumber(dataLines.length)} row(s) from '${file.name}'`;

        const thead = headers.map(h => `<th>${escapeHtml(h || "(blank)")}</th>`).join("");
        const tbody = previewLines.map((line, idx) => {
            if (line.trim() === "") {
                return `<tr class="row-invalid"><td class="num-cell">${idx + 2}</td><td colspan="${headers.length}" class="empty-cell">(empty line)</td></tr>`;
            }
            const cols = parseCsvLine(line);
            const tds = headers.map((_, cIdx) => {
                const val = cIdx < cols.length ? cols[cIdx] : "";
                return val === "" ? `<td class="empty-cell">(empty)</td>` : `<td>${escapeHtml(val)}</td>`;
            }).join("");
            return `<tr><td class="num-cell">${idx + 2}</td>${tds}</tr>`;
        }).join("");

        container.innerHTML = `
            <div class="table-wrap" style="max-height:320px; overflow:auto;">
                <table class="data-table">
                    <thead><tr><th>Line #</th>${thead}</tr></thead>
                    <tbody>${tbody || `<tr><td colspan="${headers.length + 1}" class="empty-cell">No data rows after header.</td></tr>`}</tbody>
                </table>
            </div>
        `;
        section.classList.remove("hidden");
    };
    reader.onerror = () => {
        section.classList.add("hidden");
    };
    reader.readAsText(file, "UTF-8");
}

function handleUpload() {
    if (!selectedFile) return;

    const uploadBtn = document.getElementById("uploadBtn");
    const progressWrap = document.getElementById("uploadProgressWrap");
    const progressBar = document.getElementById("uploadProgressBar");
    const progressLabel = document.getElementById("uploadProgressLabel");
    const progressPct = document.getElementById("uploadProgressPct");

    uploadBtn.disabled = true;
    progressWrap.classList.remove("hidden");
    progressBar.classList.remove("success");
    progressBar.style.width = "8%";
    progressPct.textContent = "0%";
    progressLabel.textContent = `Uploading '${selectedFile.name}'...`;
    clearAlert("uploadAlert");

    const formData = new FormData();
    formData.append("file", selectedFile);

    const xhr = new XMLHttpRequest();
    xhr.open("POST", `${API_BASE}/upload`, true);

    xhr.upload.onprogress = (evt) => {
        if (evt.lengthComputable) {
            const pct = Math.min(95, Math.round((evt.loaded / evt.total) * 100));
            progressBar.style.width = `${pct}%`;
            progressPct.textContent = `${pct}%`;
            if (pct >= 95) {
                progressLabel.textContent = "Parsing, validating & storing in MySQL...";
            }
        }
    };

    xhr.onload = () => {
        let payload = null;
        try {
            payload = JSON.parse(xhr.responseText);
        } catch {
            payload = null;
        }

        if (xhr.status >= 200 && xhr.status < 300 && payload) {
            progressBar.style.width = "100%";
            progressBar.classList.add("success");
            progressPct.textContent = "100%";
            progressLabel.textContent = "Upload & MySQL analysis complete";

            setActiveImportId(payload.importInfo.importId);
            showAlert("uploadAlert", payload.message, "success");
            showToast(payload.message, "success", "Upload Complete");
            renderPreview(payload);
            document.getElementById("previewSection").scrollIntoView({ behavior: "smooth" });
        } else {
            const msg = (payload && payload.message) ? payload.message : `Upload failed with HTTP ${xhr.status}`;
            progressWrap.classList.add("hidden");
            showAlert("uploadAlert", msg, "error");
            showToast(msg, "error", "Upload Failed");
        }
        uploadBtn.disabled = false;
    };

    xhr.onerror = () => {
        const msg = "Network error: Could not reach the backend server at " + API_BASE;
        progressWrap.classList.add("hidden");
        showAlert("uploadAlert", msg, "error");
        showToast(msg, "error", "Connection Error");
        uploadBtn.disabled = false;
    };

    xhr.send(formData);
}

async function loadSampleCards() {
    const grid = document.getElementById("sampleCardsGrid");
    try {
        const samples = await apiFetch("/samples");
        grid.innerHTML = samples.map(s => `
            <article class="sample-card">
                <div>
                    <div class="sample-icon-row">
                        <div class="sample-icon-box" aria-hidden="true">
                            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"/>
                                <path d="M14 2v6h6"/>
                                <path d="M8 13h8M8 17h8"/>
                            </svg>
                        </div>
                        <span class="sample-filename">${escapeHtml(s.filename)}</span>
                    </div>
                    <h3 style="font-size:14.5px; margin-bottom:5px;">${escapeHtml(s.title)}</h3>
                    <p style="font-size:12.5px; line-height:1.45;">${escapeHtml(s.description)}</p>
                </div>
                <button type="button" class="btn btn-secondary btn-sm" onclick="importSample('${escapeHtml(s.filename)}', this)">
                    Load Sample Dataset
                </button>
            </article>
        `).join("");
    } catch (err) {
        grid.innerHTML = `<p class="text-danger" style="font-size:13px;">Could not load sample datasets: ${escapeHtml(err.message)}</p>`;
    }
}

async function importSample(filename, btn) {
    const originalText = btn.textContent;
    btn.disabled = true;
    btn.innerHTML = `<span class="spinner spinner-sm"></span> Importing...`;
    clearAlert("uploadAlert");
    try {
        const res = await apiFetch(`/samples/${encodeURIComponent(filename)}`, { method: "POST" });
        setActiveImportId(res.importInfo.importId);
        showAlert("uploadAlert", res.message, "success");
        showToast(res.message, "success", "Sample Imported");
        renderPreview(res);
        document.getElementById("previewSection").scrollIntoView({ behavior: "smooth" });
    } catch (err) {
        showAlert("uploadAlert", err.message, "error");
        showToast(err.message, "error", "Sample Import Failed");
    } finally {
        btn.disabled = false;
        btn.textContent = originalText;
    }
}

function renderPreview(response) {
    const imp = response.importInfo;
    const headers = response.headers || [];
    const records = response.previewRecords || [];

    const section = document.getElementById("previewSection");
    section.classList.remove("hidden");

    document.getElementById("previewTitle").textContent = `MySQL Analysis Preview: ${imp.originalFilename} (#${imp.importId})`;
    document.getElementById("previewMeta").textContent =
        `${formatNumber(imp.totalRows)} data rows · ${formatNumber(imp.totalColumns)} columns · Saved to MySQL`;
    document.getElementById("previewProcessLink").href = `processing.html?id=${imp.importId}`;
    document.getElementById("previewResultsLink").href = `results.html?id=${imp.importId}`;

    document.getElementById("previewStats").innerHTML = `
        <div class="kpi-card"><div class="kpi-label">Total Rows</div><div class="kpi-value">${formatNumber(imp.totalRows)}</div></div>
        <div class="kpi-card kpi-success"><div class="kpi-label">Valid</div><div class="kpi-value">${formatNumber(imp.validCount)}</div></div>
        <div class="kpi-card kpi-danger"><div class="kpi-label">Invalid</div><div class="kpi-value">${formatNumber(imp.invalidCount)}</div></div>
        <div class="kpi-card kpi-warning"><div class="kpi-label">Duplicates</div><div class="kpi-value">${formatNumber(imp.duplicateCount)}</div></div>
        <div class="kpi-card kpi-primary"><div class="kpi-label">Active / Inactive</div><div class="kpi-value">${formatNumber(imp.activeCount)} / ${formatNumber(imp.inactiveCount)}</div></div>
    `;

    const theadCols = headers.map(h => `<th>${escapeHtml(h || "(blank)")}</th>`).join("");
    const tbodyRows = records.map(r => {
        const fields = r.fields || [];
        const rowCls = r.recordStatus === "INVALID" || r.recordStatus === "EMPTY" ? "row-invalid"
            : r.recordStatus === "DUPLICATE" ? "row-duplicate" : "";
        const dataCells = headers.map((_, idx) => {
            const val = idx < fields.length ? fields[idx] : "";
            return val === ""
                ? `<td class="empty-cell">(empty)</td>`
                : `<td>${escapeHtml(val)}</td>`;
        }).join("");
        return `
            <tr class="${rowCls}">
                <td class="num-cell">${r.rowNumber}</td>
                ${dataCells}
                <td>${statusBadge(r.recordStatus)}</td>
                <td style="font-size:12px; color:var(--text-secondary);">${escapeHtml(r.validationMessage || "—")}</td>
            </tr>
        `;
    }).join("");

    document.getElementById("previewTableContainer").innerHTML = `
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>Line #</th>
                        ${theadCols}
                        <th>Status</th>
                        <th>Validation Message</th>
                    </tr>
                </thead>
                <tbody>${tbodyRows}</tbody>
            </table>
        </div>
    `;
}
