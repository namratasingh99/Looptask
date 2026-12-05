import { apiRequest } from "./api.js";
import { clearPageAlert, el, initAppShell, showPageAlert } from "./app-shell.js";

const selectedSkills = new Set();
let editTaskId = null;

function renderSkillPicker(skills) {
    const picker = document.getElementById("skills-picker");
    picker.replaceChildren();
    for (const skill of skills) {
        const btn = el("button", selectedSkills.has(skill.id) ? "skill-chip skill-chip-selected chip-btn" : "skill-chip chip-btn", skill.name);
        btn.type = "button";
        btn.addEventListener("click", () => {
            if (selectedSkills.has(skill.id)) {
                selectedSkills.delete(skill.id);
                btn.classList.remove("skill-chip-selected");
            } else if (selectedSkills.size < 15) {
                selectedSkills.add(skill.id);
                btn.classList.add("skill-chip-selected");
            } else {
                showPageAlert("error", "You can select up to 15 skills per task.");
            }
        });
        picker.appendChild(btn);
    }
}

async function loadTaskForEdit(taskId) {
    const { ok, payload } = await apiRequest(`/api/v1/tasks/${taskId}`);
    if (!ok || !payload.success || !payload.data) {
        showPageAlert("error", payload.message || "Unable to load task for editing.");
        return;
    }
    const t = payload.data;
    document.getElementById("post-task-heading").textContent = "Edit Task";
    document.getElementById("save-task-btn").textContent = "Save Changes";
    document.getElementById("task-title").value = t.title;
    document.getElementById("task-description").value = t.description;
    document.getElementById("task-category").value = t.category;
    document.getElementById("task-type").value = t.taskType;
    document.getElementById("task-budget-min").value = t.budgetMin;
    document.getElementById("task-budget-max").value = t.budgetMax ?? "";
    document.getElementById("task-visibility").value = t.visibility;
    document.getElementById("task-attachment-url").value = t.attachmentUrl ?? "";
    if (t.deadline) {
        const d = new Date(t.deadline);
        const pad = n => String(n).padStart(2, "0");
        document.getElementById("task-deadline").value =
            `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
    }
    for (const s of t.skills || []) {
        selectedSkills.add(s.id);
    }
}

async function init() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) {
        return;
    }

    const form = document.getElementById("post-task-form");
    const submitBtn = document.getElementById("save-task-btn");

    if (user.collegeVerificationStatus !== "VERIFIED") {
        const alertNode = document.getElementById("page-alert");
        if (alertNode) {
            alertNode.className = "alert alert-warn";
            alertNode.replaceChildren(
                document.createTextNode(`Your college affiliation status is ${user.collegeVerificationStatus}. Complete college verification before posting or editing tasks. `),
                (() => {
                    const a = el("a", "link-btn", "Verify College on Home");
                    a.href = "/pages/dashboard.html";
                    return a;
                })()
            );
            alertNode.classList.remove("hidden");
        }
        form.querySelectorAll("input, select, textarea, button").forEach(ctrl => { ctrl.disabled = true; });
    }

    const params = new URLSearchParams(window.location.search);
    if (params.has("editId")) {
        editTaskId = Number(params.get("editId"));
        await loadTaskForEdit(editTaskId);
    }

    const skillsRes = await apiRequest("/api/v1/skills");
    if (skillsRes.ok && skillsRes.payload.success) {
        renderSkillPicker(skillsRes.payload.data || []);
    }
    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearPageAlert();
        form.querySelectorAll(".field-error").forEach(node => { node.textContent = ""; });
        submitBtn.disabled = true;

        try {
            const deadlineRaw = document.getElementById("task-deadline").value;
            const budgetMaxRaw = document.getElementById("task-budget-max").value;
            const body = {
                title: document.getElementById("task-title").value.trim(),
                description: document.getElementById("task-description").value.trim(),
                category: document.getElementById("task-category").value,
                taskType: document.getElementById("task-type").value,
                budgetMin: Number(document.getElementById("task-budget-min").value || 0),
                budgetMax: budgetMaxRaw ? Number(budgetMaxRaw) : null,
                deadline: deadlineRaw ? new Date(deadlineRaw).toISOString() : null,
                visibility: document.getElementById("task-visibility").value,
                attachmentUrl: document.getElementById("task-attachment-url").value.trim() || null,
                skillIds: Array.from(selectedSkills)
            };

            const url = editTaskId ? `/api/v1/tasks/${editTaskId}` : "/api/v1/tasks";
            const method = editTaskId ? "PUT" : "POST";
            const { ok, payload } = await apiRequest(url, { method, body });
            if (ok && payload.success && payload.data) {
                window.location.href = `/pages/task-detail.html?id=${payload.data.id}`;
                return;
            }
            if (payload.errors) {
                for (const [field, msg] of Object.entries(payload.errors)) {
                    const errEl = form.querySelector(`[data-error-for="${field}"]`);
                    if (errEl) errEl.textContent = msg;
                }
            }
            showPageAlert("error", payload.message || "Could not save task.");
        } finally {
            submitBtn.disabled = false;
        }
    });
}

init();
