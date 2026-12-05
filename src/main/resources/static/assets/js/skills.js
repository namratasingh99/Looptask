import { apiRequest } from "./api.js";
import { clearPageAlert, el, initAppShell, showPageAlert } from "./app-shell.js";

let catalogSkills = [];
let activeCategory = "ALL";
let searchQuery = "";

function renderCatalogFilters() {
    const tabsEl = document.getElementById("skill-category-tabs");
    const chipsEl = document.getElementById("skill-catalog-chips");
    const catSelect = document.getElementById("sk-catalog");

    const categories = ["ALL", ...new Set(catalogSkills.map(s => s.category).filter(Boolean))];
    tabsEl.replaceChildren();
    for (const cat of categories) {
        const btn = el("button", activeCategory === cat ? "tab-btn active" : "tab-btn", cat.replaceAll("_", " "));
        btn.type = "button";
        btn.addEventListener("click", () => {
            activeCategory = cat;
            renderCatalogFilters();
        });
        tabsEl.appendChild(btn);
    }

    const filtered = catalogSkills.filter(s => {
        const catOk = activeCategory === "ALL" || s.category === activeCategory;
        const qOk = !searchQuery || s.name.toLowerCase().includes(searchQuery) || (s.category || "").toLowerCase().includes(searchQuery);
        return catOk && qOk;
    });

    chipsEl.replaceChildren();
    if (filtered.length === 0) {
        chipsEl.appendChild(el("p", "card-meta", "No matching catalog skills — you can add a custom skill below."));
        return;
    }

    for (const skill of filtered.slice(0, 24)) {
        const selected = catSelect.value === String(skill.id);
        const chip = el("button", selected ? "skill-chip skill-chip-selected chip-btn" : "skill-chip chip-btn", skill.name);
        chip.type = "button";
        chip.addEventListener("click", () => {
            catSelect.value = String(skill.id);
            document.getElementById("sk-custom").value = "";
            renderCatalogFilters();
        });
        chipsEl.appendChild(chip);
    }
}

function renderMySkills(skills) {
    const wrap = document.getElementById("my-skills-table");
    const badge = document.getElementById("skills-count-badge");
    const list = Array.isArray(skills) ? skills : [];
    badge.textContent = `${list.length} skill${list.length === 1 ? "" : "s"}`;

    wrap.replaceChildren();
    if (list.length === 0) {
        wrap.appendChild(el("div", "empty-state", "No skills added yet. Choose from the catalog or add a custom skill on the left."));
        return;
    }

    const table = el("table", "data-table");
    const thead = el("thead");
    const headRow = el("tr");
    headRow.append(el("th", null, "Skill"), el("th", null, "Proficiency"), el("th", null, "Years"), el("th", null, "Actions"));
    thead.appendChild(headRow);
    table.appendChild(thead);

    const tbody = el("tbody");
    for (const sk of list) {
        const tr = el("tr");
        const nameTd = el("td");
        nameTd.appendChild(el("strong", null, sk.name));
        nameTd.appendChild(el("div", "card-meta", sk.category || "CUSTOM"));
        tr.appendChild(nameTd);

        const profTd = el("td");
        const profSel = el("select", "form-control");
        profSel.setAttribute("aria-label", `Proficiency for ${sk.name}`);
        for (const level of ["BEGINNER", "INTERMEDIATE", "ADVANCED", "EXPERT"]) {
            const opt = el("option", null, level);
            opt.value = level;
            opt.selected = sk.proficiency === level;
            profSel.appendChild(opt);
        }
        profTd.appendChild(profSel);
        tr.appendChild(profTd);

        const expTd = el("td");
        const expInput = el("input", "form-control");
        expInput.type = "number";
        expInput.min = "0";
        expInput.max = "20";
        expInput.value = sk.yearsExperience !== null && sk.yearsExperience !== undefined ? String(sk.yearsExperience) : "";
        expInput.setAttribute("aria-label", `Years experience for ${sk.name}`);
        expTd.appendChild(expInput);
        tr.appendChild(expTd);

        const actTd = el("td", "inline-actions");
        const saveBtn = el("button", "btn btn-secondary btn-sm", "Save");
        saveBtn.type = "button";
        saveBtn.addEventListener("click", async () => {
            saveBtn.disabled = true;
            try {
                const res = await apiRequest(`/api/v1/student/skills/${sk.skillId}`, {
                    method: "PATCH",
                    body: {
                        proficiency: profSel.value,
                        yearsExperience: expInput.value !== "" ? Number(expInput.value) : null
                    }
                });
                showPageAlert(res.ok ? "success" : "error", res.payload.message || "Updated skill.");
                if (res.ok) await refreshStudentSkills();
            } finally {
                saveBtn.disabled = false;
            }
        });

        const delBtn = el("button", "btn btn-danger btn-sm", "Remove");
        delBtn.type = "button";
        delBtn.addEventListener("click", async () => {
            delBtn.disabled = true;
            try {
                const res = await apiRequest(`/api/v1/student/skills/${sk.skillId}`, { method: "DELETE" });
                showPageAlert(res.ok ? "info" : "error", res.payload.message || "Removed skill.");
                if (res.ok) await refreshStudentSkills();
            } finally {
                delBtn.disabled = false;
            }
        });

        actTd.append(saveBtn, delBtn);
        tr.appendChild(actTd);
        tbody.appendChild(tr);
    }

    table.appendChild(tbody);
    wrap.appendChild(table);
}

