import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, showPageAlert, statusPill } from "./app-shell.js";

let activeStatus = "";

async function loadApplications() {
    const query = activeStatus ? `?status=${encodeURIComponent(activeStatus)}&size=30` : "?size=30";
    const { ok, payload } = await apiRequest(`/api/v1/student/applications${query}`);
    const list = document.getElementById("my-apps-list");
    list.replaceChildren();

    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Failed to load applications.");
        return;
    }

    const items = payload.data?.items || [];
    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", "No applications found here yet."));
        return;
    }

    for (const app of items) {
        const card = el("article", "market-card");
        const body = el("div");
        const top = el("div", "card-top");
        const title = el("h2", "card-title");
        const link = el("a", null, app.taskTitle);
        link.href = `/pages/task-detail.html?id=${app.taskId}`;
        title.appendChild(link);
        top.append(title, statusPill(app.status));
        body.appendChild(top);

        body.appendChild(el("p", "card-meta",
            `Proposed: ${formatMoney(app.proposedAmount)} · Est. ${app.estimatedDays || "-"} day(s) · Applied ${formatDate(app.createdAt)}`));
        body.appendChild(el("p", "card-desc", app.coverLetter));
        if (app.decisionNote) {
            body.appendChild(el("p", "card-meta", `Note: ${app.decisionNote}`));
        }
        card.appendChild(body);

        const footer = el("div", "card-footer");
        const taskBtn = el("a", "btn btn-secondary btn-sm", "View Task");
        taskBtn.href = `/pages/task-detail.html?id=${app.taskId}`;
        footer.appendChild(taskBtn);

        if (app.status === "PENDING") {
            const withdrawBtn = el("button", "btn btn-danger btn-sm", "Withdraw");
            withdrawBtn.type = "button";
            withdrawBtn.addEventListener("click", async () => {
                withdrawBtn.disabled = true;
                const res = await apiRequest(`/api/v1/applications/${app.id}/withdraw`, { method: "POST" });
                showPageAlert(res.ok ? "info" : "error", res.payload.message);
                if (res.ok) loadApplications();
                else withdrawBtn.disabled = false;
            });
            footer.appendChild(withdrawBtn);
        } else if (app.status === "ACCEPTED") {
            const projLink = el("a", "btn btn-primary btn-sm", "Open Projects");
            projLink.href = "/pages/projects.html";
            footer.appendChild(projLink);
        }

        card.appendChild(footer);
        list.appendChild(card);
    }
}

async function init() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) return;

    document.getElementById("apps-tabs").addEventListener("click", (e) => {
        const btn = e.target.closest(".tab-btn");
        if (!btn) return;
        document.querySelectorAll("#apps-tabs .tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        activeStatus = btn.dataset.status || "";
        loadApplications();
    });

    await loadApplications();
}

init();
