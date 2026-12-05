import { apiRequest } from "./api.js";

function showAlert(type, message) {
    const alertBox = document.getElementById("form-alert");
    if (!alertBox) {
        return;
    }
    alertBox.className = `alert alert-${type}`;
    alertBox.textContent = message;
    alertBox.classList.remove("hidden");
}

function clearErrors() {
    const alertBox = document.getElementById("form-alert");
    if (alertBox) {
        alertBox.classList.add("hidden");
        alertBox.textContent = "";
    }
    for (const node of document.querySelectorAll(".field-error")) {
        node.textContent = "";
    }
}

function applyFieldErrors(errors) {
    if (!errors || typeof errors !== "object") {
        return;
    }
    for (const [field, message] of Object.entries(errors)) {
        const el = document.getElementById(`error-${field}`);
        if (el) {
            el.textContent = String(message);
        }
    }
}

function wirePasswordToggles() {
    for (const btn of document.querySelectorAll("[data-toggle-password]")) {
        btn.addEventListener("click", () => {
            const targetId = btn.getAttribute("data-toggle-password");
            const input = targetId ? document.getElementById(targetId) : null;
            if (!input) {
                return;
            }
            const nextVisible = input.type === "password";
            input.type = nextVisible ? "text" : "password";
            btn.setAttribute("aria-pressed", String(nextVisible));
            btn.textContent = nextVisible ? "Hide" : "Show";
        });
    }
}

function redirectByRole(role) {
    if (role === "COLLEGE_ADMIN") {
        window.location.href = "/pages/college-admin.html";
    } else if (role === "SUPER_ADMIN") {
        window.location.href = "/pages/super-admin.html";
    } else {
        window.location.href = "/pages/dashboard.html";
    }
}

function initLoginPage() {
    const form = document.getElementById("login-form");
    if (!form) {
        return;
    }
    const params = new URLSearchParams(window.location.search);
    if (params.get("registered") === "1") {
        showAlert("success", "Account created and activated! Sign in with your email and password below.");
    } else if (params.get("deleted") === "1") {
        showAlert("success", "Your student account has been deleted and anonymized.");
    } else if (params.get("adminSuspended") === "1") {
        showAlert("info", "Your College Admin deletion request was submitted. Your access is suspended pending Super Admin review.");
    }
    const submitBtn = document.getElementById("login-submit");
    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearErrors();
        submitBtn.disabled = true;
        try {
            const email = document.getElementById("email").value.trim();
            const password = document.getElementById("password").value;
            const { ok, payload } = await apiRequest("/api/v1/auth/login", {
                method: "POST",
                body: { email, password }
            });
            if (!ok || !payload.success) {
                applyFieldErrors(payload.errors);
                showAlert("error", payload.message || "Sign in failed.");
                return;
            }
            redirectByRole(payload.data?.role);
        } finally {
            submitBtn.disabled = false;
        }
    });
}

async function initRegisterPage() {
    const form = document.getElementById("register-form");
    if (!form) {
        return;
    }

    const collegeSelect = document.getElementById("collegeId");
    const emailInput = document.getElementById("email");
    const domainHint = document.getElementById("domain-match-hint");
    const collegeDomainHint = document.getElementById("college-domain-hint");
    const submitBtn = document.getElementById("register-submit");
    const collegeMap = new Map();

    function updateDomainFeedback() {
        const selected = collegeMap.get(collegeSelect.value);
        if (!selected) {
            collegeDomainHint.textContent = "Only active verified colleges are listed.";
            domainHint.className = "form-hint";
            domainHint.textContent = "Your College Admin will verify your campus affiliation after you sign in.";
            return;
        }
        collegeDomainHint.textContent = `${selected.name} — student affiliation is reviewed by your College Admin.`;
        domainHint.className = "form-hint";
        domainHint.textContent = "Your account will be active immediately so you can sign in and track your College Admin approval.";
    }

    const collegesRes = await apiRequest("/api/v1/colleges");
    collegeSelect.replaceChildren();
    const defaultOpt = document.createElement("option");
    defaultOpt.value = "";
    defaultOpt.textContent = "-- Select your college --";
    collegeSelect.appendChild(defaultOpt);

    if (collegesRes.ok && collegesRes.payload.success && Array.isArray(collegesRes.payload.data)) {
        for (const c of collegesRes.payload.data) {
            collegeMap.set(String(c.id), c);
            const opt = document.createElement("option");
            opt.value = String(c.id);
            opt.textContent = `${c.name} (${c.city}, ${c.state})`;
            collegeSelect.appendChild(opt);
        }
    } else {
        showAlert("error", "Unable to load active colleges right now.");
    }

    collegeSelect.addEventListener("change", updateDomainFeedback);
    emailInput.addEventListener("input", updateDomainFeedback);
    updateDomainFeedback();

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearErrors();
        const collegeVal = collegeSelect.value;
        if (!collegeVal) {
            applyFieldErrors({ collegeId: "Please select your college." });
            return;
        }

        submitBtn.disabled = true;
        try {
            const fullName = document.getElementById("fullName").value.trim();
            const email = emailInput.value.trim();
            const password = document.getElementById("password").value;
            const { ok, payload } = await apiRequest("/api/v1/auth/register", {
                method: "POST",
                body: { fullName, email, password, collegeId: Number(collegeVal) }
            });
            if (!ok || !payload.success) {
                applyFieldErrors(payload.errors);
                showAlert("error", payload.message || "Registration failed.");
                return;
            }
            showAlert("success", "Account created and activated! Redirecting you to sign in...");
            form.reset();
            updateDomainFeedback();
            window.setTimeout(() => {
                window.location.href = "/pages/login.html?registered=1";
            }, 900);
        } finally {
            submitBtn.disabled = false;
        }
    });
}

function initAcceptInvitePage() {
    const form = document.getElementById("accept-invite-form");
    if (!form) {
        return;
    }
    const tokenInput = document.getElementById("token");
    const submitBtn = document.getElementById("invite-submit");
    const params = new URLSearchParams(window.location.search);
    if (params.get("token")) {
        tokenInput.value = params.get("token");
    }

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearErrors();
        const password = document.getElementById("password").value;
        const confirm = document.getElementById("confirmPassword").value;
        if (password !== confirm) {
            applyFieldErrors({ confirmPassword: "Passwords do not match." });
            return;
        }
        submitBtn.disabled = true;
        try {
            const { ok, payload } = await apiRequest("/api/v1/auth/accept-college-admin-invite", {
                method: "POST",
                body: { token: tokenInput.value.trim(), password }
            });
            if (!ok || !payload.success) {
                applyFieldErrors(payload.errors);
                showAlert("error", payload.message || "Could not accept invitation.");
                return;
            }
            showAlert("success", payload.message || "College Admin account activated! You may now sign in.");
            form.reset();
        } finally {
            submitBtn.disabled = false;
        }
    });
}

wirePasswordToggles();
initLoginPage();
initRegisterPage();
initAcceptInvitePage();
