import { apiRequest } from "./api.js";
import { wireChangePasswordForm } from "./app-shell.js";

function showAlert(type, message) {
    const el = document.getElementById("console-alert");
    if (!el) {
        return;
    }
    el.className = `alert alert-${type}`;
    el.textContent = message;
    el.classList.remove("hidden");
}

function cell(text) {
    const td = document.createElement("td");
    td.textContent = text ?? "";
    return td;
}

function pill(text, variant = "") {
    const span = document.createElement("span");
    span.className = variant ? `pill pill-${variant}` : "pill";
    span.textContent = text;
    return span;
}

function statCard(label, value, sub) {
    const card = document.createElement("div");
    card.className = "stat-card";
    const lbl = document.createElement("div");
    lbl.className = "stat-label";
    lbl.textContent = label;
    const val = document.createElement("div");
    val.className = "stat-value";
    val.textContent = String(value ?? 0);
    card.append(lbl, val);
    if (sub) {
        const subEl = document.createElement("div");
        subEl.className = "stat-sub";
        subEl.textContent = sub;
        card.appendChild(subEl);
    }
    return card;
}

function renderPagination(container, pageData, onPageChange) {
    if (!container) {
        return;
    }
    container.replaceChildren();
    if (!pageData || pageData.totalElements === 0) {
        return;
    }
    const page = Number(pageData.page || 0);
    const totalPages = Math.max(Number(pageData.totalPages || 1), 1);

    const summary = document.createElement("span");
    summary.className = "card-meta";
    summary.textContent = `Page ${page + 1} of ${totalPages} (${pageData.totalElements} total)`;

    const controls = document.createElement("div");
    controls.className = "inline-actions";

    const prevBtn = document.createElement("button");
    prevBtn.type = "button";
    prevBtn.className = "btn btn-secondary btn-sm";
    prevBtn.textContent = "Previous";
    prevBtn.disabled = page <= 0;
    prevBtn.addEventListener("click", () => onPageChange(page - 1));

    const nextBtn = document.createElement("button");
    nextBtn.type = "button";
    nextBtn.className = "btn btn-secondary btn-sm";
    nextBtn.textContent = "Next";
    nextBtn.disabled = !pageData.hasNext && page + 1 >= totalPages;
    nextBtn.addEventListener("click", () => onPageChange(page + 1));

    controls.append(prevBtn, nextBtn);
    container.append(summary, controls);
}

/**
 * Builds an accessible inline prompt box inside an actions container, avoiding window.prompt().
 */
function openInlineInputBox(hostEl, { title, placeholder, initialValue = "", submitLabel, danger = false, required = true, onSubmit }) {
    const existing = hostEl.querySelector(".inline-panel-box");
    if (existing) {
        existing.remove();
        if (existing.dataset.title === title) {
            return;
        }
    }

    const box = document.createElement("form");
    box.className = "inline-panel-box";
    box.dataset.title = title;

    const lbl = document.createElement("div");
    lbl.className = "form-hint";
    lbl.textContent = title;

    const row = document.createElement("div");
    row.className = "otp-row";

    const input = document.createElement("input");
    input.type = "text";
    input.className = "form-control";
    input.placeholder = placeholder;
    input.value = initialValue;
    input.required = required;

    const confirmBtn = document.createElement("button");
    confirmBtn.type = "submit";
    confirmBtn.className = danger ? "btn btn-danger btn-sm" : "btn btn-primary btn-sm";
    confirmBtn.textContent = submitLabel;

    const cancelBtn = document.createElement("button");
    cancelBtn.type = "button";
    cancelBtn.className = "btn btn-secondary btn-sm";
    cancelBtn.textContent = "Cancel";
    cancelBtn.addEventListener("click", () => box.remove());

    box.addEventListener("submit", async (e) => {
        e.preventDefault();
        const value = input.value.trim();
        if (required && !value) {
            showAlert("error", `${title}: reason or value cannot be empty.`);
            return;
        }
        confirmBtn.disabled = true;
        cancelBtn.disabled = true;
        try {
            await onSubmit(value, box);
        } finally {
            confirmBtn.disabled = false;
            cancelBtn.disabled = false;
        }
    });

    row.append(input, confirmBtn, cancelBtn);
    box.append(lbl, row);
    hostEl.appendChild(box);
    input.focus();
}

function setupLogout() {
    const btn = document.getElementById("logout-btn");
    btn?.addEventListener("click", async () => {
        btn.disabled = true;
        await apiRequest("/api/v1/auth/logout", { method: "POST" });
        window.location.href = "/pages/login.html";
    });
}

async function requireRole(expectedRole) {
    const { ok, payload } = await apiRequest("/api/v1/auth/me");
    if (!ok || !payload.success || !payload.data) {
        window.location.href = "/pages/login.html";
        return null;
    }
    if (payload.data.role !== expectedRole) {
        showAlert("error", `Access denied: ${expectedRole} role is required.`);
        return null;
    }
    return payload.data;
}

