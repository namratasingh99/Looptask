import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, renderVerificationCenter, showPageAlert } from "./app-shell.js";

function renderNavActionsForUser(user) {
    const navActions = document.getElementById("nav-actions");
    if (!navActions) {
        return;
    }
    const items = [];

    const howLink = el("a", "btn btn-secondary btn-sm", "How It Works");
    howLink.href = "#how-it-works";
    items.push(howLink);

    const featLink = el("a", "btn btn-secondary btn-sm", "Featured Tasks");
    featLink.href = "#featured-tasks";
    items.push(featLink);

    if (!user) {
        const login = el("a", "btn btn-secondary btn-sm", "Log In");
        login.href = "/pages/login.html";
        const register = el("a", "btn btn-primary btn-sm", "Get Started");
        register.href = "/pages/register.html";
        items.push(login, register);
        navActions.replaceChildren(...items);
        return;
    }

    items.push(el("span", "badge", `${user.fullName} · ${user.role.replaceAll("_", " ")}`));

    const workspaceLink = el("a", "btn btn-primary btn-sm", "Open Workspace");
    if (user.role === "COLLEGE_ADMIN") {
        workspaceLink.href = "/pages/college-admin.html";
        workspaceLink.textContent = "College Admin Console";
    } else if (user.role === "SUPER_ADMIN") {
        workspaceLink.href = "/pages/super-admin.html";
        workspaceLink.textContent = "Super Admin Console";
    } else {
        workspaceLink.href = "/pages/dashboard.html";
        workspaceLink.textContent = "Student Home";
    }
    items.push(workspaceLink);

    const logoutBtn = el("button", "btn btn-secondary btn-sm", "Log Out");
    logoutBtn.type = "button";
    logoutBtn.addEventListener("click", async () => {
        logoutBtn.disabled = true;
        await apiRequest("/api/v1/auth/logout", { method: "POST" });
        window.location.reload();
    });
    items.push(logoutBtn);
    navActions.replaceChildren(...items);
}

function updateHeroCtasForUser(user) {
    if (!user) {
        return;
    }
    const primary = document.getElementById("hero-cta-primary");
    const secondary = document.getElementById("hero-cta-secondary");
    if (!primary || !secondary) {
        return;
    }
    if (user.role === "STUDENT") {
        primary.href = "/pages/dashboard.html";
        primary.textContent = "Go to Student Home";
        secondary.href = "/pages/tasks.html";
        secondary.textContent = "Browse All Tasks";
    } else if (user.role === "COLLEGE_ADMIN") {
        primary.href = "/pages/college-admin.html";
        primary.textContent = "Open College Admin Console";
    } else if (user.role === "SUPER_ADMIN") {
        primary.href = "/pages/super-admin.html";
        primary.textContent = "Open Super Admin Console";
    }
}

function renderFeaturedTasks(tasks, isSignedIn) {
    const grid = document.getElementById("featured-tasks-grid");
    if (!grid) {
        return;
    }
    grid.replaceChildren();
    if (!Array.isArray(tasks) || tasks.length === 0) {
        grid.appendChild(el("div", "empty-state", "No public tasks listed right now. Register with your college email to post the first opportunity!"));
        return;
    }

    for (const task of tasks) {
        const card = el("article", "market-card");
        const top = el("div", "card-top");
        const left = el("div");
        left.appendChild(el("h3", "card-title", task.title));
        left.appendChild(el("p", "card-meta", `${task.collegeName} · ${String(task.category || "").replaceAll("_", " ")}`));
        top.appendChild(left);
        top.appendChild(el("span", "pill", String(task.taskType || "").replaceAll("_", " ")));
        card.appendChild(top);

        if (Array.isArray(task.skills) && task.skills.length > 0) {
            const chipRow = el("div", "chip-row");
            for (const s of task.skills.slice(0, 5)) {
                chipRow.appendChild(el("span", "skill-chip", s.name));
            }
            card.appendChild(chipRow);
        }

        const budgetText = task.budgetMax
            ? `${formatMoney(task.budgetMin, task.currency)} - ${formatMoney(task.budgetMax, task.currency)}`
            : formatMoney(task.budgetMin, task.currency);

        const meta = el("p", "card-meta",
            `Budget: ${budgetText} · Deadline: ${formatDate(task.deadline)} · ${task.applicationCount} applicant(s)`);
        card.appendChild(meta);

        const footer = el("div", "card-footer");
        const cta = el("a", "btn btn-secondary btn-sm", isSignedIn ? "View Task" : "Sign In to Apply");
        cta.href = isSignedIn ? `/pages/task-detail.html?id=${task.id}` : "/pages/login.html";
        footer.appendChild(cta);
        card.appendChild(footer);
        grid.appendChild(card);
    }
}

async function initSessionBanner() {
    const sessionArea = document.getElementById("session-area");
    const summaryEl = document.getElementById("session-summary");
    const verificationContainer = document.getElementById("verification-center-home");

    const { ok, payload } = await apiRequest("/api/v1/auth/me");
    const user = ok && payload.success && payload.data ? payload.data : null;

    renderNavActionsForUser(user);
    updateHeroCtasForUser(user);

    if (!user) {
        sessionArea.classList.add("hidden");
        return null;
    }

    sessionArea.classList.remove("hidden");
    const collegeText = user.collegeName ? ` · ${user.collegeName}` : "";
    const statusText = user.role === "STUDENT" ? ` · Affiliation: ${user.collegeVerificationStatus}` : "";
    summaryEl.textContent = `Signed in as ${user.fullName} (${user.email})${collegeText}${statusText}`;

    if (user.role === "STUDENT") {
        await renderVerificationCenter(verificationContainer, user, async () => {
            await initSessionBanner();
        });
    } else {
        verificationContainer.classList.add("hidden");
    }
    return user;
}

async function loadFeaturedTasks(isSignedIn) {
    const { ok, payload } = await apiRequest("/api/v1/tasks/featured");
    if (!ok || !payload.success) {
        renderFeaturedTasks([], isSignedIn);
        return;
    }
    renderFeaturedTasks(payload.data, isSignedIn);
}

async function initHome() {
    const user = await initSessionBanner();
    const browseLink = document.getElementById("featured-browse-link");
    if (browseLink && !user) {
        browseLink.href = "/pages/login.html";
        browseLink.textContent = "Log In to Browse All Tasks";
    }
    await loadFeaturedTasks(Boolean(user));
}

initHome().catch(() => {
    showPageAlert("error", "Unable to load landing page data right now.");
});
