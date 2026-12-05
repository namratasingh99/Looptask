import { apiRequest } from "./api.js";
import { el, formatDate, initAppShell, refreshUnreadBadges, showPageAlert, statusPill } from "./app-shell.js";

let unreadOnly = false;

async function loadNotifications() {
    const list = document.getElementById("notifications-list");
    list.replaceChildren();
    const { ok, payload } = await apiRequest(`/api/v1/notifications?unreadOnly=${unreadOnly}&size=40`);
    if (!ok || !payload.success) {
        showPageAlert("error", payload.message || "Failed to load notifications.");
        return;
    }

    const items = payload.data?.items || [];
    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", unreadOnly ? "No unread notifications." : "No notifications yet."));
        return;
    }

    for (const n of items) {
        const card = el("div", n.read ? "market-card" : "market-card unread-row");
        const top = el("div", "card-top");
        top.appendChild(el("strong", null, n.title));
        top.appendChild(statusPill(n.type));
        card.appendChild(top);
        card.appendChild(el("p", null, n.message));

        const footer = el("div", "card-footer");
        footer.appendChild(el("span", "card-meta", formatDate(n.createdAt)));
        const actions = el("div", "inline-actions");
        if (n.linkUrl && n.linkUrl.startsWith("/")) {
            const goBtn = el("a", "btn btn-primary btn-sm", "Open");
            goBtn.href = n.linkUrl;
            actions.appendChild(goBtn);
        }
        if (!n.read) {
            const readBtn = el("button", "btn btn-secondary btn-sm", "Mark Read");
            readBtn.type = "button";
            readBtn.addEventListener("click", async () => {
                await apiRequest(`/api/v1/notifications/${n.id}/read`, { method: "POST" });
                await loadNotifications();
                await refreshUnreadBadges();
            });
            actions.appendChild(readBtn);
        }
        footer.appendChild(actions);
        card.appendChild(footer);
        list.appendChild(card);
    }
}

async function init() {
    const user = await initAppShell();
    if (!user) return;

    document.getElementById("notif-tabs").addEventListener("click", (e) => {
        const btn = e.target.closest(".tab-btn");
        if (!btn) return;
        document.querySelectorAll("#notif-tabs .tab-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        unreadOnly = btn.dataset.unread === "true";
        loadNotifications();
    });

    document.getElementById("mark-all-read-btn").addEventListener("click", async () => {
        await apiRequest("/api/v1/notifications/read-all", { method: "POST" });
        await loadNotifications();
        await refreshUnreadBadges();
    });

    await loadNotifications();
}

init();