async function initCollegeAdminConsole() {
    const user = await requireRole("COLLEGE_ADMIN");
    if (!user) {
        return;
    }
    const badge = document.getElementById("admin-badge");
    if (badge) {
        badge.textContent = `College Admin — ${user.collegeName || "College #" + user.collegeId}`;
    }

    const tabs = document.getElementById("college-student-tabs");
    const tbody = document.getElementById("college-students-body");
    const paginationEl = document.getElementById("college-students-pagination");
    const historyPanel = document.getElementById("student-history-panel");
    const historyTitle = document.getElementById("history-panel-title");
    const historyBody = document.getElementById("student-history-body");
    const searchForm = document.getElementById("college-student-search-form");
    const searchInput = document.getElementById("college-student-search");
    const clearSearchBtn = document.getElementById("college-search-clear");

    document.getElementById("close-history-panel")?.addEventListener("click", () => {
        historyPanel?.classList.add("hidden");
    });

    let currentFilter = "ALL";
    let currentQuery = "";
    let currentPage = 0;

    async function loadHistory(student) {
        const { ok, payload } = await apiRequest(`/api/v1/college-admin/students/${student.userId}/history`);
        if (!ok || !payload.success) {
            showAlert("error", payload.message || "Failed to load verification history.");
            return;
        }
        historyTitle.textContent = `Verification History — ${student.fullName} (${student.email})`;
        historyBody.replaceChildren();
        const items = payload.data || [];
        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No verification events recorded for this college.");
            td.colSpan = 5;
            tr.appendChild(td);
            historyBody.appendChild(tr);
        } else {
            for (const event of items) {
                const tr = document.createElement("tr");
                tr.appendChild(cell(event.createdAt));
                tr.appendChild(cell(event.action));
                tr.appendChild(cell(event.verificationMethod || "-"));
                tr.appendChild(cell(event.actorUserId ? `#${event.actorUserId}` : "SYSTEM"));
                tr.appendChild(cell(event.reason || "-"));
                historyBody.appendChild(tr);
            }
        }
        historyPanel?.classList.remove("hidden");
    }

    async function loadStudents() {
        const qs = new URLSearchParams({
            filter: currentFilter,
            page: String(currentPage),
            size: "20"
        });
        if (currentQuery) {
            qs.set("q", currentQuery);
        }

        const { ok, payload } = await apiRequest(`/api/v1/college-admin/students?${qs.toString()}`);
        tbody.replaceChildren();

        if (!ok || !payload.success) {
            showAlert("error", payload.message || "Failed to load college students.");
            return;
        }

        const pageData = payload.data;
        const items = pageData?.items || [];
        renderPagination(paginationEl, pageData, async (nextPage) => {
            currentPage = nextPage;
            await loadStudents();
        });

        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No students found matching this filter or search query.");
            td.colSpan = 6;
            tr.appendChild(td);
            tbody.appendChild(tr);
            return;
        }

        for (const student of items) {
            const tr = document.createElement("tr");
            tr.appendChild(cell(student.fullName));
            tr.appendChild(cell(student.email));

            const statusTd = document.createElement("td");
            const variant = student.collegeVerificationStatus === "VERIFIED"
                ? "success"
                : (student.collegeVerificationStatus === "REJECTED" || student.collegeVerificationStatus === "REVOKED"
                    ? "danger"
                    : "");
            statusTd.appendChild(pill(student.collegeVerificationStatus, variant));
            tr.appendChild(statusTd);

            tr.appendChild(cell(student.verificationMethod || "-"));
            const note = student.collegeVerificationStatus === "REVOKED"
                ? student.revocationReason
                : student.verificationNote;
            tr.appendChild(cell(note || "-"));

            const actionTd = document.createElement("td");
            const actions = document.createElement("div");
            actions.className = "inline-actions";

            const isAssociatedWithCollege = student.collegeId === user.collegeId;

            if (isAssociatedWithCollege && student.collegeVerificationStatus !== "VERIFIED") {
                const verifyBtn = document.createElement("button");
                verifyBtn.type = "button";
                verifyBtn.className = "btn btn-primary btn-sm";
                verifyBtn.textContent = "Approve";
                verifyBtn.addEventListener("click", async () => {
                    verifyBtn.disabled = true;
                    try {
                        const res = await apiRequest(`/api/v1/college-admin/students/${student.userId}/verify`, {
                            method: "POST",
                            body: {}
                        });
                        showAlert(res.ok ? "success" : "error", res.payload.message);
                        await Promise.all([loadOverview(), loadStudents()]);
                    } finally {
                        verifyBtn.disabled = false;
                    }
                });
                actions.appendChild(verifyBtn);
            }

            if (isAssociatedWithCollege && student.collegeVerificationStatus === "PENDING") {
                const rejectBtn = document.createElement("button");
                rejectBtn.type = "button";
                rejectBtn.className = "btn btn-secondary btn-sm";
                rejectBtn.textContent = "Reject";
                rejectBtn.addEventListener("click", () => {
                    openInlineInputBox(actionTd, {
                        title: `Reject ${student.fullName}`,
                        placeholder: "Rejection reason (required)",
                        initialValue: student.verificationNote || "",
                        submitLabel: "Confirm Reject",
                        danger: true,
                        onSubmit: async (reason) => {
                            const res = await apiRequest(`/api/v1/college-admin/students/${student.userId}/reject`, {
                                method: "POST",
                                body: { note: reason }
                            });
                            showAlert(res.ok ? "info" : "error", res.payload.message);
                            await Promise.all([loadOverview(), loadStudents()]);
                        }
                    });
                });
                actions.appendChild(rejectBtn);
            }

            if (isAssociatedWithCollege && student.collegeVerificationStatus !== "REVOKED") {
                const revokeBtn = document.createElement("button");
                revokeBtn.type = "button";
                revokeBtn.className = "btn btn-danger btn-sm";
                revokeBtn.textContent = "Revoke";
                revokeBtn.addEventListener("click", () => {
                    openInlineInputBox(actionTd, {
                        title: `Revoke ${student.fullName}`,
                        placeholder: "Revocation reason (required)",
                        submitLabel: "Confirm Revoke",
                        danger: true,
                        onSubmit: async (reason) => {
                            const res = await apiRequest(`/api/v1/college-admin/students/${student.userId}/revoke`, {
                                method: "POST",
                                body: { reason }
                            });
                            showAlert(res.ok ? "info" : "error", res.payload.message);
                            await Promise.all([loadOverview(), loadStudents()]);
                        }
                    });
                });
                actions.appendChild(revokeBtn);
            }

            const historyBtn = document.createElement("button");
            historyBtn.type = "button";
            historyBtn.className = "btn btn-secondary btn-sm";
            historyBtn.textContent = "History";
            historyBtn.addEventListener("click", () => loadHistory(student));
            actions.appendChild(historyBtn);

            actionTd.appendChild(actions);
            tr.appendChild(actionTd);
            tbody.appendChild(tr);
        }
    }

    tabs?.addEventListener("click", async (event) => {
        const btn = event.target.closest("[data-filter]");
        if (!btn) {
            return;
        }
        currentFilter = btn.dataset.filter;
        currentPage = 0;
        tabs.querySelectorAll(".tab-btn").forEach((el) => el.classList.remove("active"));
        btn.classList.add("active");
        await loadStudents();
    });

    searchForm?.addEventListener("submit", async (e) => {
        e.preventDefault();
        currentQuery = searchInput.value.trim();
        currentPage = 0;
        await loadStudents();
    });

    clearSearchBtn?.addEventListener("click", async () => {
        searchInput.value = "";
        currentQuery = "";
        currentPage = 0;
        await loadStudents();
    });

    async function loadOverview() {
        const container = document.getElementById("college-overview-stats");
        if (!container) return;
        const { ok, payload } = await apiRequest("/api/v1/college-admin/overview");
        if (!ok || !payload.success || !payload.data) return;
        const o = payload.data;
        container.replaceChildren(
            statCard("Total Students", o.totalStudents, `${o.verifiedStudents} verified`),
            statCard("Pending Requests", o.pendingStudents, `${o.rejectedStudents} rejected · ${o.revokedStudents} revoked`),
            statCard("College Tasks", o.totalTasks, `${o.openTasks} open`),
            statCard("College Projects", o.totalProjects, `${o.completedProjects} completed`)
        );
    }

    const openAdminDelBtn = document.getElementById("open-admin-delete-btn");
    const adminDelModal = document.getElementById("admin-delete-modal");
    const closeAdminDelBtn = document.getElementById("close-admin-delete-modal");
    const cancelAdminDelBtn = document.getElementById("cancel-admin-delete-btn");
    const adminDelForm = document.getElementById("admin-delete-form");
    const adminDelSubmit = document.getElementById("admin-del-submit");
    const adminDelAlert = document.getElementById("admin-delete-alert");

    function showAdminDelAlert(type, msg) {
        if (!adminDelAlert) return;
        if (!msg) {
            adminDelAlert.classList.add("hidden");
            adminDelAlert.textContent = "";
            return;
        }
        adminDelAlert.className = `alert alert-${type}`;
        adminDelAlert.textContent = msg;
        adminDelAlert.classList.remove("hidden");
    }

    function closeAdminDelModal() {
        adminDelModal?.classList.add("hidden");
        adminDelForm?.reset();
        showAdminDelAlert(null, "");
    }

    openAdminDelBtn?.addEventListener("click", () => {
        showAdminDelAlert(null, "");
        adminDelModal?.classList.remove("hidden");
        document.getElementById("admin-del-password")?.focus();
    });
    closeAdminDelBtn?.addEventListener("click", closeAdminDelModal);
    cancelAdminDelBtn?.addEventListener("click", closeAdminDelModal);
    adminDelModal?.addEventListener("click", (e) => {
        if (e.target === adminDelModal) closeAdminDelModal();
    });
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && adminDelModal && !adminDelModal.classList.contains("hidden")) {
            closeAdminDelModal();
        }
    });

    adminDelForm?.addEventListener("submit", async (e) => {
        e.preventDefault();
        showAdminDelAlert(null, "");
        const currentPassword = document.getElementById("admin-del-password").value;
        const reason = document.getElementById("admin-del-reason").value.trim() || null;
        const confirmRequest = document.getElementById("admin-del-confirm").checked;
        if (!currentPassword) {
            showAdminDelAlert("error", "Please enter your current password.");
            return;
        }
        if (!confirmRequest) {
            showAdminDelAlert("error", "Please confirm that you understand your access will be suspended immediately.");
            return;
        }
        adminDelSubmit.disabled = true;
        try {
            const { ok, payload } = await apiRequest("/api/v1/college-admin/account/deletion-request", {
                method: "POST",
                body: { currentPassword, confirmRequest, reason }
            });
            if (!ok || !payload.success) {
                showAdminDelAlert("error", payload.message || "Could not submit deletion request.");
                return;
            }
            window.location.href = "/pages/login.html?adminSuspended=1";
        } finally {
            adminDelSubmit.disabled = false;
        }
    });

    wireChangePasswordForm();

    await loadOverview();
    await loadStudents();
}

