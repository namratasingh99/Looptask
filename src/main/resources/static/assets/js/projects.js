import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, paymentStatusPill, showPageAlert, statusPill } from "./app-shell.js";

let currentUser = null;
let roleFilter = "all";

async function loadProjects() {
    const status = document.getElementById("project-status-filter").value;
    const params = new URLSearchParams({ role: roleFilter, size: "30" });
    if (status) params.set("status", status);

    const { ok, payload } = await apiRequest(`/api/v1/student/projects?${params.toString()}`);
    const grid = document.getElementById("projects-grid");
    grid.replaceChildren();

    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Unable to fetch projects.");
        return;
    }

    const items = payload.data?.items || [];
    if (items.length === 0) {
        grid.appendChild(el("div", "empty-state", "No projects match the selected filter."));
        return;
    }

    for (const p of items) {
        const card = el("article", "market-card");
        const body = el("div");
        const top = el("div", "card-top");
        const title = el("h2", "card-title");
        const a = el("a", null, p.title);
        a.href = `/pages/project-detail.html?id=${p.id}`;
        title.appendChild(a);
        top.append(title, statusPill(p.status));
        body.appendChild(top);

        const myRole = currentUser.userId === p.creatorUserId ? "Creator (Payer)" : "Freelancer (Recipient)";
        body.appendChild(el("p", "card-meta",
            `Your role: ${myRole} · Payer: ${p.creatorName} · Recipient: ${p.freelancerName}`));
        body.appendChild(el("p", "card-meta",
            `Agreed: ${formatMoney(p.agreedAmount)} · Paid: ${formatMoney(p.paidAmount ?? 0)} · Progress: ${p.progressPercentage}%`));
        const payMeta = el("div", "inline-actions");
        payMeta.appendChild(paymentStatusPill(p.paymentStatus));
        body.appendChild(payMeta);

        const prog = el("progress", "progress-native");
        prog.max = 100;
        prog.value = p.progressPercentage;
        body.appendChild(prog);

        if (p.progressNote) {
            body.appendChild(el("p", "card-desc", p.progressNote));
        }
        card.appendChild(body);

        const footer = el("div", "card-footer");
        footer.appendChild(el("span", "card-meta",
            p.deadline ? `Due ${formatDate(p.deadline)}` : `Updated ${formatDate(p.updatedAt)}`));
        const openBtn = el("a", "btn btn-primary btn-sm", "Open Workspace");
        openBtn.href = `/pages/project-detail.html?id=${p.id}`;
        footer.appendChild(openBtn);
        card.appendChild(footer);

        grid.appendChild(card);
    }
}

async function init() {
    currentUser = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!currentUser) return;

    document.getElementById("project-role-tabs").addEventListener("click", (e) => {
        const btn = e.target.closest(".tab-btn");
        if (!btn) return;
        document.querySelectorAll("#project-role-tabs .tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        roleFilter = btn.dataset.role || "all";
        loadProjects();
    });
    document.getElementById("project-status-filter").addEventListener("change", loadProjects);

    await loadProjects();
}

init();
