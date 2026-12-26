/* ============================================================================
   Dashboard Page Controller (index.html)
   Fetches live metrics, interactive SVG charts, sample datasets, and imports.
   ============================================================================ */

document.addEventListener("DOMContentLoaded", () => {
    const refreshBtn = document.getElementById("refreshDashboardBtn");
    if (refreshBtn) {
        refreshBtn.addEventListener("click", () => {
            updateBackendStatus();
            loadDashboard();
            loadQuickSamples();
        });
    }
    loadDashboard();
    loadQuickSamples();
});

async function loadDashboard() {
    clearAlert("dashboardAlert");
    try {
        const stats = await apiFetch("/dashboard/stats");

        document.getElementById("kpiImports").textContent = formatNumber(stats.totalImports);
        document.getElementById("kpiRows").textContent = formatNumber(stats.totalRows);
        document.getElementById("kpiValid").textContent = formatNumber(stats.totalValid);
        document.getElementById("kpiInvalid").textContent = formatNumber(stats.totalInvalid);
        document.getElementById("kpiDuplicates").textContent = formatNumber(stats.totalDuplicates);
        document.getElementById("kpiOperations").textContent = formatNumber(stats.totalOperationsRun);

        const validPct = stats.totalRows > 0
            ? `${Math.round((stats.totalValid / stats.totalRows) * 100)}% of total rows`
            : "Passed validation";
        document.getElementById("kpiValidSub").textContent = validPct;

        renderDistributionChart(stats);
        renderActivityChart(stats.recentImports || []);
        renderRecentImports(stats.recentImports || []);
    } catch (err) {
        showAlert("dashboardAlert", `Unable to load dashboard metrics: ${err.message}`, "error");

        document.getElementById("kpiImports").textContent = "—";
        document.getElementById("kpiRows").textContent = "—";
        document.getElementById("kpiValid").textContent = "—";
        document.getElementById("kpiInvalid").textContent = "—";
        document.getElementById("kpiDuplicates").textContent = "—";
        document.getElementById("kpiOperations").textContent = "—";

        showEmptyState(
            "distributionChartContainer",
            "Analytics unavailable",
            "Connect to the Spring Boot backend on http://localhost:8080 to view live record distribution."
        );
        showEmptyState(
            "activityChartContainer",
            "Import activity unavailable",
            "Recent import metrics will appear here once the backend API is reachable."
        );
        document.getElementById("activeRatioBar").classList.add("hidden");

        showEmptyState(
            "recentImportsContainer",
            "Could not load data from MySQL",
            "Ensure the Spring Boot backend is running on port 8080 and MySQL 8.4 is accessible."
        );
    }
}

/**
 * Interactive SVG Donut Chart displaying Valid, Invalid, and Duplicate distribution.
 */