async function initSuperAdminConsole() {
    const user = await requireRole("SUPER_ADMIN");
    if (!user) {
        return;
    }

    const createForm = document.getElementById("create-college-form");
    const createSubmit = document.getElementById("create-college-submit");
    const inviteForm = document.getElementById("invite-admin-form");
    const inviteSubmit = document.getElementById("invite-admin-submit");
    const inviteSelect = document.getElementById("invite-college-id");
    const statsBody = document.getElementById("college-stats-body");
    const collegesBody = document.getElementById("colleges-table-body");
    const collegesPag = document.getElementById("colleges-pagination");
    const unassignedBody = document.getElementById("unassigned-students-body");
    const unassignedPag = document.getElementById("unassigned-pagination");
    const auditBody = document.getElementById("audit-logs-body");
    const auditPag = document.getElementById("audit-logs-pagination");
    const healthBox = document.getElementById("system-health-box");
    const refreshHealthBtn = document.getElementById("refresh-health-btn");
    const saNotifList = document.getElementById("sa-notifications-list");
    const saNotifCount = document.getElementById("sa-notif-count");
    const saMarkAllReadBtn = document.getElementById("sa-mark-all-read-btn");
    const delReqTabs = document.getElementById("deletion-request-tabs");
    const delReqBody = document.getElementById("deletion-requests-body");
    const delReqPag = document.getElementById("deletion-requests-pagination");

    let activeColleges = [];
    let collegesPage = 0;
    let unassignedPage = 0;
    let auditPage = 0;
    let delReqStatus = "";
    let delReqPage = 0;

    async function loadSystemHealth() {
        if (!healthBox) return;
        if (refreshHealthBtn) refreshHealthBtn.disabled = true;
        try {
            const { ok, payload } = await apiRequest("/api/v1/health");
            const data = payload?.data;
            if (ok && payload.success && data) {
                healthBox.className = "status-bar status-ok";
                healthBox.textContent = `Service: ${data.service} · Backend: ${data.status} · MySQL Database: ${data.database}`;
            } else {
                healthBox.className = "status-bar status-fail";
                healthBox.textContent = payload?.message || "Health check degraded or unreachable.";
            }
        } finally {
            if (refreshHealthBtn) refreshHealthBtn.disabled = false;
        }
    }

    refreshHealthBtn?.addEventListener("click", loadSystemHealth);

    async function loadPlatformOverview() {
        const container = document.getElementById("platform-overview-stats");
        if (!container) return;
        const { ok, payload } = await apiRequest("/api/v1/admin/overview");
        if (!ok || !payload.success || !payload.data) return;
        const o = payload.data;
        container.replaceChildren(
            statCard("Colleges", o.totalColleges, `${o.activeColleges} active · ${o.pendingColleges} pending`),
            statCard("Students", o.totalStudents, `${o.verifiedStudents} verified · ${o.pendingStudents} pending`),
            statCard("Marketplace Tasks", o.totalTasks, `${o.openTasks} open`),
            statCard("Projects & Reviews", o.totalProjects, `${o.completedProjects} completed · ${o.totalReviews} reviews`)
        );
    }

    async function loadActiveCollegesDirectory() {
        const { ok, payload } = await apiRequest("/api/v1/colleges");
        inviteSelect.replaceChildren();
        activeColleges = ok && payload.success && Array.isArray(payload.data) ? payload.data : [];
        for (const c of activeColleges) {
            const opt = document.createElement("option");
            opt.value = String(c.id);
            opt.textContent = `${c.name} (${c.code})`;
            inviteSelect.appendChild(opt);
        }
    }

    async function loadStats() {
        const { ok, payload } = await apiRequest("/api/v1/admin/colleges/stats");
        statsBody.replaceChildren();
        if (!ok || !payload.success) {
            return;
        }
        const items = payload.data || [];
        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No college statistics available.");
            td.colSpan = 8;
            tr.appendChild(td);
            statsBody.appendChild(tr);
            return;
        }
        for (const s of items) {
            const tr = document.createElement("tr");
            tr.appendChild(cell(`${s.collegeName} (${s.collegeCode})`));
            tr.appendChild(cell(s.emailDomain || "-"));
            tr.appendChild(cell(String(s.totalStudents)));
            tr.appendChild(cell(String(s.autoVerifiedCount)));
            tr.appendChild(cell(String(s.manualVerifiedCount)));
            tr.appendChild(cell(String(s.pendingCount)));
            tr.appendChild(cell(String(s.rejectedCount)));
            tr.appendChild(cell(String(s.revokedCount)));
            statsBody.appendChild(tr);
        }
    }

    async function loadColleges() {
        const { ok, payload } = await apiRequest(`/api/v1/admin/colleges?page=${collegesPage}&size=20`);
        collegesBody.replaceChildren();

        if (!ok || !payload.success) {
            showAlert("error", payload.message || "Failed to load colleges.");
            return;
        }

        const pageData = payload.data;
        const items = pageData?.items || [];
        renderPagination(collegesPag, pageData, async (next) => {
            collegesPage = next;
            await loadColleges();
        });

        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No colleges registered yet.");
            td.colSpan = 6;
            tr.appendChild(td);
            collegesBody.appendChild(tr);
            return;
        }

        for (const c of items) {
            const tr = document.createElement("tr");
            tr.appendChild(cell(c.name));
            tr.appendChild(cell(c.code));
            tr.appendChild(cell(c.emailDomain || "-"));
            tr.appendChild(cell(`${c.city}, ${c.state}`));

            const statusTd = document.createElement("td");
            const variant = c.status === "ACTIVE" ? "success" : (c.status === "SUSPENDED" ? "danger" : "");
            statusTd.appendChild(pill(c.status, variant));
            tr.appendChild(statusTd);

            const actionTd = document.createElement("td");
            const actions = document.createElement("div");
            actions.className = "inline-actions";

            const domainBtn = document.createElement("button");
            domainBtn.type = "button";
            domainBtn.className = "btn btn-secondary btn-sm";
            domainBtn.textContent = "Set Domain";
            domainBtn.addEventListener("click", () => {
                openInlineInputBox(actionTd, {
                    title: `Approved Domain for ${c.code}`,
                    placeholder: "e.g. glbitm.ac.in (leave blank to clear)",
                    initialValue: c.emailDomain || "",
                    submitLabel: "Save Domain",
                    required: false,
                    onSubmit: async (emailDomain) => {
                        const res = await apiRequest(`/api/v1/admin/colleges/${c.id}/email-domain`, {
                            method: "PATCH",
                            body: { emailDomain }
                        });
                        showAlert(res.ok ? "success" : "error", res.payload.message);
                        await refreshAll();
                    }
                });
            });

            const toggleBtn = document.createElement("button");
            toggleBtn.type = "button";
            toggleBtn.className = "btn btn-secondary btn-sm";
            const nextStatus = c.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE";
            toggleBtn.textContent = c.status === "ACTIVE" ? "Suspend" : "Activate";
            toggleBtn.addEventListener("click", async () => {
                toggleBtn.disabled = true;
                try {
                    const res = await apiRequest(`/api/v1/admin/colleges/${c.id}/status`, {
                        method: "PATCH",
                        body: { status: nextStatus }
                    });
                    showAlert(res.ok ? "success" : "error", res.payload.message);
                    await refreshAll();
                } finally {
                    toggleBtn.disabled = false;
                }
            });

            actions.append(domainBtn, toggleBtn);
            actionTd.appendChild(actions);
            tr.appendChild(actionTd);
            collegesBody.appendChild(tr);
        }
    }

    async function loadUnassignedStudents() {
        const { ok, payload } = await apiRequest(`/api/v1/admin/students/unassigned?page=${unassignedPage}&size=20`);
        unassignedBody.replaceChildren();
        if (!ok || !payload.success) {
            return;
        }
        const pageData = payload.data;
        const items = pageData?.items || [];
        renderPagination(unassignedPag, pageData, async (next) => {
            unassignedPage = next;
            await loadUnassignedStudents();
        });

        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No unassigned students waiting.");
            td.colSpan = 4;
            tr.appendChild(td);
            unassignedBody.appendChild(tr);
            return;
        }

        for (const s of items) {
            const tr = document.createElement("tr");
            tr.appendChild(cell(s.fullName));
            tr.appendChild(cell(s.email));
            tr.appendChild(cell(s.requestedCollegeName));

            const assignTd = document.createElement("td");
            const wrap = document.createElement("div");
            wrap.className = "inline-actions";

            const sel = document.createElement("select");
            sel.className = "form-control";
            for (const c of activeColleges) {
                const opt = document.createElement("option");
                opt.value = String(c.id);
                opt.textContent = c.code;
                sel.appendChild(opt);
            }
            const btn = document.createElement("button");
            btn.type = "button";
            btn.className = "btn btn-primary btn-sm";
            btn.textContent = "Assign";
            btn.disabled = activeColleges.length === 0;
            btn.addEventListener("click", async () => {
                btn.disabled = true;
                try {
                    const res = await apiRequest(
                        `/api/v1/admin/colleges/${sel.value}/assign-student/${s.userId}`,
                        { method: "POST" }
                    );
                    showAlert(res.ok ? "success" : "error", res.payload.message);
                    await refreshAll();
                } finally {
                    btn.disabled = false;
                }
            });

            wrap.append(sel, btn);
            assignTd.appendChild(wrap);
            tr.appendChild(assignTd);
            unassignedBody.appendChild(tr);
        }
    }

    async function loadAuditLogs() {
        const { ok, payload } = await apiRequest(`/api/v1/admin/audit-logs?page=${auditPage}&size=20`);
        auditBody.replaceChildren();
        if (!ok || !payload.success) {
            return;
        }
        const pageData = payload.data;
        const items = pageData?.items || [];
        renderPagination(auditPag, pageData, async (next) => {
            auditPage = next;
            await loadAuditLogs();
        });

        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No audit events yet.");
            td.colSpan = 5;
            tr.appendChild(td);
            auditBody.appendChild(tr);
            return;
        }
        for (const log of items) {
            const tr = document.createElement("tr");
            tr.appendChild(cell(log.createdAt));
            tr.appendChild(cell(`${log.actorRole || "SYSTEM"} #${log.actorId || "-"}`));
            tr.appendChild(cell(log.action));
            tr.appendChild(cell(`${log.targetType || "-"} #${log.targetId || "-"}`));
            tr.appendChild(cell(log.ipAddress || "-"));
            auditBody.appendChild(tr);
        }
    }

    async function refreshAll() {
        await loadActiveCollegesDirectory();
        await Promise.all([
            loadPlatformOverview(),
            loadStats(),
            loadColleges(),
            loadUnassignedStudents(),
            loadAuditLogs()
        ]);
    }

    createForm?.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (createSubmit) createSubmit.disabled = true;
        try {
            const res = await apiRequest("/api/v1/admin/colleges", {
                method: "POST",
                body: {
                    name: createForm.name.value.trim(),
                    code: createForm.code.value.trim(),
                    emailDomain: createForm.emailDomain.value.trim() || null,
                    city: createForm.city.value.trim(),
                    state: createForm.state.value.trim(),
                    status: "ACTIVE"
                }
            });
            showAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                createForm.reset();
                await refreshAll();
            }
        } finally {
            if (createSubmit) createSubmit.disabled = false;
        }
    });

    const inviteResultBox = document.getElementById("invite-link-result");
    const inviteLinkSummary = document.getElementById("invite-link-summary");
    const generatedInviteUrl = document.getElementById("generated-invite-url");
    const copyInviteUrlBtn = document.getElementById("copy-invite-url-btn");

    copyInviteUrlBtn?.addEventListener("click", async () => {
        const url = generatedInviteUrl?.value || "";
        if (!url) return;
        try {
            await navigator.clipboard.writeText(url);
            showAlert("success", "Invite link copied to clipboard.");
        } catch {
            generatedInviteUrl?.select();
            showAlert("info", "Invite link selected — press Ctrl+C to copy.");
        }
    });

    inviteForm?.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (inviteSubmit) inviteSubmit.disabled = true;
        inviteResultBox?.classList.add("hidden");
        try {
            const res = await apiRequest("/api/v1/admin/college-admins/invite", {
                method: "POST",
                body: {
                    collegeId: Number(inviteSelect.value),
                    fullName: inviteForm.fullName.value.trim(),
                    email: inviteForm.email.value.trim()
                }
            });
            showAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                const inviteData = res.payload?.data;
                if (inviteData?.inviteUrl && inviteResultBox && generatedInviteUrl && inviteLinkSummary) {
                    inviteLinkSummary.textContent = `Share this activation link with ${inviteData.invitedEmail} (${inviteData.collegeName}):`;
                    generatedInviteUrl.value = inviteData.inviteUrl;
                    inviteResultBox.classList.remove("hidden");
                }
                inviteForm.reset();
                await Promise.all([loadAuditLogs(), loadDeletionRequests()]);
            }
        } finally {
            if (inviteSubmit) inviteSubmit.disabled = false;
        }
    });

    async function loadSuperAdminNotifications() {
        if (!saNotifList) return;
        const [listRes, countRes] = await Promise.all([
            apiRequest("/api/v1/notifications?size=10"),
            apiRequest("/api/v1/notifications/unread-count")
        ]);
        const unread = countRes.ok && countRes.payload.success ? Number(countRes.payload.data?.unreadCount || 0) : 0;
        if (saNotifCount) {
            saNotifCount.textContent = unread > 99 ? "99+" : String(unread);
            saNotifCount.classList.toggle("hidden", unread <= 0);
        }

        saNotifList.replaceChildren();
        if (!listRes.ok || !listRes.payload.success) {
            return;
        }
        const items = listRes.payload.data?.items || [];
        if (items.length === 0) {
            const empty = document.createElement("div");
            empty.className = "empty-state";
            empty.textContent = "No Super Admin notifications yet.";
            saNotifList.appendChild(empty);
            return;
        }
        for (const n of items) {
            const card = document.createElement("div");
            card.className = n.read ? "market-card" : "market-card unread-row";
            const top = document.createElement("div");
            top.className = "card-top";
            const title = document.createElement("strong");
            title.textContent = n.title;
            top.append(title, pill(n.type.replaceAll("_", " "), n.read ? "" : "warn"));
            card.appendChild(top);

            const body = document.createElement("p");
            body.className = "card-meta";
            body.textContent = n.message;
            card.appendChild(body);

            const footer = document.createElement("div");
            footer.className = "card-footer";
            const ts = document.createElement("span");
            ts.className = "card-meta";
            ts.textContent = n.createdAt;
            footer.appendChild(ts);

            const actions = document.createElement("div");
            actions.className = "inline-actions";
            if (n.linkUrl && n.linkUrl.startsWith("/")) {
                const reviewLink = document.createElement("a");
                reviewLink.className = "btn btn-primary btn-sm";
                reviewLink.href = n.linkUrl;
                reviewLink.textContent = "Review";
                actions.appendChild(reviewLink);
            }
            if (!n.read) {
                const readBtn = document.createElement("button");
                readBtn.type = "button";
                readBtn.className = "btn btn-secondary btn-sm";
                readBtn.textContent = "Mark Read";
                readBtn.addEventListener("click", async () => {
                    readBtn.disabled = true;
                    await apiRequest(`/api/v1/notifications/${n.id}/read`, { method: "POST" });
                    await loadSuperAdminNotifications();
                });
                actions.appendChild(readBtn);
            }
            footer.appendChild(actions);
            card.appendChild(footer);
            saNotifList.appendChild(card);
        }
    }

    saMarkAllReadBtn?.addEventListener("click", async () => {
        saMarkAllReadBtn.disabled = true;
        try {
            await apiRequest("/api/v1/notifications/read-all", { method: "POST" });
            await loadSuperAdminNotifications();
        } finally {
            saMarkAllReadBtn.disabled = false;
        }
    });

    async function loadDeletionRequests() {
        if (!delReqBody) return;
        const qs = new URLSearchParams({ page: String(delReqPage), size: "15" });
        if (delReqStatus) qs.set("status", delReqStatus);
        const { ok, payload } = await apiRequest(`/api/v1/admin/deletion-requests?${qs.toString()}`);
        delReqBody.replaceChildren();
        if (!ok || !payload.success) {
            showAlert("error", payload.message || "Failed to load College Admin deletion requests.");
            return;
        }
        const pageData = payload.data;
        const items = pageData?.items || [];
        renderPagination(delReqPag, pageData, async (next) => {
            delReqPage = next;
            await loadDeletionRequests();
        });
        if (items.length === 0) {
            const tr = document.createElement("tr");
            const td = cell("No College Admin deletion requests found.");
            td.colSpan = 6;
            tr.appendChild(td);
            delReqBody.appendChild(tr);
            return;
        }

        for (const req of items) {
            const tr = document.createElement("tr");
            const whoTd = document.createElement("td");
            const whoStrong = document.createElement("strong");
            whoStrong.textContent = req.requesterName;
            const whoMeta = document.createElement("div");
            whoMeta.className = "card-meta";
            whoMeta.textContent = `${req.requesterEmail} (${req.accountStatus})`;
            whoTd.append(whoStrong, whoMeta);
            tr.appendChild(whoTd);

            const colTd = document.createElement("td");
            colTd.textContent = req.collegeName;
            if (req.status === "PENDING") {
                const countNote = document.createElement("div");
                countNote.className = "card-meta";
                countNote.textContent = req.otherActiveAdminCount > 0
                    ? `${req.otherActiveAdminCount} other active admin(s)`
                    : "Sole admin — replacement required first";
                colTd.appendChild(countNote);
            }
            tr.appendChild(colTd);

            tr.appendChild(cell(req.requestedAt));

            const stTd = document.createElement("td");
            const variant = req.status === "APPROVED" ? "success" : (req.status === "REJECTED" ? "danger" : "warn");
            stTd.appendChild(pill(req.status, variant));
            tr.appendChild(stTd);

            tr.appendChild(cell(req.reviewNote || req.reason || "-"));

            const actTd = document.createElement("td");
            const actions = document.createElement("div");
            actions.className = "inline-actions";

            if (req.status === "PENDING") {
                const approveBtn = document.createElement("button");
                approveBtn.type = "button";
                approveBtn.className = "btn btn-danger btn-sm";
                approveBtn.textContent = "Approve & Delete";
                if (req.otherActiveAdminCount <= 0) {
                    approveBtn.disabled = true;
                    approveBtn.title = "Invite and activate a replacement College Admin first";
                }
                approveBtn.addEventListener("click", () => {
                    openInlineInputBox(actTd, {
                        title: `Approve Deletion (${req.requesterName})`,
                        placeholder: "Approval note (optional)",
                        submitLabel: "Confirm Permanent Deletion",
                        danger: true,
                        required: false,
                        onSubmit: async (note) => {
                            const res = await apiRequest(`/api/v1/admin/deletion-requests/${req.id}/approve`, {
                                method: "POST",
                                body: { note: note || null }
                            });
                            showAlert(res.ok ? "success" : "error", res.payload.message);
                            await Promise.all([loadDeletionRequests(), loadAuditLogs(), loadPlatformOverview()]);
                        }
                    });
                });

                const rejectBtn = document.createElement("button");
                rejectBtn.type = "button";
                rejectBtn.className = "btn btn-secondary btn-sm";
                rejectBtn.textContent = "Reject";
                rejectBtn.addEventListener("click", () => {
                    openInlineInputBox(actTd, {
                        title: `Reject Deletion (${req.requesterName})`,
                        placeholder: "Rejection note (account stays suspended)",
                        submitLabel: "Confirm Reject",
                        danger: false,
                        required: false,
                        onSubmit: async (note) => {
                            const res = await apiRequest(`/api/v1/admin/deletion-requests/${req.id}/reject`, {
                                method: "POST",
                                body: { note: note || null }
                            });
                            showAlert(res.ok ? "info" : "error", res.payload.message);
                            await Promise.all([loadDeletionRequests(), loadAuditLogs()]);
                        }
                    });
                });

                actions.append(approveBtn, rejectBtn);
            } else if (req.status === "REJECTED" && req.accountStatus === "SUSPENDED") {
                const restoreBtn = document.createElement("button");
                restoreBtn.type = "button";
                restoreBtn.className = "btn btn-primary btn-sm";
                restoreBtn.textContent = "Restore Access";
                restoreBtn.addEventListener("click", () => {
                    openInlineInputBox(actTd, {
                        title: `Restore Access (${req.requesterName})`,
                        placeholder: "Restoration note (optional)",
                        submitLabel: "Confirm Restore Access",
                        danger: false,
                        required: false,
                        onSubmit: async (note) => {
                            const res = await apiRequest(`/api/v1/admin/deletion-requests/${req.id}/restore-access`, {
                                method: "POST",
                                body: { note: note || null }
                            });
                            showAlert(res.ok ? "success" : "error", res.payload.message);
                            await Promise.all([loadDeletionRequests(), loadAuditLogs()]);
                        }
                    });
                });
                actions.appendChild(restoreBtn);
            } else {
                const doneSpan = document.createElement("span");
                doneSpan.className = "card-meta";
                doneSpan.textContent = "Reviewed";
                actions.appendChild(doneSpan);
            }

            actTd.appendChild(actions);
            tr.appendChild(actTd);
            delReqBody.appendChild(tr);
        }
    }

    delReqTabs?.addEventListener("click", async (e) => {
        const btn = e.target.closest("[data-status]");
        if (!btn) return;
        delReqStatus = btn.dataset.status || "";
        delReqPage = 0;
        delReqTabs.querySelectorAll(".tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        await loadDeletionRequests();
    });

    await Promise.all([loadSystemHealth(), loadSuperAdminNotifications(), loadDeletionRequests(), refreshAll()]);
}

setupLogout();
const consoleRoot = document.querySelector("[data-console]");
if (consoleRoot?.dataset.console === "college-admin") {
    initCollegeAdminConsole();
} else if (consoleRoot?.dataset.console === "super-admin") {
    initSuperAdminConsole();
}
