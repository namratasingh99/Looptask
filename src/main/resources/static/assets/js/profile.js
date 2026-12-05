import { apiRequest } from "./api.js";
import { clearPageAlert, el, initAppShell, renderVerificationCenter, showPageAlert, wireChangePasswordForm } from "./app-shell.js";

function renderSkills(skills) {
    const wrap = document.getElementById("my-skills-list");
    wrap.replaceChildren();
    if (!skills || skills.length === 0) {
        wrap.appendChild(el("div", "empty-state", "No skills added yet. Add your first skill above!"));
        return;
    }

    const table = el("table", "data-table");
    const thead = el("thead");
    const headRow = el("tr");
    headRow.append(el("th", null, "Skill"), el("th", null, "Proficiency"), el("th", null, "Exp."), el("th", null, "Actions"));
    thead.appendChild(headRow);
    table.appendChild(thead);

    const tbody = el("tbody");
    for (const sk of skills) {
        const tr = el("tr");
        tr.appendChild(el("td", null, `${sk.name} (${sk.category})`));

        const profTd = el("td");
        const profSel = el("select", "form-control");
        for (const level of ["BEGINNER", "INTERMEDIATE", "ADVANCED", "EXPERT"]) {
            const opt = el("option", null, level);
            opt.value = level;
            opt.selected = sk.proficiency === level;
            profSel.appendChild(opt);
        }
        profTd.appendChild(profSel);
        tr.appendChild(profTd);

        tr.appendChild(el("td", null, sk.yearsExperience !== null && sk.yearsExperience !== undefined ? `${sk.yearsExperience} yr` : "-"));

        const actTd = el("td", "inline-actions");
        const updateBtn = el("button", "btn btn-secondary btn-sm", "Save");
        updateBtn.type = "button";
        updateBtn.addEventListener("click", async () => {
            updateBtn.disabled = true;
            try {
                const res = await apiRequest(`/api/v1/student/skills/${sk.skillId}`, {
                    method: "PATCH",
                    body: { proficiency: profSel.value, yearsExperience: sk.yearsExperience }
                });
                showPageAlert(res.ok ? "success" : "error", res.payload.message);
            } finally {
                updateBtn.disabled = false;
            }
        });

        const delBtn = el("button", "btn btn-danger btn-sm", "Remove");
        delBtn.type = "button";
        delBtn.addEventListener("click", async () => {
            delBtn.disabled = true;
            try {
                const res = await apiRequest(`/api/v1/student/skills/${sk.skillId}`, { method: "DELETE" });
                showPageAlert(res.ok ? "info" : "error", res.payload.message);
                if (res.ok) await refreshProfile();
            } finally {
                delBtn.disabled = false;
            }
        });

        actTd.append(updateBtn, delBtn);
        tr.appendChild(actTd);
        tbody.appendChild(tr);
    }
    table.appendChild(tbody);
    wrap.appendChild(table);
}

async function refreshProfile() {
    const { ok, payload } = await apiRequest("/api/v1/student/profile");
    if (!ok || !payload.success || !payload.data) {
        showPageAlert("error", payload.message || "Failed to load profile.");
        return;
    }
    const p = payload.data;
    document.getElementById("view-public-link").href = `/pages/student-profile.html?id=${p.userId}`;
    document.getElementById("profile-completion-label").textContent =
        `College Status: ${p.collegeVerificationStatus} · Profile Completion: ${p.completionPercentage}%`;
    document.getElementById("profile-completion-bar").value = p.completionPercentage;

    document.getElementById("pf-fullname").value = p.fullName || "";
    document.getElementById("pf-bio").value = p.bio || "";
    document.getElementById("pf-course").value = p.course || "";
    document.getElementById("pf-branch").value = p.branch || "";
    document.getElementById("pf-grad-year").value = p.graduationYear ?? "";
    document.getElementById("pf-edu").value = p.educationDetails || "";
    document.getElementById("pf-avatar").value = p.profilePictureUrl || "";
    document.getElementById("pf-github").value = p.githubUrl || "";
    document.getElementById("pf-linkedin").value = p.linkedinUrl || "";
    document.getElementById("pf-portfolio").value = p.portfolioUrl || "";
    document.getElementById("pf-projects").value = p.projectsSummary || "";
    document.getElementById("pf-achievements").value = p.achievements || "";
    document.getElementById("pf-public").checked = Boolean(p.isPublic);

    renderSkills(p.skills || []);
}

