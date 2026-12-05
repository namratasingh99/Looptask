import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, showPageAlert, statusPill } from "./app-shell.js";

let currentPage = 0;

async function populateFilters() {
    const [skillsRes, collegesRes] = await Promise.all([
        apiRequest("/api/v1/skills"),
        apiRequest("/api/v1/colleges")
    ]);

    const skillSelect = document.getElementById("filter-skill");
    if (skillsRes.ok && skillsRes.payload.success) {
        for (const skill of skillsRes.payload.data) {
            const opt = el("option", null, `${skill.name} (${skill.category})`);
            opt.value = String(skill.id);
            skillSelect.appendChild(opt);
        }
    }

    const collegeSelect = document.getElementById("filter-college");
    if (collegesRes.ok && collegesRes.payload.success) {
        for (const c of collegesRes.payload.data) {
            const opt = el("option", null, c.name);
            opt.value = String(c.id);
            collegeSelect.appendChild(opt);
        }
    }
}

async function loadTasks(page = 0) {
    currentPage = page;
    const params = new URLSearchParams();
    const q = document.getElementById("filter-q").value.trim();
    const category = document.getElementById("filter-category").value;
    const skillId = document.getElementById("filter-skill").value;
    const collegeId = document.getElementById("filter-college").value;
    const minBudget = document.getElementById("filter-min-budget").value;
    const sort = document.getElementById("filter-sort").value;

    if (q) params.set("q", q);
    if (category) params.set("category", category);
    if (skillId) params.set("skillId", skillId);
    if (collegeId) params.set("collegeId", collegeId);
    if (minBudget) params.set("minBudget", minBudget);
    if (sort) params.set("sort", sort);
    params.set("page", String(page));
    params.set("size", "12");

    const { ok, payload } = await apiRequest(`/api/v1/tasks?${params.toString()}`);
    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Unable to fetch tasks.");
        return;
    }

    renderTasks(payload.data);
}

function renderTasks(pageData) {
    const grid = document.getElementById("tasks-grid");
    const pagination = document.getElementById("tasks-pagination");
    grid.replaceChildren();
    pagination.replaceChildren();

    const items = pageData.items || [];
    if (items.length === 0) {
        grid.appendChild(el("div", "empty-state", "No matching open tasks found. Adjust your filters or post a new task."));
        return;
    }

    for (const task of items) {
        const card = el("article", "market-card");
        const body = el("div");

        const top = el("div", "card-top");
        const title = el("h2", "card-title");
        const link = el("a", null, task.title);
        link.href = `/pages/task-detail.html?id=${task.id}`;
        title.appendChild(link);
        top.appendChild(title);
        top.appendChild(statusPill(task.visibility === "MY_COLLEGE" ? "MY_COLLEGE" : task.category));
        body.appendChild(top);

        const budgetText = formatMoney(task.budgetMin, task.currency)
            + (task.budgetMax ? ` - ${formatMoney(task.budgetMax, task.currency)}` : "")
            + (task.taskType === "HOURLY" ? " / hr" : " (Fixed)");
        body.appendChild(el("p", "card-meta", `${task.creatorName} · ${task.collegeName} · ${budgetText}`));
        body.appendChild(el("p", "card-desc", task.description));

        if (task.skills && task.skills.length > 0) {
            const chipRow = el("div", "chip-row");
            for (const skill of task.skills) {
                chipRow.appendChild(el("span", "skill-chip", skill.name));
            }
            body.appendChild(chipRow);
        }
        card.appendChild(body);

        const footer = el("div", "card-footer");
        const deadlineText = task.deadline ? `Due ${formatDate(task.deadline)}` : "Flexible deadline";
        footer.appendChild(el("span", "card-meta", `${deadlineText} · ${task.applicationCount} applicant(s)`));
        const btn = el("a", "btn btn-primary btn-sm", "View & Apply");
        btn.href = `/pages/task-detail.html?id=${task.id}`;
        footer.appendChild(btn);
        card.appendChild(footer);

        grid.appendChild(card);
    }

    pagination.appendChild(el("span", "card-meta",
        `Page ${pageData.page + 1} of ${Math.max(pageData.totalPages, 1)} (${pageData.totalElements} tasks)`));
    const btns = el("div", "inline-actions");
    const prev = el("button", "btn btn-secondary btn-sm", "Previous");
    prev.type = "button";
    prev.disabled = currentPage <= 0;
    prev.addEventListener("click", () => loadTasks(currentPage - 1));

    const next = el("button", "btn btn-secondary btn-sm", "Next");
    next.type = "button";
    next.disabled = !pageData.hasNext;
    next.addEventListener("click", () => loadTasks(currentPage + 1));

    btns.append(prev, next);
    pagination.appendChild(btns);
}

async function init() {
    const user = await initAppShell();
    if (!user) {
        return;
    }
    await populateFilters();
    document.getElementById("tasks-filter-form").addEventListener("submit", (e) => {
        e.preventDefault();
        loadTasks(0);
    });
    document.getElementById("reset-filters-btn").addEventListener("click", () => {
        document.getElementById("tasks-filter-form").reset();
        loadTasks(0);
    });
    await loadTasks(0);
}

init();