function renderDistributionChart(stats) {
    const container = document.getElementById("distributionChartContainer");
    const valid = Number(stats.totalValid) || 0;
    const invalid = Number(stats.totalInvalid) || 0;
    const duplicates = Number(stats.totalDuplicates) || 0;
    const total = valid + invalid + duplicates;

    // Active / Inactive summary bar
    const active = Number(stats.totalActive) || 0;
    const inactive = Number(stats.totalInactive) || 0;
    const activeTotal = active + inactive;
    const ratioBar = document.getElementById("activeRatioBar");

    if (activeTotal > 0) {
        ratioBar.classList.remove("hidden");
        document.getElementById("activeCountLabel").textContent = formatNumber(active);
        document.getElementById("inactiveCountLabel").textContent = formatNumber(inactive);
        document.getElementById("activeRatioFill").style.width = `${(active / activeTotal) * 100}%`;
        document.getElementById("inactiveRatioFill").style.width = `${(inactive / activeTotal) * 100}%`;
    } else {
        ratioBar.classList.add("hidden");
    }

    if (total === 0) {
        showEmptyState(
            "distributionChartContainer",
            "No records analyzed yet",
            "Upload a CSV file or load a sample dataset to visualize record quality distribution."
        );
        return;
    }

    const segments = [
        { label: "Valid", value: valid, color: "#16a34a" },
        { label: "Invalid", value: invalid, color: "#dc2626" },
        { label: "Duplicate", value: duplicates, color: "#d97706" }
    ];

    const size = 180;
    const radius = 68;
    const strokeWidth = 22;
    const circumference = 2 * Math.PI * radius;
    let offset = 0;

    const svgCircles = segments.map(seg => {
        if (seg.value <= 0) return "";
        const fraction = seg.value / total;
        const dash = fraction * circumference;
        const gap = circumference - dash;
        const pct = Math.round(fraction * 1000) / 10;
        const currentOffset = offset;
        offset += dash;
        return `<circle class="donut-segment"
            cx="${size / 2}" cy="${size / 2}" r="${radius}"
            fill="transparent"
            stroke="${seg.color}"
            stroke-width="${strokeWidth}"
            stroke-dasharray="${dash.toFixed(2)} ${gap.toFixed(2)}"
            stroke-dashoffset="${(-currentOffset).toFixed(2)}"
            data-label="${escapeHtml(seg.label)}"
            data-value="${seg.value}"
            data-pct="${pct}"
            tabindex="0"
            role="img"
            aria-label="${escapeHtml(seg.label)}: ${seg.value} records (${pct}%)"
        />`;
    }).join("");

    const legendHtml = segments.map(seg => {
        const pct = Math.round((seg.value / total) * 1000) / 10;
        return `
            <div class="legend-item">
                <span class="legend-label">
                    <span class="legend-swatch" style="background:${seg.color}"></span>
                    ${escapeHtml(seg.label)}
                </span>
                <span>
                    <span class="legend-val">${formatNumber(seg.value)}</span>
                    <span class="legend-pct">${pct}%</span>
                </span>
            </div>
        `;
    }).join("");

    container.innerHTML = `
        <div class="donut-layout">
            <div class="donut-svg-wrap">
                <svg class="donut-svg" viewBox="0 0 ${size} ${size}" role="img" aria-label="Record quality distribution donut chart">
                    <circle cx="${size / 2}" cy="${size / 2}" r="${radius}" fill="transparent" stroke="#f1f5f9" stroke-width="${strokeWidth}"/>
                    ${svgCircles}
                </svg>
                <div class="donut-center">
                    <div class="donut-center-value">${formatNumber(stats.totalRows)}</div>
                    <div class="donut-center-label">Total Rows</div>
                </div>
            </div>
            <div class="chart-legend">${legendHtml}</div>
        </div>
    `;

    container.querySelectorAll(".donut-segment").forEach(el => {
        el.addEventListener("mousemove", (evt) => {
            showChartTooltip(evt, `
                <strong>${escapeHtml(el.dataset.label)} Records</strong><br>
                ${formatNumber(el.dataset.value)} rows (${el.dataset.pct}%)
            `);
        });
        el.addEventListener("mouseleave", hideChartTooltip);
    });
}

/**
 * Interactive SVG Grouped Bar Chart displaying recent imports' record counts.
 */
