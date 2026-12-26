/* ============================================================================
   CSV Processor — Shared Frontend Helpers & Fetch API Client
   Communicates with existing Spring Boot REST APIs via Fetch API.
   ============================================================================ */

const API_BASE = window.location.protocol === "file:"
    ? "http://localhost:8080/api/csv"
    : "/api/csv";

const ACTIVE_IMPORT_KEY = "csv_processor_active_import_id";

/**
 * Wrapper around fetch() that parses JSON and throws readable backend errors.
 */
async function apiFetch(endpoint, options = {}) {
    const response = await fetch(`${API_BASE}${endpoint}`, options);
    const contentType = response.headers.get("content-type") || "";
    const isJson = contentType.includes("application/json");
    const payload = isJson ? await response.json() : await response.text();

    if (!response.ok) {
        const msg = (isJson && payload && payload.message)
            ? payload.message
            : `Request failed with HTTP ${response.status}`;
        throw new Error(msg);
    }
    return payload;
}

/**
 * Safe HTML escaping to prevent XSS when inserting CSV values into the DOM.
 */
function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function getActiveImportId() {
    const params = new URLSearchParams(window.location.search);
    const fromUrl = params.get("id");
    if (fromUrl) {
        sessionStorage.setItem(ACTIVE_IMPORT_KEY, fromUrl);
        return fromUrl;
    }
    return sessionStorage.getItem(ACTIVE_IMPORT_KEY) || "";
}

function setActiveImportId(id) {
    if (id !== null && id !== undefined && id !== "") {
        sessionStorage.setItem(ACTIVE_IMPORT_KEY, String(id));
    }
}

function formatNumber(n) {
    const num = Number(n);
    if (Number.isNaN(num)) return "0";
    return num.toLocaleString("en-IN");
}

function formatBytes(bytes) {
    const size = Number(bytes);
    if (!Number.isFinite(size) || size <= 0) return "0 B";
    if (size < 1024) return `${size} B`;
    if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
    return `${(size / (1024 * 1024)).toFixed(2)} MB`;
}

function formatDate(isoString) {
    if (!isoString) return "—";
    const d = new Date(isoString);
    if (Number.isNaN(d.getTime())) return String(isoString);
    // Backend JDBC URL uses serverTimezone=UTC while MySQL TIMESTAMP returns local IST
    // wall-clock values; format in UTC so the browser does not add +05:30 a second time.
    return d.toLocaleString("en-IN", {
        timeZone: "UTC",
        day: "2-digit",
        month: "short",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit"
    });
}

function statusBadge(status) {
    const s = String(status || "UNKNOWN").toUpperCase();
    const cls = s === "VALID" ? "badge-valid"
        : s === "INVALID" ? "badge-invalid"
        : s === "DUPLICATE" ? "badge-duplicate"
        : s === "EMPTY" ? "badge-empty"
        : s === "ACTIVE" ? "badge-active"
        : s === "INACTIVE" ? "badge-inactive"
        : s === "PROCESSED" ? "badge-processed"
        : s === "UPLOADED" ? "badge-uploaded"
        : s === "COMPLETED" || s === "SUCCESS" ? "badge-success"
        : s === "FAILED" || s === "ERROR" ? "badge-failed"
        : "badge-unknown";
    return `<span class="badge ${cls}">${escapeHtml(s)}</span>`;
}

