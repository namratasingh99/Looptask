import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, safeExternalLink, showPageAlert, statusPill } from "./app-shell.js";

let currentUser = null;
let currentTask = null;

async function startConversation(recipientUserId, taskId) {
    const { ok, payload } = await apiRequest("/api/v1/conversations", {
        method: "POST",
        body: { recipientUserId, taskId }
    });
    if (ok && payload.success && payload.data) {
        window.location.href = `/pages/messages.html?conversationId=${payload.data.id}`;
    } else {
        showPageAlert("error", payload.message || "Could not open conversation.");
    }
}

async function loadApplications(taskId) {
    const panel = document.getElementById("creator-applications-panel");
    const list = document.getElementById("applications-list");
    panel.classList.remove("hidden");
    list.replaceChildren(el("p", "card-meta", "Loading applications..."));

    const { ok, payload } = await apiRequest(`/api/v1/tasks/${taskId}/applications`);
    list.replaceChildren();
    if (!ok || !payload.success) {
        list.appendChild(el("div", "empty-state", payload.message || "Could not load applications."));
        return;
    }

    const items = payload.data?.items || [];
    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", "No applications received yet."));
        return;
    }

    for (const app of items) {
        const card = el("div", "market-card");
        const top = el("div", "card-top");
        const title = el("h3", "card-title");
        const profileLink = el("a", null, `${app.applicantName} (${app.applicantCollegeName})`);
        profileLink.href = `/pages/student-profile.html?id=${app.applicantUserId}`;
        title.appendChild(profileLink);
        top.appendChild(title);
        top.appendChild(statusPill(app.status));
        card.appendChild(top);

        card.appendChild(el("p", "card-meta",
            `Quote: ${formatMoney(app.proposedAmount)} · Est. ${app.estimatedDays || "-"} day(s) · Applied ${formatDate(app.createdAt)}`));
        card.appendChild(el("p", null, app.coverLetter));
        if (app.portfolioNote) {
            card.appendChild(el("p", "card-meta", `Portfolio Note: ${app.portfolioNote}`));
        }
        if (app.decisionNote) {
            card.appendChild(el("p", "card-meta", `Decision Note: ${app.decisionNote}`));
        }

        const footer = el("div", "card-footer");
        const msgBtn = el("button", "btn btn-secondary btn-sm", "Message Applicant");
        msgBtn.type = "button";
        msgBtn.addEventListener("click", () => startConversation(app.applicantUserId, currentTask.id));
        footer.appendChild(msgBtn);

        if (app.status === "PENDING" && currentTask.status === "OPEN") {
            const actionRow = el("div", "inline-actions");
            const acceptBtn = el("button", "btn btn-primary btn-sm", "Accept & Start Project");
            acceptBtn.type = "button";
            acceptBtn.addEventListener("click", async () => {
                acceptBtn.disabled = true;
                const res = await apiRequest(`/api/v1/applications/${app.id}/accept`, {
                    method: "POST",
                    body: { decisionNote: "Accepted via task console." }
                });
                if (res.ok && res.payload.success && res.payload.data?.project) {
                    window.location.href = `/pages/project-detail.html?id=${res.payload.data.project.id}`;
                    return;
                }
                showPageAlert("error", res.payload.message || "Failed to accept application.");
                acceptBtn.disabled = false;
            });

            const rejectBtn = el("button", "btn btn-danger btn-sm", "Reject");
            rejectBtn.type = "button";
            rejectBtn.addEventListener("click", async () => {
                rejectBtn.disabled = true;
                const res = await apiRequest(`/api/v1/applications/${app.id}/reject`, {
                    method: "POST",
                    body: { decisionNote: "Not selected." }
                });
                if (res.ok && res.payload.success) {
                    showPageAlert("info", "Application rejected.");
                    await loadApplications(taskId);
                } else {
                    showPageAlert("error", res.payload.message || "Could not reject application.");
                    rejectBtn.disabled = false;
                }
            });
            actionRow.append(acceptBtn, rejectBtn);
            footer.appendChild(actionRow);
        }

        card.appendChild(footer);
        list.appendChild(card);
    }
}

