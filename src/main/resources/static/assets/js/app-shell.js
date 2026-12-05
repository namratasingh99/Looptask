import { apiRequest } from "./api.js";

export function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) {
        node.className = className;
    }
    if (text !== undefined && text !== null) {
        node.textContent = String(text);
    }
    return node;
}

export function showPageAlert(type, message, targetId = "page-alert") {
    const node = document.getElementById(targetId);
    if (!node) {
        return;
    }
    node.className = `alert alert-${type}`;
    node.textContent = message;
    node.classList.remove("hidden");
}

export function clearPageAlert(targetId = "page-alert") {
    const node = document.getElementById(targetId);
    if (node) {
        node.classList.add("hidden");
        node.textContent = "";
    }
}

export function formatMoney(amount, currency = "INR") {
    if (amount === null || amount === undefined) {
        return "-";
    }
    const num = Number(amount);
    const prefix = currency === "INR" ? "₹" : `${currency} `;
    return `${prefix}${Number.isFinite(num) ? num.toLocaleString("en-IN", { maximumFractionDigits: 2 }) : amount}`;
}

export function formatDate(iso) {
    if (!iso) {
        return "-";
    }
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) {
        return iso;
    }
    return d.toLocaleString("en-IN", {
        year: "numeric",
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit"
    });
}

export function statusPill(status) {
    const s = String(status || "");
    let variant = "";
    if (["VERIFIED", "OPEN", "ACCEPTED", "COMPLETED", "APPROVED", "CONFIRMED_BY_BOTH", "CONFIRMED"].includes(s)) {
        variant = "success";
    } else if (["REJECTED", "REVOKED", "CANCELLED", "DISPUTED", "WITHDRAWN", "CLOSED"].includes(s)) {
        variant = "danger";
    } else if (["PENDING", "PENDING_REVIEW", "IN_PROGRESS", "SUBMITTED", "REVISION_REQUESTED", "PARTIALLY_PAID", "MARKED_PAID_BY_CREATOR", "MARKED_PAID"].includes(s)) {
        variant = "warn";
    }
    return el("span", variant ? `pill pill-${variant}` : "pill", s.replaceAll("_", " "));
}

export function paymentStatusPill(paymentStatus) {
    const s = String(paymentStatus || "UNPAID");
    const labels = {
        UNPAID: { text: "Payment: Not Initiated", variant: "" },
        PARTIALLY_PAID: { text: "Payment: Partially Paid", variant: "warn" },
        MARKED_PAID_BY_CREATOR: { text: "Payment: Awaiting Recipient Confirm", variant: "warn" },
        CONFIRMED_BY_BOTH: { text: "Payment: Confirmed by Both", variant: "success" },
        DISPUTED: { text: "Payment: Disputed", variant: "danger" }
    };
    const meta = labels[s] || { text: `Payment: ${s.replaceAll("_", " ")}`, variant: "" };
    return el("span", meta.variant ? `pill pill-${meta.variant}` : "pill", meta.text);
}

export function safeExternalLink(url, label) {
    if (!url || (!url.startsWith("https://") && !url.startsWith("http://"))) {
        return null;
    }
    const a = el("a", "link-btn", label || url);
    a.href = url;
    a.target = "_blank";
    a.rel = "noopener noreferrer";
    return a;
}

export function initials(name) {
    if (!name) {
        return "ST";
    }
    const parts = name.trim().split(/\s+/).slice(0, 2);
    return parts.map(p => p.charAt(0).toUpperCase()).join("") || "ST";
}

const STUDENT_NAV_ITEMS = [
    { href: "/pages/dashboard.html", label: "Home" },
    { href: "/pages/tasks.html", label: "Browse Tasks" },
    { href: "/pages/students.html", label: "Browse Students" },
    { href: "/pages/skills.html", label: "Skills" },
    { href: "/pages/my-applications.html", label: "My Applications" },
    { href: "/pages/my-tasks.html", label: "My Posted Tasks" },
    { href: "/pages/projects.html", label: "My Projects" },
    { href: "/pages/messages.html", label: "Messages", badgeId: "nav-msg-badge" },
    { href: "/pages/notifications.html", label: "Notifications", badgeId: "nav-notif-badge" },
    { href: "/pages/profile.html", label: "My Profile" }
];