/* ---------- Inline Icons for Alerts / Toasts ---------- */
function getUiIcon(type) {
    if (type === "success") {
        return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m9 12 2 2 4-4"/></svg>`;
    }
    if (type === "error") {
        return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6M9 9l6 6"/></svg>`;
    }
    if (type === "warning") {
        return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z"/><path d="M12 9v4M12 17h.01"/></svg>`;
    }
    return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/></svg>`;
}

const CLOSE_ICON_SVG = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M18 6 6 18M6 6l12 12"/></svg>`;

function showAlert(containerId, message, type = "info") {
    const el = document.getElementById(containerId);
    if (!el) return;
    el.innerHTML = `
        <div class="alert alert-${escapeHtml(type)}" role="alert">
            <div class="alert-body">
                ${getUiIcon(type)}
                <span>${escapeHtml(message)}</span>
            </div>
            <button type="button" class="alert-dismiss" aria-label="Dismiss notification" onclick="this.parentElement.remove()">
                ${CLOSE_ICON_SVG}
            </button>
        </div>
    `;
}

function clearAlert(containerId) {
    const el = document.getElementById(containerId);
    if (el) el.innerHTML = "";
}

/**
 * Lightweight toast notifications (bottom-right).
 */
function ensureToastContainer() {
    let container = document.getElementById("toastContainer");
    if (!container) {
        container = document.createElement("div");
        container.id = "toastContainer";
        container.className = "toast-container";
        container.setAttribute("aria-live", "polite");
        container.setAttribute("aria-atomic", "true");
        document.body.appendChild(container);
    }
    return container;
}

function showToast(message, type = "info", title = "", duration = 4200) {
    const container = ensureToastContainer();
    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;
    toast.setAttribute("role", "status");

    const defaultTitle = type === "success" ? "Success"
        : type === "error" ? "Error"
        : type === "warning" ? "Attention"
        : "Notice";

    toast.innerHTML = `
        <span class="toast-icon">${getUiIcon(type)}</span>
        <div class="toast-content">
            <div class="toast-title">${escapeHtml(title || defaultTitle)}</div>
            <div>${escapeHtml(message)}</div>
        </div>
        <button type="button" class="toast-close" aria-label="Close toast">${CLOSE_ICON_SVG}</button>
    `;

    const dismiss = () => {
        if (toast.classList.contains("toast-exit")) return;
        toast.classList.add("toast-exit");
        setTimeout(() => toast.remove(), 220);
    };

    toast.querySelector(".toast-close").addEventListener("click", dismiss);
    container.appendChild(toast);

    if (duration > 0) {
        setTimeout(dismiss, duration);
    }
}

function showLoading(containerId, text = "Loading...") {
    const el = document.getElementById(containerId);
    if (!el) return;
    el.innerHTML = `<div class="loading-state"><span class="spinner"></span><span>${escapeHtml(text)}</span></div>`;
}

function showEmptyState(containerId, title, description, actionHtml = "") {
    const el = document.getElementById(containerId);
    if (!el) return;
    el.innerHTML = `
        <div class="empty-state">
            <div class="empty-state-icon">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"/>
                    <path d="M14 2v6h6"/>
                    <path d="M9 15h6"/>
                </svg>
            </div>
            <h4>${escapeHtml(title)}</h4>
            <p>${escapeHtml(description)}</p>
            ${actionHtml ? `<div class="mt-2">${actionHtml}</div>` : ""}
        </div>
    `;
}

function populateImportSelect(selectId, imports, selectedId) {
    const select = document.getElementById(selectId);
    if (!select) return;
    if (!imports || imports.length === 0) {
        select.innerHTML = `<option value="">No datasets imported yet</option>`;
        return;
    }
    select.innerHTML = imports.map(imp => {
        const isSel = String(imp.importId) === String(selectedId) ? "selected" : "";
        return `<option value="${imp.importId}" ${isSel}>#${imp.importId} — ${escapeHtml(imp.originalFilename)} (${imp.totalRows} rows)</option>`;
    }).join("");
}

function downloadFileUrl(endpoint) {
    window.location.href = `${API_BASE}${endpoint}`;
}

/**
 * Updates both the topbar connection pill and sidebar status indicator
 * by querying the existing GET /api/csv/health endpoint.
 */
async function updateBackendStatus() {
    const pill = document.getElementById("backendStatusPill");
    const pillDot = document.getElementById("backendStatusDot");
    const pillLabel = document.getElementById("backendStatusLabel");
    const sideDot = document.getElementById("dbDot");
    const sideText = document.getElementById("dbStatusText");

    try {
        await apiFetch("/health");
        if (pill) {
            pill.classList.remove("offline");
            pill.classList.add("online");
            pill.title = "Spring Boot backend connected on /api/csv";
        }
        if (pillDot) {
            pillDot.classList.remove("offline");
            pillDot.classList.add("online");
        }
        if (pillLabel) pillLabel.textContent = "Backend Connected";
        if (sideDot) {
            sideDot.classList.remove("offline");
            sideDot.classList.add("online");
        }
        if (sideText) sideText.textContent = "Backend Online";
        return true;
    } catch {
        if (pill) {
            pill.classList.remove("online");
            pill.classList.add("offline");
            pill.title = "Could not reach backend at " + API_BASE;
        }
        if (pillDot) {
            pillDot.classList.remove("online");
            pillDot.classList.add("offline");
        }
        if (pillLabel) pillLabel.textContent = "Backend Offline";
        if (sideDot) {
            sideDot.classList.remove("online");
            sideDot.classList.add("offline");
        }
        if (sideText) sideText.textContent = "Backend Unreachable";
        return false;
    }
}

/**
 * Shared floating tooltip helper for interactive SVG charts.
 */
function ensureChartTooltip() {
    let tip = document.getElementById("chartTooltip");
    if (!tip) {
        tip = document.createElement("div");
        tip.id = "chartTooltip";
        tip.className = "chart-tooltip";
        document.body.appendChild(tip);
    }
    return tip;
}

function showChartTooltip(evt, html) {
    const tip = ensureChartTooltip();
    tip.innerHTML = html;
    tip.style.left = `${evt.clientX}px`;
    tip.style.top = `${evt.clientY}px`;
    tip.classList.add("visible");
}

function hideChartTooltip() {
    const tip = document.getElementById("chartTooltip");
    if (tip) tip.classList.remove("visible");
}

/**
 * Shared mobile sidebar drawer behavior + initial backend health check.
 */
document.addEventListener("DOMContentLoaded", () => {
    const menuBtn = document.getElementById("mobileMenuBtn");
    const sidebar = document.getElementById("sidebar");
    const overlay = document.getElementById("sidebarOverlay");

    if (menuBtn && sidebar && overlay) {
        const toggleDrawer = () => {
            const isOpen = sidebar.classList.toggle("open");
            overlay.classList.toggle("open", isOpen);
            menuBtn.setAttribute("aria-expanded", String(isOpen));
        };
        const closeDrawer = () => {
            sidebar.classList.remove("open");
            overlay.classList.remove("open");
            menuBtn.setAttribute("aria-expanded", "false");
        };

        menuBtn.addEventListener("click", toggleDrawer);
        overlay.addEventListener("click", closeDrawer);
        document.addEventListener("keydown", (e) => {
            if (e.key === "Escape" && sidebar.classList.contains("open")) {
                closeDrawer();
            }
        });
    }

    // Automatically check backend status on every page load
    updateBackendStatus();
});
