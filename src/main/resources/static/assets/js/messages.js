import { apiRequest } from "./api.js";
import { el, formatDate, initAppShell, initials, refreshUnreadBadges, showPageAlert } from "./app-shell.js";

let currentUser = null;
let activeConversationId = null;
let modalCollegeScope = "ALL";
let modalSearchQuery = "";

async function loadConversations() {
    const { ok, payload } = await apiRequest("/api/v1/conversations");
    const list = document.getElementById("conversations-list");
    list.replaceChildren();

    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Could not load conversations.");
        return [];
    }

    const items = payload.data || [];
    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", "No messages yet. Click '+ New Message' or start a chat from a task or profile."));
        return [];
    }

    for (const c of items) {
        const btn = el("button", c.id === activeConversationId ? "thread-item active" : "thread-item");
        btn.type = "button";
        const top = el("div", "card-top");
        top.appendChild(el("strong", null, c.otherParticipantName));
        if (c.unreadCount > 0) {
            top.appendChild(el("span", "nav-count", String(c.unreadCount)));
        }
        btn.appendChild(top);
        const contextLabel = c.projectTitle || c.taskTitle || c.otherParticipantCollegeName;
        btn.appendChild(el("div", "card-meta", contextLabel));
        btn.appendChild(el("div", "card-meta", c.lastMessagePreview || "No messages yet"));
        btn.addEventListener("click", () => selectConversation(c));
        list.appendChild(btn);
    }
    return items;
}

async function selectConversation(conv) {
    activeConversationId = conv.id;
    document.getElementById("thread-title").textContent = conv.otherParticipantName;
    document.getElementById("thread-subtitle").textContent =
        [conv.otherParticipantCollegeName, conv.projectTitle || conv.taskTitle].filter(Boolean).join(" · ");
    document.getElementById("send-message-form").classList.remove("hidden");

    await loadMessages();
    await loadConversations();
    await refreshUnreadBadges();
}

async function loadMessages() {
    if (!activeConversationId) return;
    const box = document.getElementById("messages-box");
    const { ok, payload } = await apiRequest(`/api/v1/conversations/${activeConversationId}/messages?size=60`);
    box.replaceChildren();
    if (!ok || !payload.success) {
        box.appendChild(el("div", "empty-state", payload.message || "Failed to load messages."));
        return;
    }

    const messages = (payload.data?.items || []).slice().reverse();
    if (messages.length === 0) {
        box.appendChild(el("div", "empty-state", "No messages yet. Say hello below!"));
        return;
    }

    for (const m of messages) {
        const bubble = el("div", m.mine ? "chat-bubble chat-mine" : "chat-bubble chat-other");
        bubble.appendChild(el("div", null, m.content));
        bubble.appendChild(el("div", "chat-meta", `${m.senderName} · ${formatDate(m.createdAt)}`));
        box.appendChild(bubble);
    }
    box.scrollTop = box.scrollHeight;
}

function showModalAlert(type, message) {
    const box = document.getElementById("msg-modal-alert");
    if (!box) return;
    if (!message) {
        box.classList.add("hidden");
        box.textContent = "";
        return;
    }
    box.className = `alert alert-${type}`;
    box.textContent = message;
    box.classList.remove("hidden");
}

function openNewMessageModal() {
    const modal = document.getElementById("new-message-modal");
    modal.classList.remove("hidden");
    showModalAlert(null, "");
    loadDiscoverableStudents();
    document.getElementById("msg-student-search")?.focus();
}

function closeNewMessageModal() {
    document.getElementById("new-message-modal")?.classList.add("hidden");
}

async function startDirectConversation(recipientUserId, triggerBtn) {
    if (triggerBtn) triggerBtn.disabled = true;
    showModalAlert(null, "");
    try {
        const res = await apiRequest("/api/v1/conversations", {
            method: "POST",
            body: { recipientUserId }
        });
        if (!res.ok || !res.payload.success || !res.payload.data) {
            showModalAlert("error", res.payload.message || "Could not start conversation.");
            return;
        }
        closeNewMessageModal();
        await selectConversation(res.payload.data);
        document.getElementById("message-input")?.focus();
    } finally {
        if (triggerBtn) triggerBtn.disabled = false;
    }
}