export async function initAppShell(options = {}) {
    const { requireAuth = true, allowedRoles = null } = options;
    const { ok, payload } = await apiRequest("/api/v1/auth/me");

    if (!ok || !payload.success || !payload.data) {
        if (requireAuth) {
            window.location.href = "/pages/login.html";
        }
        return null;
    }

    const user = payload.data;
    if (user && user.id !== undefined && user.userId === undefined) {
        user.userId = user.id;
    }
    if (Array.isArray(allowedRoles) && !allowedRoles.includes(user.role)) {
        if (user.role === "COLLEGE_ADMIN") {
            window.location.href = "/pages/college-admin.html";
        } else if (user.role === "SUPER_ADMIN") {
            window.location.href = "/pages/super-admin.html";
        } else {
            window.location.href = "/pages/dashboard.html";
        }
        return null;
    }

    renderHeader(user);
    if (user.role === "STUDENT") {
        refreshUnreadBadges();
    }
    return user;
}

function renderHeader(user) {
    const header = document.getElementById("app-header");
    if (!header) {
        return;
    }
    const container = el("div", "container header-stack");
    const top = el("div", "header-top");

    const brand = el("a", "brand");
    brand.href = user.role === "STUDENT" ? "/pages/dashboard.html" : "/";
    brand.appendChild(el("span", "brand-mark", "LT"));
    brand.appendChild(document.createTextNode("LoopTask"));
    top.appendChild(brand);

    const actions = el("div", "nav-actions");
    const userBadgeText = user.role === "STUDENT"
        ? `${user.fullName} · ${user.collegeVerificationStatus || "PENDING"}`
        : `${user.fullName} (${user.role.replaceAll("_", " ")})`;
    actions.appendChild(el("span", "badge", userBadgeText));

    if (user.role === "STUDENT") {
        const postBtn = el("a", "btn btn-primary btn-sm", "+ Post Task");
        postBtn.href = "/pages/post-task.html";
        actions.appendChild(postBtn);
    } else if (user.role === "COLLEGE_ADMIN") {
        const link = el("a", "btn btn-primary btn-sm", "College Admin Console");
        link.href = "/pages/college-admin.html";
        actions.appendChild(link);
    } else if (user.role === "SUPER_ADMIN") {
        const link = el("a", "btn btn-primary btn-sm", "Super Admin Console");
        link.href = "/pages/super-admin.html";
        actions.appendChild(link);
    }

    const logoutBtn = el("button", "btn btn-secondary btn-sm", "Log Out");
    logoutBtn.type = "button";
    logoutBtn.addEventListener("click", async () => {
        logoutBtn.disabled = true;
        await apiRequest("/api/v1/auth/logout", { method: "POST" });
        window.location.href = "/pages/login.html";
    });
    actions.appendChild(logoutBtn);

    let nav = null;
    if (user.role === "STUDENT") {
        nav = el("nav", "site-nav");
        nav.id = "student-primary-nav";
        nav.setAttribute("aria-label", "Student Workspace Navigation");
        const currentPath = window.location.pathname;
        for (const item of STUDENT_NAV_ITEMS) {
            const link = el("a", currentPath === item.href ? "nav-link active" : "nav-link");
            link.href = item.href;
            link.appendChild(document.createTextNode(item.label));
            if (item.badgeId) {
                const countBadge = el("span", "nav-count hidden", "0");
                countBadge.id = item.badgeId;
                link.appendChild(countBadge);
            }
            nav.appendChild(link);
        }

        const menuToggle = el("button", "nav-toggle", "Menu");
        menuToggle.type = "button";
        menuToggle.setAttribute("aria-expanded", "false");
        menuToggle.setAttribute("aria-controls", "student-primary-nav");
        menuToggle.addEventListener("click", () => {
            const isOpen = nav.classList.toggle("is-open");
            menuToggle.setAttribute("aria-expanded", String(isOpen));
            menuToggle.textContent = isOpen ? "Close" : "Menu";
        });
        actions.appendChild(menuToggle);
    }

    top.appendChild(actions);
    container.appendChild(top);
    if (nav) {
        container.appendChild(nav);
    }

    header.replaceChildren(container);
}

export async function refreshUnreadBadges() {
    const [notifRes, msgRes] = await Promise.all([
        apiRequest("/api/v1/notifications/unread-count"),
        apiRequest("/api/v1/conversations/unread-count")
    ]);
    updateBadge("nav-notif-badge", notifRes.ok && notifRes.payload.success ? notifRes.payload.data.unreadCount : 0);
    updateBadge("nav-msg-badge", msgRes.ok && msgRes.payload.success ? msgRes.payload.data.unreadCount : 0);
}

function updateBadge(id, count) {
    const badge = document.getElementById(id);
    if (!badge) {
        return;
    }
    if (count > 0) {
        badge.textContent = count > 99 ? "99+" : String(count);
        badge.classList.remove("hidden");
    } else {
        badge.textContent = "0";
        badge.classList.add("hidden");
    }
}

function sanitizeVerificationNote(value) {
    if (!value) {
        return "";
    }
    return String(value)
        .replace(/Testing single college reassignment workflow/gi, "")
        .replace(/^[\s.:;-]+|[\s]+$/g, "")
        .trim();
}

