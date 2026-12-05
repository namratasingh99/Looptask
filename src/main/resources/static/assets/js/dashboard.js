import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, paymentStatusPill, renderVerificationCenter, showPageAlert, statusPill } from "./app-shell.js";

function renderStat(label, value, sub) {
    const card = el("div", "stat-card");
    card.appendChild(el("div", "stat-label", label));
    card.appendChild(el("div", "stat-value", value));
    if (sub) {
        card.appendChild(el("div", "stat-sub", sub));
    }
    return card;
}

function renderRecentTasks(tasks) {
    const container = document.getElementById("recent-tasks-list");
    container.replaceChildren();
    if (!tasks || tasks.length === 0) {
        container.appendChild(el("div", "empty-state", "No open tasks visible yet. Post the first campus task!"));
        return;
    }
    for (const task of tasks) {
        const card = el("div", "market-card");
        const top = el("div", "card-top");
        const title = el("h3", "card-title");
        const a = el("a", null, task.title);
        a.href = `/pages/task-detail.html?id=${task.id}`;
        title.appendChild(a);
        top.appendChild(title);
        top.appendChild(statusPill(task.visibility));
        card.appendChild(top);

        card.appendChild(el("p", "card-meta",
            `${task.creatorName} · ${task.collegeName} · ${formatMoney(task.budgetMin, task.currency)}`
            + (task.budgetMax ? ` - ${formatMoney(task.budgetMax, task.currency)}` : "")));

        const footer = el("div", "card-footer");
        footer.appendChild(el("span", "card-meta", `${task.applicationCount} applicant(s)`));
        const viewBtn = el("a", "btn btn-secondary btn-sm", "Open");
        viewBtn.href = `/pages/task-detail.html?id=${task.id}`;
        footer.appendChild(viewBtn);
        card.appendChild(footer);
        container.appendChild(card);
    }
}

function renderRecentProjects(projects) {
    const container = document.getElementById("recent-projects-list");
    container.replaceChildren();
    if (!projects || projects.length === 0) {
        container.appendChild(el("div", "empty-state", "No active or past projects yet. Apply to a task or accept an applicant."));
        return;
    }
    for (const project of projects) {
        const card = el("div", "market-card");
        const top = el("div", "card-top");
        const title = el("h3", "card-title");
        const a = el("a", null, project.title);
        a.href = `/pages/project-detail.html?id=${project.id}`;
        title.appendChild(a);
        top.appendChild(title);
        top.appendChild(statusPill(project.status));
        card.appendChild(top);

        card.appendChild(el("p", "card-meta",
            `Payer: ${project.creatorName} · Recipient: ${project.freelancerName} · Progress: ${project.progressPercentage}%`));
        const payWrap = el("div", "inline-actions");
        payWrap.appendChild(paymentStatusPill(project.paymentStatus));
        card.appendChild(payWrap);

        const footer = el("div", "card-footer");
        footer.appendChild(el("span", "card-meta",
            `Agreed: ${formatMoney(project.agreedAmount)} · Paid: ${formatMoney(project.paidAmount ?? 0)} · Updated ${formatDate(project.updatedAt)}`));
        const openBtn = el("a", "btn btn-primary btn-sm", "Workspace");
        openBtn.href = `/pages/project-detail.html?id=${project.id}`;
        footer.appendChild(openBtn);
        card.appendChild(footer);
        container.appendChild(card);
    }
}

async function loadDashboard() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) {
        return;
    }

    await renderVerificationCenter(
        document.getElementById("verification-center"),
        user,
        loadDashboard
    );

    const { ok, payload } = await apiRequest("/api/v1/student/dashboard");
    if (!ok || !payload.success || !payload.data) {
        showPageAlert("error", payload.message || "Failed to load student dashboard.");
        return;
    }

    const d = payload.data;
    document.getElementById("welcome-heading").textContent = `Welcome back, ${d.fullName}`;
    document.getElementById("welcome-subtitle").textContent =
        `${d.collegeName || "Unassigned College"} · Verification: ${d.collegeVerificationStatus}`;

    const stats = document.getElementById("dashboard-stats");
    stats.replaceChildren(
        renderStat("Posted Tasks", String(d.postedTasksCount), `${d.openPostedTasksCount} open`),
        renderStat("Pending Applications", String(d.pendingApplicationsCount), `${d.acceptedApplicationsCount} accepted`),
        renderStat("Active Projects", String(d.activeProjectsCount), `${d.completedProjectsCount} completed`),
        renderStat("Profile Completion", `${d.profileCompletionPercentage}%`, "Complete to stand out"),
        renderStat("Average Rating", d.reviewCount > 0 ? `${d.averageRating} / 5` : "No ratings", `${d.reviewCount} review(s)`)
    );

    renderRecentTasks(d.recentOpenTasks);
    renderRecentProjects(d.recentActiveProjects);
}

loadDashboard();