function renderActivityChart(imports) {
    const container = document.getElementById("activityChartContainer");
    if (!imports || !imports.length) {
        showEmptyState(
            "activityChartContainer",
            "No import activity yet",
            "Your most recent CSV imports will be charted here automatically."
        );
        return;
    }

    // Oldest -> newest left to right for natural timeline reading
    const ordered = [...imports].reverse().slice(-6);
    const maxVal = Math.max(
        1,
        ...ordered.map(imp => Math.max(imp.validCount || 0, imp.invalidCount || 0, imp.duplicateCount || 0))
    );
    const yTicks = 4;
    const niceMax = Math.ceil(maxVal / yTicks) * yTicks;

    const width = 620;
    const height = 225;
    const padLeft = 40;
    const padRight = 16;
    const padTop = 14;
    const padBottom = 42;
    const plotW = width - padLeft - padRight;
    const plotH = height - padTop - padBottom;

    // Horizontal gridlines & Y labels
    let gridHtml = "";
    for (let i = 0; i <= yTicks; i++) {
        const val = Math.round((niceMax / yTicks) * i);
        const y = padTop + plotH - (i / yTicks) * plotH;
        gridHtml += `
            <line x1="${padLeft}" y1="${y}" x2="${width - padRight}" y2="${y}" stroke="#e2e8f0" stroke-width="1" stroke-dasharray="${i === 0 ? "" : "3 3"}"/>
            <text x="${padLeft - 8}" y="${y + 4}" text-anchor="end" font-size="11" fill="#64748b">${val}</text>
        `;
    }

    const groupW = plotW / ordered.length;
    const innerPad = Math.max(8, groupW * 0.22);
    const barGap = 3;
    const barW = Math.min(20, Math.max(6, (groupW - innerPad * 2 - barGap * 2) / 3));

    const barsHtml = ordered.map((imp, idx) => {
        const groupCenter = padLeft + groupW * idx + groupW / 2;
        const totalBarsW = barW * 3 + barGap * 2;
        const startX = groupCenter - totalBarsW / 2;

        const series = [
            { label: "Valid", value: imp.validCount || 0, color: "#16a34a" },
            { label: "Invalid", value: imp.invalidCount || 0, color: "#dc2626" },
            { label: "Duplicate", value: imp.duplicateCount || 0, color: "#d97706" }
        ];

        const rects = series.map((s, sIdx) => {
            const barH = s.value > 0 ? Math.max(3, (s.value / niceMax) * plotH) : 0;
            const x = startX + sIdx * (barW + barGap);
            const y = padTop + plotH - barH;
            return `<rect class="bar-group-rect"
                x="${x.toFixed(1)}" y="${y.toFixed(1)}"
                width="${barW.toFixed(1)}" height="${barH.toFixed(1)}"
                rx="3" ry="3"
                fill="${s.color}"
                data-id="${imp.importId}"
                data-file="${escapeHtml(imp.originalFilename)}"
                data-series="${s.label}"
                data-val="${s.value}"
                data-total="${imp.totalRows}"
            />`;
        }).join("");

        const shortName = imp.originalFilename.length > 13
            ? imp.originalFilename.slice(0, 11) + "…"
            : imp.originalFilename;

        return `
            <g>
                ${rects}
                <text x="${groupCenter}" y="${height - 20}" text-anchor="middle" font-size="11" font-weight="500" fill="#0f172a">${escapeHtml(shortName)}</text>
                <text x="${groupCenter}" y="${height - 6}" text-anchor="middle" font-size="10" fill="#64748b">#${imp.importId}</text>
            </g>
        `;
    }).join("");

    container.innerHTML = `
        <svg class="bar-chart-svg" viewBox="0 0 ${width} ${height}" preserveAspectRatio="xMidYMid meet" role="img" aria-label="Import activity grouped bar chart">
            ${gridHtml}
            ${barsHtml}
        </svg>
    `;

    container.querySelectorAll(".bar-group-rect").forEach(rect => {
        rect.addEventListener("mousemove", (evt) => {
            showChartTooltip(evt, `
                <strong>#${rect.dataset.id} · ${escapeHtml(rect.dataset.file)}</strong><br>
                ${escapeHtml(rect.dataset.series)}: ${formatNumber(rect.dataset.val)} / ${formatNumber(rect.dataset.total)} rows<br>
                <span style="color:#93c5fd">Click to view results</span>
            `);
        });
        rect.addEventListener("mouseleave", hideChartTooltip);
        rect.addEventListener("click", () => {
            window.location.href = `pages/results.html?id=${rect.dataset.id}`;
        });
    });
}