async function init() {
    currentUser = await initAppShell();
    if (!currentUser) {
        return;
    }

    const params = new URLSearchParams(window.location.search);
    const taskId = Number(params.get("id"));
    if (!taskId) {
        showPageAlert("error", "Missing task ID.");
        return;
    }

    const { ok, payload } = await apiRequest(`/api/v1/tasks/${taskId}`);
    if (!ok || !payload.success || !payload.data) {
        showPageAlert("error", payload.message || "Unable to load task.");
        return;
    }

    currentTask = payload.data;
    document.getElementById("task-title").textContent = currentTask.title;
    const budgetText = formatMoney(currentTask.budgetMin, currentTask.currency)
        + (currentTask.budgetMax ? ` - ${formatMoney(currentTask.budgetMax, currentTask.currency)}` : "");
    document.getElementById("task-meta").textContent =
        `Posted by ${currentTask.creatorName} (${currentTask.collegeName}) · Budget: ${budgetText} · `
        + (currentTask.deadline ? `Deadline: ${formatDate(currentTask.deadline)}` : "Flexible deadline");

    const pills = document.getElementById("task-pills");
    pills.replaceChildren(
        statusPill(currentTask.status),
        statusPill(currentTask.visibility),
        el("span", "skill-chip", currentTask.category),
        el("span", "skill-chip", currentTask.taskType)
    );

    document.getElementById("task-description").textContent = currentTask.description;

    const skillsEl = document.getElementById("task-skills");
    skillsEl.replaceChildren();
    for (const s of currentTask.skills || []) {
        skillsEl.appendChild(el("span", "skill-chip", s.name));
    }

    const attachEl = document.getElementById("task-attachment");
    attachEl.replaceChildren();
    if (currentTask.attachmentUrl) {
        const link = safeExternalLink(currentTask.attachmentUrl, "View Reference Brief / Attachment");
        if (link) {
            attachEl.appendChild(link);
        }
    }

    const actions = document.getElementById("task-actions");
    const creatorBtn = el("a", "btn btn-secondary", "Creator Profile");
    creatorBtn.href = `/pages/student-profile.html?id=${currentTask.creatorUserId}`;
    actions.appendChild(creatorBtn);

    const loggedInUserId = currentUser.id ?? currentUser.userId;
    const isOwner = loggedInUserId !== null && loggedInUserId !== undefined
        && Number(loggedInUserId) === Number(currentTask.creatorUserId);
    const applyPanel = document.getElementById("apply-panel");
    const ownerApplyNotice = document.getElementById("owner-apply-notice");

    if (isOwner) {
        if (applyPanel) {
            applyPanel.classList.add("hidden");
        }
        if (ownerApplyNotice) {
            ownerApplyNotice.textContent = "You cannot apply to your own task.";
            ownerApplyNotice.classList.remove("hidden");
        }
        if (currentTask.status === "OPEN") {
            const editBtn = el("a", "btn btn-secondary", "Edit Task");
            editBtn.href = `/pages/post-task.html?editId=${currentTask.id}`;
            actions.appendChild(editBtn);

            const closeBtn = el("button", "btn btn-danger", "Close Task");
            closeBtn.type = "button";
            closeBtn.addEventListener("click", async () => {
                closeBtn.disabled = true;
                try {
                    const res = await apiRequest(`/api/v1/tasks/${currentTask.id}/close`, { method: "POST" });
                    if (res.ok) {
                        window.location.reload();
                        return;
                    }
                    showPageAlert("error", res.payload.message || "Failed to close task.");
                } finally {
                    closeBtn.disabled = false;
                }
            });
            actions.appendChild(closeBtn);
        }
        await loadApplications(currentTask.id);
    } else if (currentUser.role === "STUDENT") {
        if (ownerApplyNotice) {
            ownerApplyNotice.classList.add("hidden");
        }
        const msgBtn = el("button", "btn btn-secondary", "Message Creator");
        msgBtn.type = "button";
        msgBtn.addEventListener("click", () => startConversation(currentTask.creatorUserId, currentTask.id));
        actions.appendChild(msgBtn);

        if (currentTask.status === "OPEN") {
            applyPanel.classList.remove("hidden");
            const form = document.getElementById("apply-form");
            const applyBtn = document.getElementById("apply-submit-btn");

            if (currentUser.collegeVerificationStatus !== "VERIFIED") {
                const notice = el("div", "alert alert-warn");
                notice.appendChild(document.createTextNode(
                    `Your college verification is ${currentUser.collegeVerificationStatus}. Complete verification to submit an application. `
                ));
                const verifyLink = el("a", "link-btn", "Verify College on Home");
                verifyLink.href = "/pages/dashboard.html";
                notice.appendChild(verifyLink);
                applyPanel.insertBefore(notice, form);
                form.querySelectorAll("input, textarea, button").forEach(ctrl => { ctrl.disabled = true; });
                return;
            }

            document.getElementById("apply-amount").value = String(currentTask.budgetMin || 0);
            form.addEventListener("submit", async (e) => {
                e.preventDefault();
                applyBtn.disabled = true;
                try {
                    const res = await apiRequest(`/api/v1/tasks/${currentTask.id}/applications`, {
                        method: "POST",
                        body: {
                            proposedAmount: Number(document.getElementById("apply-amount").value || 0),
                            estimatedDays: Number(document.getElementById("apply-days").value || 7),
                            coverLetter: document.getElementById("apply-cover").value.trim(),
                            portfolioNote: document.getElementById("apply-portfolio").value.trim() || null
                        }
                    });
                    if (res.ok && res.payload.success) {
                        showPageAlert("success", res.payload.message || "Application submitted!");
                        form.reset();
                    } else {
                        showPageAlert("error", res.payload.message || "Application failed.");
                    }
                } finally {
                    applyBtn.disabled = false;
                }
            });
        }
    }
}

init();
