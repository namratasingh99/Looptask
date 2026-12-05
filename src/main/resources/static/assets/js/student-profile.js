import { apiRequest } from "./api.js";
import { el, formatDate, initAppShell, initials, safeExternalLink, showPageAlert, statusPill } from "./app-shell.js";

async function init() {
    const viewer = await initAppShell();
    if (!viewer) return;

    const params = new URLSearchParams(window.location.search);
    const targetId = Number(params.get("id") || viewer.userId);

    const [profileRes, reviewsRes] = await Promise.all([
        apiRequest(`/api/v1/students/${targetId}`),
        apiRequest(`/api/v1/students/${targetId}/reviews`)
    ]);

    if (!profileRes.ok || !profileRes.payload.success || !profileRes.payload.data) {
        showPageAlert("error", profileRes.payload.message || "Student profile not found or private.");
        return;
    }

    const p = profileRes.payload.data;
    document.getElementById("profile-name").textContent = p.fullName;
    document.getElementById("profile-subtitle").textContent =
        `${p.collegeName || "College"} · ${p.collegeVerified ? "College Verified" : "Pending Verification"} · ${p.completionPercentage}% profile completion`;

    const avatarEl = document.getElementById("profile-avatar");
    if (p.profilePictureUrl && (p.profilePictureUrl.startsWith("https://") || p.profilePictureUrl.startsWith("http://"))) {
        const img = el("img", "avatar-img");
        img.src = p.profilePictureUrl;
        img.alt = p.fullName;
        avatarEl.replaceWith(img);
    } else {
        avatarEl.textContent = initials(p.fullName);
    }

    document.getElementById("profile-bio").textContent = p.bio || "No bio provided yet.";
    const acad = [p.course, p.branch, p.graduationYear ? `Class of ${p.graduationYear}` : null, p.educationDetails]
        .filter(Boolean).join(" · ");
    document.getElementById("profile-academics").textContent = acad || "Academic details not listed.";
    document.getElementById("profile-projects").textContent = p.projectsSummary || "No project highlights yet.";
    document.getElementById("profile-achievements").textContent = p.achievements || "No achievements listed yet.";

    const linksEl = document.getElementById("profile-links");
    linksEl.replaceChildren();
    [
        safeExternalLink(p.githubUrl, "GitHub"),
        safeExternalLink(p.linkedinUrl, "LinkedIn"),
        safeExternalLink(p.portfolioUrl, "Portfolio")
    ].filter(Boolean).forEach(node => linksEl.appendChild(node));
    if (linksEl.children.length === 0) {
        linksEl.appendChild(el("span", "card-meta", "No external links provided."));
    }

    const skillsEl = document.getElementById("profile-skills");
    skillsEl.replaceChildren();
    if (!p.skills || p.skills.length === 0) {
        skillsEl.appendChild(el("span", "card-meta", "No skills added yet."));
    } else {
        for (const sk of p.skills) {
            const label = sk.yearsExperience ? `${sk.name} · ${sk.proficiency} (${sk.yearsExperience}y)` : `${sk.name} · ${sk.proficiency}`;
            skillsEl.appendChild(el("span", "skill-chip", label));
        }
    }

    const actions = document.getElementById("profile-actions");
    if (viewer.role === "STUDENT" && viewer.userId === targetId) {
        const editBtn = el("a", "btn btn-primary", "Edit My Profile & Skills");
        editBtn.href = "/pages/profile.html";
        actions.appendChild(editBtn);
    } else if (viewer.role === "STUDENT" && viewer.userId !== targetId) {
        const msgBtn = el("button", "btn btn-primary", "Message Student");
        msgBtn.type = "button";
        msgBtn.addEventListener("click", async () => {
            msgBtn.disabled = true;
            try {
                const res = await apiRequest("/api/v1/conversations", {
                    method: "POST",
                    body: { recipientUserId: targetId }
                });
                if (res.ok && res.payload.success && res.payload.data) {
                    window.location.href = `/pages/messages.html?conversationId=${res.payload.data.id}`;
                } else {
                    showPageAlert("error", res.payload.message || "Could not open conversation.");
                }
            } finally {
                msgBtn.disabled = false;
            }
        });
        actions.appendChild(msgBtn);
    }

    const summaryEl = document.getElementById("rating-summary");
    const reviewsList = document.getElementById("reviews-list");
    reviewsList.replaceChildren();
    if (reviewsRes.ok && reviewsRes.payload.success && reviewsRes.payload.data) {
        const rd = reviewsRes.payload.data;
        summaryEl.textContent = rd.reviewCount > 0
            ? `Average Rating: ★ ${rd.averageRating} / 5 across ${rd.reviewCount} completed project review(s)`
            : "No completed-project reviews yet.";
        const items = rd.reviews?.items || [];
        for (const r of items) {
            const card = el("div", "market-card");
            const top = el("div", "card-top");
            top.appendChild(el("strong", null, `${r.reviewerName} · ★ ${r.rating}/5`));
            top.appendChild(statusPill(r.projectTitle));
            card.appendChild(top);
            card.appendChild(el("p", null, r.comment));
            card.appendChild(el("p", "card-meta", formatDate(r.createdAt)));
            reviewsList.appendChild(card);
        }
    }
}

init();