async function loadQuickSamples() {
    const container = document.getElementById("quickSamples");
    try {
        const samples = await apiFetch("/samples");
        container.innerHTML = samples.map(s => `
            <div class="quick-sample-row">
                <div style="min-width:0;">
                    <div style="display:flex; align-items:center; gap:8px; flex-wrap:wrap;">
                        <span class="sample-filename">${escapeHtml(s.filename)}</span>
                        <strong style="font-size:13px; color:var(--text-primary);">${escapeHtml(s.title)}</strong>
                    </div>
                    <div style="font-size:12px; color:var(--text-muted); margin-top:3px;">${escapeHtml(s.description || "Built-in CSV sample dataset")}</div>
                </div>
                <button type="button" class="btn btn-primary btn-sm" onclick="quickLoadSample('${escapeHtml(s.filename)}', this)">
                    Load &amp; Process
                </button>
            </div>
        `).join("");
    } catch (err) {
        container.innerHTML = `<p class="text-danger" style="font-size:12.5px;">Failed to load sample list: ${escapeHtml(err.message)}</p>`;
    }
}

async function quickLoadSample(filename, btn) {
    const originalText = btn.textContent;
    btn.disabled = true;
    btn.innerHTML = `<span class="spinner spinner-sm spinner-light"></span> Loading...`;
    clearAlert("dashboardAlert");
    try {
        const res = await apiFetch(`/samples/${encodeURIComponent(filename)}`, { method: "POST" });
        setActiveImportId(res.importInfo.importId);
        showToast(`Loaded '${filename}' into MySQL.`, "success", "Sample Imported");
        window.location.href = `pages/processing.html?id=${res.importInfo.importId}`;
    } catch (err) {
        showAlert("dashboardAlert", err.message, "error");
        showToast(err.message, "error", "Import Failed");
        btn.disabled = false;
        btn.textContent = originalText;
    }
}

function renderRecentImports(imports) {
    const container = document.getElementById("recentImportsContainer");
    if (!imports.length) {
        showEmptyState(
            "recentImportsContainer",
            "No CSV imports yet",
            "Click a sample dataset below or upload your own CSV file to populate the dashboard.",
            `<a href="pages/upload.html" class="btn btn-primary btn-sm">Upload First CSV</a>`
        );
        return;
    }

    const rowsHtml = imports.map(imp => `
        <tr>
            <td class="num-cell" style="color:var(--text-muted);">#${imp.importId}</td>
            <td><strong>${escapeHtml(imp.originalFilename)}</strong></td>
            <td class="num-cell">${formatNumber(imp.totalRows)}</td>
            <td class="num-cell">${formatNumber(imp.totalColumns)}</td>
            <td class="num-cell text-success">${formatNumber(imp.validCount)}</td>
            <td class="num-cell ${imp.invalidCount > 0 ? "text-danger" : ""}">${formatNumber(imp.invalidCount)}</td>
            <td class="num-cell ${imp.duplicateCount > 0 ? "text-warning" : ""}">${formatNumber(imp.duplicateCount)}</td>
            <td>${statusBadge(imp.processingStatus)}</td>
            <td style="white-space:nowrap; font-size:12px; color:var(--text-muted);">${escapeHtml(formatDate(imp.uploadDate))}</td>
            <td>
                <div class="row-actions">
                    <a href="pages/processing.html?id=${imp.importId}" class="btn btn-primary btn-sm">Process</a>
                    <a href="pages/results.html?id=${imp.importId}" class="btn btn-secondary btn-sm">View</a>
                </div>
            </td>
        </tr>
    `).join("");

    container.innerHTML = `
        <div class="table-wrap">
            <table class="data-table">
                <thead>
                    <tr>
                        <th>ID</th>
                        <th>Filename</th>
                        <th>Rows</th>
                        <th>Cols</th>
                        <th>Valid</th>
                        <th>Invalid</th>
                        <th>Duplicates</th>
                        <th>Status</th>
                        <th>Uploaded</th>
                        <th>Actions</th>
                    </tr>
                </thead>
                <tbody>${rowsHtml}</tbody>
            </table>
        </div>
    `;
}