async function refreshStudentSkills() {
    const { ok, payload } = await apiRequest("/api/v1/student/profile");
    if (!ok || !payload.success || !payload.data) {
        showPageAlert("error", payload.message || "Failed to load student skills.");
        return;
    }
    renderMySkills(payload.data.skills || []);
}

async function init() {
    const user = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!user) return;

    const catalogRes = await apiRequest("/api/v1/skills");
    const catSelect = document.getElementById("sk-catalog");
    if (catalogRes.ok && catalogRes.payload.success && Array.isArray(catalogRes.payload.data)) {
        catalogSkills = catalogRes.payload.data;
        for (const s of catalogSkills) {
            const opt = el("option", null, `${s.name} (${s.category})`);
            opt.value = String(s.id);
            catSelect.appendChild(opt);
        }
    }
    renderCatalogFilters();
    await refreshStudentSkills();

    document.getElementById("skill-search-input").addEventListener("input", (e) => {
        searchQuery = e.target.value.trim().toLowerCase();
        renderCatalogFilters();
    });

    catSelect.addEventListener("change", () => {
        if (catSelect.value) {
            document.getElementById("sk-custom").value = "";
        }
        renderCatalogFilters();
    });

    const addForm = document.getElementById("skills-add-form");
    const addBtn = document.getElementById("sk-add-btn");
    addForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearPageAlert();
        addBtn.disabled = true;
        try {
            const skillIdRaw = catSelect.value;
            const customSkillName = document.getElementById("sk-custom").value.trim();
            const yearsRaw = document.getElementById("sk-years").value;
            const { ok, payload } = await apiRequest("/api/v1/student/skills", {
                method: "POST",
                body: {
                    skillId: skillIdRaw ? Number(skillIdRaw) : null,
                    customSkillName: !skillIdRaw && customSkillName ? customSkillName : null,
                    proficiency: document.getElementById("sk-proficiency").value,
                    yearsExperience: yearsRaw !== "" ? Number(yearsRaw) : null
                }
            });
            showPageAlert(ok ? "success" : "error", payload.message || "Skill request processed.");
            if (ok) {
                addForm.reset();
                renderCatalogFilters();
                await refreshStudentSkills();
            }
        } finally {
            addBtn.disabled = false;
        }
    });
}

init();