let verificationCountdownTimer = null;

function formatRemainingSeconds(targetIso) {
    if (!targetIso) {
        return null;
    }
    const diffSec = Math.floor((new Date(targetIso).getTime() - Date.now()) / 1000);
    if (diffSec <= 0) {
        return 0;
    }
    const mins = Math.floor(diffSec / 60);
    const secs = diffSec % 60;
    return { diffSec, label: mins > 0 ? `${mins}m ${String(secs).padStart(2, "0")}s` : `${secs}s` };
}

/**
 * Shared Verification Center embedded directly inside Student Dashboard and Profile.
 * Supports domain OTP submission, live expiry/resend countdown timers, manual admin fallback,
 * and re-applying to an active college after rejection or revocation.
 */
export async function renderVerificationCenter(containerEl, user, onStateChanged) {
    if (!containerEl) {
        return;
    }
    if (verificationCountdownTimer) {
        window.clearInterval(verificationCountdownTimer);
        verificationCountdownTimer = null;
    }

    if (!user || user.role !== "STUDENT" || user.collegeVerificationStatus === "VERIFIED") {
        containerEl.classList.add("hidden");
        containerEl.replaceChildren();
        return;
    }

    containerEl.classList.remove("hidden");
    const card = el("section", "verification-card");
    const header = el("div", "card-top");
    header.appendChild(el("h2", null, "College Verification Center"));
    header.appendChild(statusPill(user.collegeVerificationStatus));
    card.appendChild(header);

    const feedback = el("div", "alert hidden");
    feedback.setAttribute("role", "status");

    function showCardFeedback(type, msg) {
        feedback.className = `alert alert-${type}`;
        feedback.textContent = msg;
        feedback.classList.remove("hidden");
    }

    const status = user.collegeVerificationStatus;
    const collegeLabel = user.collegeName || "Unassigned College";

    if (status === "PENDING") {
        card.appendChild(feedback);
        const info = `Your affiliation with ${collegeLabel} is awaiting College Admin approval. Once approved, you can post tasks, apply, and collaborate.`;
        card.appendChild(el("p", "card-meta", info));
        const cleanNote = sanitizeVerificationNote(user.verificationNote);
        if (cleanNote) {
            card.appendChild(el("p", "form-hint", `Reviewer note: ${cleanNote}`));
        }
    } else if (status === "REJECTED" || status === "REVOKED") {
        card.appendChild(feedback);
        const cleanRevocation = sanitizeVerificationNote(user.revocationReason);
        const cleanNote = sanitizeVerificationNote(user.verificationNote);
        const reason = cleanRevocation || cleanNote || "Your previous verification is no longer active.";
        card.appendChild(el("p", "card-meta", `College affiliation (${collegeLabel}) is ${status.toLowerCase()}: ${reason}`));

        const reapplyForm = el("form", "otp-row");
        const select = el("select", "form-control");
        select.required = true;
        select.setAttribute("aria-label", "Select active college");
        const loadingOpt = el("option", null, "Loading active colleges...");
        loadingOpt.value = "";
        select.appendChild(loadingOpt);

        const applyBtn = el("button", "btn btn-primary btn-sm", "Request College Verification");
        applyBtn.type = "submit";
        applyBtn.disabled = true;

        reapplyForm.appendChild(select);
        reapplyForm.appendChild(applyBtn);
        card.appendChild(reapplyForm);

        reapplyForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            if (!select.value) {
                showCardFeedback("error", "Please select an active college.");
                return;
            }
            applyBtn.disabled = true;
            try {
                const { ok, payload } = await apiRequest("/api/v1/student/college-verification/request", {
                    method: "POST",
                    body: { collegeId: Number(select.value) }
                });
                if (!ok || !payload.success) {
                    showCardFeedback("error", payload.message || "Could not submit college verification request.");
                    return;
                }
                showPageAlert("success", payload.message || "Verification request submitted.");
                if (typeof onStateChanged === "function") {
                    await onStateChanged();
                } else {
                    window.location.reload();
                }
            } finally {
                applyBtn.disabled = false;
            }
        });

        const collegesRes = await apiRequest("/api/v1/colleges");
        select.replaceChildren();
        const placeholder = el("option", null, "-- Select an active college --");
        placeholder.value = "";
        select.appendChild(placeholder);
        if (collegesRes.ok && collegesRes.payload.success && Array.isArray(collegesRes.payload.data)) {
            for (const c of collegesRes.payload.data) {
                const opt = el("option", null, `${c.name} (${c.city}, ${c.state})`);
                opt.value = String(c.id);
                select.appendChild(opt);
            }
            applyBtn.disabled = collegesRes.payload.data.length === 0;
        }
    }

    containerEl.replaceChildren(card);
}