async function loadDiscoverableStudents() {
    const results = document.getElementById("msg-student-results");
    results.replaceChildren(el("p", "card-meta", "Searching eligible students..."));
    showModalAlert(null, "");

    if (modalCollegeScope === "MY_COLLEGE" && !currentUser.collegeId) {
        results.replaceChildren(el("div", "empty-state", "No active college is currently assigned to your account."));
        return;
    }

    const params = new URLSearchParams({
        verifiedOnly: "true",
        size: "20"
    });
    if (modalSearchQuery) {
        params.set("q", modalSearchQuery);
    }
    if (modalCollegeScope === "MY_COLLEGE" && currentUser.collegeId) {
        params.set("collegeId", String(currentUser.collegeId));
    }

    const { ok, payload } = await apiRequest(`/api/v1/students?${params.toString()}`);
    results.replaceChildren();

    if (!ok || !payload.success) {
        results.appendChild(el("div", "empty-state", payload.message || "Unable to load students."));
        return;
    }

    const items = (payload.data?.items || []).filter(s => s.userId !== currentUser.userId);
    if (items.length === 0) {
        results.appendChild(el("div", "empty-state", "No eligible public student profiles matched your search."));
        return;
    }

    for (const s of items) {
        const card = el("div", "market-card");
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

        const info = el("div");
        info.appendChild(el("div", "card-title", s.fullName));
        info.appendChild(el("p", "card-meta", s.collegeName || "Verified College"));
        avatarWrap.appendChild(info);
        top.appendChild(avatarWrap);

        const msgBtn = el("button", "btn btn-primary btn-sm", "Message");
        msgBtn.type = "button";
        msgBtn.addEventListener("click", () => startDirectConversation(s.userId, msgBtn));
        top.appendChild(msgBtn);
        card.appendChild(top);

        const headline = s.bio || [s.course, s.branch].filter(Boolean).join(" · ");
        if (headline) {
            card.appendChild(el("p", "card-desc", headline));
        }

        if (Array.isArray(s.skills) && s.skills.length > 0) {
            const chips = el("div", "chip-row");
            for (const sk of s.skills.slice(0, 6)) {
                chips.appendChild(el("span", "skill-chip", sk.name));
            }
            card.appendChild(chips);
        }

        results.appendChild(card);
    }
}

function bindNewMessageModal() {
    const openBtn = document.getElementById("new-message-btn");
    const closeBtn = document.getElementById("close-new-message-modal");
    const modal = document.getElementById("new-message-modal");
    const searchForm = document.getElementById("msg-student-search-form");
    const searchInput = document.getElementById("msg-student-search");
    const scopeTabs = document.getElementById("msg-college-scope-tabs");

    openBtn?.addEventListener("click", openNewMessageModal);
    closeBtn?.addEventListener("click", closeNewMessageModal);
    modal?.addEventListener("click", (e) => {
        if (e.target === modal) {
            closeNewMessageModal();
        }
    });
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && modal && !modal.classList.contains("hidden")) {
            closeNewMessageModal();
        }
    });

    searchForm?.addEventListener("submit", async (e) => {
        e.preventDefault();
        modalSearchQuery = searchInput.value.trim();
        await loadDiscoverableStudents();
    });

    scopeTabs?.addEventListener("click", async (e) => {
        const btn = e.target.closest("[data-scope]");
        if (!btn) return;
        modalCollegeScope = btn.dataset.scope || "ALL";
        scopeTabs.querySelectorAll(".tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        await loadDiscoverableStudents();
    });
}

async function init() {
    currentUser = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!currentUser) return;

    bindNewMessageModal();

    const params = new URLSearchParams(window.location.search);
    const requestedId = Number(params.get("conversationId"));
    if (requestedId) {
        activeConversationId = requestedId;
    }

    const items = await loadConversations();
    const initial = items.find(c => c.id === activeConversationId) || items[0];
    if (initial) {
        await selectConversation(initial);
    }

    const form = document.getElementById("send-message-form");
    const btn = document.getElementById("send-msg-btn");
    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!activeConversationId) return;
        const input = document.getElementById("message-input");
        const content = input.value.trim();
        if (!content) return;
        btn.disabled = true;
        try {
            const res = await apiRequest(`/api/v1/conversations/${activeConversationId}/messages`, {
                method: "POST",
                body: { content }
            });
            if (res.ok && res.payload.success) {
                input.value = "";
                await loadMessages();
                await loadConversations();
            } else {
                showPageAlert("error", res.payload.message || "Could not send message.");
            }
        } finally {
            btn.disabled = false;
        }
    });

    setInterval(async () => {
        if (document.visibilityState === "visible" && activeConversationId) {
            await loadMessages();
            await refreshUnreadBadges();
        }
    }, 8000);
}

init();
