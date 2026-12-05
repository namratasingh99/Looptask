import { apiRequest } from "./api.js";
import { el, initAppShell, initials, showPageAlert, statusPill } from "./app-shell.js";

let currentPage = 0;

async function populateFilters() {
    const [skillsRes, collegesRes] = await Promise.all([
        apiRequest("/api/v1/skills"),
        apiRequest("/api/v1/colleges")
    ]);
    const skillSel = document.getElementById("student-skill");
    if (skillsRes.ok && skillsRes.payload.success) {
        for (const s of skillsRes.payload.data) {
            const opt = el("option", null, s.name);
            opt.value = String(s.id);
            skillSel.appendChild(opt);
        }
    }
    const colSel = document.getElementById("student-college");
    if (collegesRes.ok && collegesRes.payload.success) {
        for (const c of collegesRes.payload.data) {
            const opt = el("option", null, c.name);
            opt.value = String(c.id);
            colSel.appendChild(opt);
        }
    }
}

async function loadStudents(page = 0) {
    currentPage = page;
    const params = new URLSearchParams();
    const q = document.getElementById("student-q").value.trim();
    const skillId = document.getElementById("student-skill").value;
    const proficiency = document.getElementById("student-proficiency").value;
    const collegeId = document.getElementById("student-college").value;
    const sort = document.getElementById("student-sort").value;
    const verifiedOnly = document.getElementById("student-verified-only").checked;

    if (q) params.set("q", q);
    if (skillId) params.set("skillId", skillId);
    if (proficiency) params.set("proficiency", proficiency);
    if (collegeId) params.set("collegeId", collegeId);
    if (verifiedOnly) params.set("verifiedOnly", "true");
    if (sort) params.set("sort", sort);
    params.set("page", String(page));
    params.set("size", "12");

    const { ok, payload } = await apiRequest(`/api/v1/students?${params.toString()}`);
    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Failed to load student directory.");
        return;
    }
    renderStudents(payload.data);
}

function renderStudents(pageData) {
    const grid = document.getElementById("students-grid");
    const pagination = document.getElementById("students-pagination");
    grid.replaceChildren();
    pagination.replaceChildren();

    const items = pageData.items || [];
    if (items.length === 0) {
        grid.appendChild(el("div", "empty-state", "No public student profiles matched your search."));
        return;
    }

    for (const s of items) {
        const card = el("article", "market-card");
        const top = el("div", "card-top");

        const avatarWrap = el("div", "avatar-wrap");
        if (s.profilePictureUrl && (s.profilePictureUrl.startsWith("https://") || s.profilePictureUrl.startsWith("http://"))) {
            const img = el("img", "avatar-img");
            img.src = s.profilePictureUrl;
            img.alt = s.fullName;
            avatarWrap.appendChild(img);
        } else {
            avatarWrap.appendChild(el("div", "avatar-fallback", initials(s.fullName)));
        }

        const headingWrap = el("div");
        const title = el("h2", "card-title");
        const a = el("a", null, s.fullName);
        a.href = `/pages/student-profile.html?id=${s.userId}`;
        title.appendChild(a);
        headingWrap.appendChild(title);
        headingWrap.appendChild(el("p", "card-meta",
            `${s.collegeName || "College"}${s.course ? ` · ${s.course}` : ""}${s.branch ? ` (${s.branch})` : ""}`));
        avatarWrap.appendChild(headingWrap);
        top.appendChild(avatarWrap);
        top.appendChild(statusPill(s.collegeVerified ? "VERIFIED" : "PENDING"));
        card.appendChild(top);

        card.appendChild(el("p", "card-desc", s.bio || "No bio added yet."));

        if (s.skills && s.skills.length > 0) {
            const chipRow = el("div", "chip-row");
            for (const sk of s.skills.slice(0, 5)) {
                chipRow.appendChild(el("span", "skill-chip", `${sk.name} · ${sk.proficiency}`));
            }
            card.appendChild(chipRow);
        }

        const footer = el("div", "card-footer");
        const ratingText = s.reviewCount > 0 ? `★ ${s.averageRating} (${s.reviewCount})` : "No reviews yet";
        footer.appendChild(el("span", "card-meta", `${ratingText} · ${s.completionPercentage}% complete`));
        const viewBtn = el("a", "btn btn-secondary btn-sm", "View Profile");
        viewBtn.href = `/pages/student-profile.html?id=${s.userId}`;
        footer.appendChild(viewBtn);
        card.appendChild(footer);

        grid.appendChild(card);
    }

    pagination.appendChild(el("span", "card-meta",
        `Page ${pageData.page + 1} of ${Math.max(pageData.totalPages, 1)} (${pageData.totalElements} students)`));
    const btns = el("div", "inline-actions");
    const prev = el("button", "btn btn-secondary btn-sm", "Previous");
    prev.type = "button";
    prev.disabled = currentPage <= 0;
    prev.addEventListener("click", () => loadStudents(currentPage - 1));
    const next = el("button", "btn btn-secondary btn-sm", "Next");
    next.type = "button";
    next.disabled = !pageData.hasNext;
    next.addEventListener("click", () => loadStudents(currentPage + 1));
    btns.append(prev, next);
    pagination.appendChild(btns);
}

async function init() {
    const user = await initAppShell();
    if (!user) return;
    await populateFilters();
    document.getElementById("students-filter-form").addEventListener("submit", (e) => {
        e.preventDefault();
        loadStudents(0);
    });
    document.getElementById("reset-students-btn").addEventListener("click", () => {
        document.getElementById("students-filter-form").reset();
        loadStudents(0);
    });
    await loadStudents(0);
}

init();