async function init() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) return;

    await renderVerificationCenter(
        document.getElementById("verification-center"),
        user,
        async () => { window.location.reload(); }
    );

    const catalogRes = await apiRequest("/api/v1/skills");
    const catSelect = document.getElementById("sk-catalog");
    if (catalogRes.ok && catalogRes.payload.success) {
        for (const s of catalogRes.payload.data) {
            const opt = el("option", null, `${s.name} (${s.category})`);
            opt.value = String(s.id);
            catSelect.appendChild(opt);
        }
    }

    await refreshProfile();

    const profileForm = document.getElementById("profile-form");
    const saveProfileBtn = document.getElementById("save-profile-btn");
    profileForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearPageAlert();
        profileForm.querySelectorAll(".field-error").forEach(n => { n.textContent = ""; });
        saveProfileBtn.disabled = true;

        try {
            const gradRaw = document.getElementById("pf-grad-year").value;
            const body = {
                fullName: document.getElementById("pf-fullname").value.trim(),
                bio: document.getElementById("pf-bio").value.trim() || null,
                course: document.getElementById("pf-course").value.trim() || null,
                branch: document.getElementById("pf-branch").value.trim() || null,
                graduationYear: gradRaw ? Number(gradRaw) : null,
                educationDetails: document.getElementById("pf-edu").value.trim() || null,
                profilePictureUrl: document.getElementById("pf-avatar").value.trim() || null,
                githubUrl: document.getElementById("pf-github").value.trim() || null,
                linkedinUrl: document.getElementById("pf-linkedin").value.trim() || null,
                portfolioUrl: document.getElementById("pf-portfolio").value.trim() || null,
                projectsSummary: document.getElementById("pf-projects").value.trim() || null,
                achievements: document.getElementById("pf-achievements").value.trim() || null,
                isPublic: document.getElementById("pf-public").checked
            };

            const { ok, payload } = await apiRequest("/api/v1/student/profile", { method: "PUT", body });
            if (ok && payload.success) {
                showPageAlert("success", "Profile updated successfully.");
                await refreshProfile();
            } else {
                if (payload.errors) {
                    for (const [f, m] of Object.entries(payload.errors)) {
                        const err = profileForm.querySelector(`[data-error-for="${f}"]`);
                        if (err) err.textContent = m;
                    }
                }
                showPageAlert("error", payload.message || "Could not update profile.");
            }
        } finally {
            saveProfileBtn.disabled = false;
        }
    });

    const addSkillBtn = document.getElementById("add-skill-btn");
    document.getElementById("add-skill-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        clearPageAlert();
        addSkillBtn.disabled = true;
        try {
            const skillIdRaw = document.getElementById("sk-catalog").value;
            const customSkillName = document.getElementById("sk-custom").value.trim();
            const yearsRaw = document.getElementById("sk-years").value;
            const body = {
                skillId: skillIdRaw ? Number(skillIdRaw) : null,
                customSkillName: !skillIdRaw && customSkillName ? customSkillName : null,
                proficiency: document.getElementById("sk-proficiency").value,
                yearsExperience: yearsRaw !== "" ? Number(yearsRaw) : null
            };
            const { ok, payload } = await apiRequest("/api/v1/student/skills", { method: "POST", body });
            showPageAlert(ok ? "success" : "error", payload.message);
            if (ok) {
                document.getElementById("add-skill-form").reset();
                await refreshProfile();
            }
        } finally {
            addSkillBtn.disabled = false;
        }
    });

    wireChangePasswordForm();

    const delModal = document.getElementById("delete-account-modal");
    const openDelBtn = document.getElementById("open-delete-account-btn");
    const closeDelBtn = document.getElementById("close-delete-account-modal");
    const cancelDelBtn = document.getElementById("cancel-delete-account-btn");
    const delForm = document.getElementById("delete-account-form");
    const delSubmit = document.getElementById("del-confirm-submit");
    const delAlert = document.getElementById("delete-modal-alert");

    function showDelAlert(type, msg) {
        if (!delAlert) return;
        if (!msg) {
            delAlert.classList.add("hidden");
            delAlert.textContent = "";
            return;
        }
        delAlert.className = `alert alert-${type}`;
        delAlert.textContent = msg;
        delAlert.classList.remove("hidden");
    }

    function closeDelModal() {
        delModal?.classList.add("hidden");
        delForm?.reset();
        showDelAlert(null, "");
    }

    openDelBtn?.addEventListener("click", () => {
        showDelAlert(null, "");
        delModal?.classList.remove("hidden");
        document.getElementById("del-current-password")?.focus();
    });
    closeDelBtn?.addEventListener("click", closeDelModal);
    cancelDelBtn?.addEventListener("click", closeDelModal);
    delModal?.addEventListener("click", (e) => {
        if (e.target === delModal) closeDelModal();
    });
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && delModal && !delModal.classList.contains("hidden")) closeDelModal();
    });

    delForm?.addEventListener("submit", async (e) => {
        e.preventDefault();
        showDelAlert(null, "");
        const currentPassword = document.getElementById("del-current-password").value;
        const confirmDeletion = document.getElementById("del-confirm-check").checked;
        if (!currentPassword) {
            showDelAlert("error", "Please enter your current password.");
            return;
        }
        if (!confirmDeletion) {
            showDelAlert("error", "Please confirm that you understand this deletion is permanent.");
            return;
        }
        delSubmit.disabled = true;
        try {
            const { ok, payload } = await apiRequest("/api/v1/student/account/delete", {
                method: "POST",
                body: { currentPassword, confirmDeletion }
            });
            if (!ok || !payload.success) {
                showDelAlert("error", payload.message || "Could not delete account.");
                return;
            }
            window.location.href = "/pages/login.html?deleted=1";
        } finally {
            delSubmit.disabled = false;
        }
    });
}

init();
