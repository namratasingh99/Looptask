const STATE_CHANGING_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"]);
const DEFAULT_TIMEOUT_MS = 30000;

function getCookie(name) {
    const prefix = `${name}=`;
    const parts = document.cookie ? document.cookie.split("; ") : [];
    for (const part of parts) {
        if (part.startsWith(prefix)) {
            return decodeURIComponent(part.slice(prefix.length));
        }
    }
    return null;
}

async function ensureCsrfToken(signal) {
    let token = getCookie("XSRF-TOKEN");
    if (!token) {
        await fetch("/api/v1/auth/csrf", {
            method: "GET",
            credentials: "same-origin",
            signal
        });
        token = getCookie("XSRF-TOKEN");
    }
    return token;
}

export async function apiRequest(url, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = new Headers(options.headers || {});
    headers.set("Accept", "application/json");

    let body = options.body;
    if (body !== undefined && typeof body !== "string" && !(body instanceof FormData)) {
        headers.set("Content-Type", "application/json");
        body = JSON.stringify(body);
    }

    const controller = new AbortController();
    const timeoutMs = Number.isFinite(options.timeoutMs) ? options.timeoutMs : DEFAULT_TIMEOUT_MS;
    const timerId = window.setTimeout(() => controller.abort(), timeoutMs);

    try {
        if (STATE_CHANGING_METHODS.has(method)) {
            const csrfToken = await ensureCsrfToken(controller.signal);
            if (csrfToken) {
                headers.set("X-XSRF-TOKEN", csrfToken);
            }
        }

        const response = await fetch(url, {
            method,
            headers,
            body,
            credentials: "same-origin",
            signal: controller.signal
        });

        let payload = null;
        try {
            payload = await response.json();
        } catch {
            payload = { success: false, message: "Unexpected server response." };
        }

        return { ok: response.ok, status: response.status, payload };
    } catch (err) {
        if (err && err.name === "AbortError") {
            return {
                ok: false,
                status: 408,
                payload: { success: false, message: "Request timed out. Please try again." }
            };
        }
        return {
            ok: false,
            status: 0,
            payload: { success: false, message: "Network error. Please check your connection and try again." }
        };
    } finally {
        window.clearTimeout(timerId);
    }
}