function isStrongPassword(password) {
    if (!password || password.length < 8 || password.length > 72 || /\s/.test(password)) {
        return false;
    }
    return /[A-Z]/.test(password)
        && /[a-z]/.test(password)
        && /[0-9]/.test(password)
        && /[^A-Za-z0-9\s]/.test(password);
}

export function wireChangePasswordForm({
    formId = "change-password-form",
    bodyId = "change-password-body",
    toggleBtnId = "toggle-change-password-btn",
    cancelBtnId = "cancel-change-password-btn",
    alertId = "change-password-alert",
    currentInputId = "cp-current-password",
    newInputId = "cp-new-password",
    confirmInputId = "cp-confirm-password",
    submitBtnId = "change-password-submit"
} = {}) {
    const form = document.getElementById(formId);
    if (!form) {
        return;
    }
    const bodyEl = document.getElementById(bodyId);
    const toggleBtn = document.getElementById(toggleBtnId);
    const cancelBtn = document.getElementById(cancelBtnId);
    const submitBtn = document.getElementById(submitBtnId);
    let isSubmitting = false;

    const showLocalAlert = (type, message) => {
        if (!message) {
            clearPageAlert(alertId);
            return;
        }
        showPageAlert(type, message, alertId);
    };

    const resetPasswordInputsAndToggles = () => {
        form.reset();
        for (const btn of form.querySelectorAll("[data-toggle-password]")) {
            const targetId = btn.getAttribute("data-toggle-password");
            const input = targetId ? document.getElementById(targetId) : null;
            if (input) input.type = "password";
            btn.setAttribute("aria-pressed", "false");
            btn.textContent = "Show";
        }
    };

    const setExpanded = (expanded, { clearAlert = false } = {}) => {
        if (!bodyEl) return;
        bodyEl.classList.toggle("hidden", !expanded);
        if (toggleBtn) {
            toggleBtn.setAttribute("aria-expanded", String(expanded));
            toggleBtn.classList.toggle("hidden", expanded);
        }
        if (!expanded) {
            resetPasswordInputsAndToggles();
        } else {
            document.getElementById(currentInputId)?.focus();
        }
        if (clearAlert) {
            showLocalAlert(null, "");
        }
    };

    for (const btn of form.querySelectorAll("[data-toggle-password]")) {
        btn.addEventListener("click", () => {
            const targetId = btn.getAttribute("data-toggle-password");
            const input = targetId ? document.getElementById(targetId) : null;
            if (!input) return;
            const nextVisible = input.type === "password";
            input.type = nextVisible ? "text" : "password";
            btn.setAttribute("aria-pressed", String(nextVisible));
            btn.textContent = nextVisible ? "Hide" : "Show";
        });
    }

    toggleBtn?.addEventListener("click", () => setExpanded(true, { clearAlert: true }));
    cancelBtn?.addEventListener("click", () => setExpanded(false, { clearAlert: true }));

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (isSubmitting) return;
        showLocalAlert(null, "");

        const currentPassword = document.getElementById(currentInputId)?.value || "";
        const newPassword = document.getElementById(newInputId)?.value || "";
        const confirmPassword = document.getElementById(confirmInputId)?.value || "";

        if (!currentPassword) {
            showLocalAlert("error", "Please enter your current password.");
            return;
        }
        if (!isStrongPassword(newPassword)) {
            showLocalAlert("error", "New password must be 8–72 characters with uppercase, lowercase, a digit, and a special character (no spaces).");
            return;
        }
        if (newPassword !== confirmPassword) {
            showLocalAlert("error", "New password and confirmation do not match.");
            return;
        }
        if (newPassword === currentPassword) {
            showLocalAlert("error", "New password must be different from your current password.");
            return;
        }

        isSubmitting = true;
        if (submitBtn) {
            submitBtn.disabled = true;
            submitBtn.textContent = "Updating...";
        }
        try {
            const { ok, payload } = await apiRequest("/api/v1/auth/change-password", {
                method: "POST",
                body: { currentPassword, newPassword }
            });
            if (!ok || !payload.success) {
                const firstFieldError = payload?.errors && typeof payload.errors === "object"
                    ? Object.values(payload.errors)[0]
                    : null;
                showLocalAlert("error", firstFieldError || payload?.message || "Could not update password.");
                return;
            }
            setExpanded(false);
            showLocalAlert("success", payload.message || "Password updated successfully.");
        } finally {
            isSubmitting = false;
            if (submitBtn) {
                submitBtn.disabled = false;
                submitBtn.textContent = "Update Password";
            }
        }
    });
}
