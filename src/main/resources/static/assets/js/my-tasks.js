import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, showPageAlert, statusPill } from "./app-shell.js";

let activeStatus = "";

async function loadMyTasks() {
    const query = activeStatus ? `?status=${encodeURIComponent(activeStatus)}&size=30` : "?size=30";
    const { ok, payload } = await apiRequest(`/api/v1/student/tasks${query}`);
    const list = document.getElementById("my-tasks-list");
    list.replaceChildren();

    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Failed to load your tasks.");
        return;
    }

    const items = payload.data?.items || [];
    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", "No tasks found in this status."));
        return;
    }

    for (const task of items) {
        const card = el("article", "market-card");
        const body = el("div");
        const top = el("div", "card-top");
        const title = el("h2", "card-title");
        const a = el("a", null, task.title);
        a.href = `/pages/task-detail.html?id=${task.id}`;
        title.appendChild(a);
        top.append(title, statusPill(task.status));
        body.appendChild(top);

        body.appendChild(el("p", "card-meta",
            `${task.category} · ${formatMoney(task.budgetMin)}`
            + (task.budgetMax ? ` - ${formatMoney(task.budgetMax)}` : "")
            + ` · ${task.visibility} · ${task.applicationCount} applicant(s)`));
        body.appendChild(el("p", "card-desc", task.description));
        body.appendChild(el("p", "card-meta", `Created ${formatDate(task.createdAt)}`));
        card.appendChild(body);

        const footer = el("div", "card-footer");
        const openBtn = el("a", "btn btn-primary btn-sm", "Manage & Applicants");
        openBtn.href = `/pages/task-detail.html?id=${task.id}`;
        footer.appendChild(openBtn);

        const actionRow = el("div", "inline-actions");
        if (task.status === "OPEN") {
            const editBtn = el("a", "btn btn-secondary btn-sm", "Edit");
            editBtn.href = `/pages/post-task.html?editId=${task.id}`;
            actionRow.appendChild(editBtn);

            if (task.applicationCount === 0) {
                const delBtn = el("button", "btn btn-danger btn-sm", "Delete");
                delBtn.type = "button";
                delBtn.addEventListener("click", async () => {
                    const res = await apiRequest(`/api/v1/tasks/${task.id}`, { method: "DELETE" });
                    showPageAlert(res.ok ? "info" : "error", res.payload.message);
                    if (res.ok) loadMyTasks();
                });
                actionRow.appendChild(delBtn);
            } else {
                const closeBtn = el("button", "btn btn-secondary btn-sm", "Close");
                closeBtn.type = "button";
                closeBtn.addEventListener("click", async () => {
                    const res = await apiRequest(`/api/v1/tasks/${task.id}/close`, { method: "POST" });
                    showPageAlert(res.ok ? "info" : "error", res.payload.message);
                    if (res.ok) loadMyTasks();
                });
                actionRow.appendChild(closeBtn);
            }
        }
        footer.appendChild(actionRow);
        card.appendChild(footer);
        list.appendChild(card);
    }
}

async function init() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) return;

    document.getElementById("my-tasks-tabs").addEventListener("click", (e) => {
        const btn = e.target.closest(".tab-btn");
        if (!btn) return;
        document.querySelectorAll("#my-tasks-tabs .tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        activeStatus = btn.dataset.status || "";
        loadMyTasks();
    });

    await loadMyTasks();
}

init();
