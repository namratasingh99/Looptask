import { apiRequest } from "./api.js";
import { el, formatDate, formatMoney, initAppShell, paymentStatusPill, safeExternalLink, showPageAlert, statusPill } from "./app-shell.js";

let currentUser = null;
let currentProject = null;
let currentPayment = null;
let projectId = null;

async function withLock(btn, asyncFn) {
    if (btn) btn.disabled = true;
    try {
        await asyncFn();
    } finally {
        if (btn) btn.disabled = false;
    }
}

function submitBtnOf(formEl) {
    return formEl ? formEl.querySelector("button[type='submit'], button:not([type])") : null;
}

function currentUserId() {
    return currentUser?.id ?? currentUser?.userId;
}

function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "0 B";
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

async function refreshAll() {
    const projRes = await apiRequest(`/api/v1/projects/${projectId}`);
    if (!projRes.ok || !projRes.payload.success || !projRes.payload.data) {
        showPageAlert("error", projRes.payload.message || "Unable to load project.");
        return;
    }
    currentProject = projRes.payload.data;
    renderProjectHeader();
    await Promise.all([loadSubmissions(), loadProgressHistory(), loadPayment(), loadReviews()]);
}

function renderProjectHeader() {
    const p = currentProject;
    const uid = currentUserId();
    const isCreator = uid === p.creatorUserId;
    const isFreelancer = uid === p.freelancerUserId;
    const counterpartyId = isCreator ? p.freelancerUserId : p.creatorUserId;

    document.getElementById("proj-title").textContent = p.title;
    document.getElementById("proj-meta").textContent =
        `Creator: ${p.creatorName} · Freelancer: ${p.freelancerName} · Agreed: ${formatMoney(p.agreedAmount)}`
        + (p.deadline ? ` · Deadline: ${formatDate(p.deadline)}` : "");

    const actions = document.getElementById("proj-header-actions");
    const existingMsg = document.getElementById("proj-msg-btn");
    if (!existingMsg) {
        const msgBtn = el("button", "btn btn-primary", `Message ${isCreator ? "Freelancer" : "Creator"}`);
        msgBtn.id = "proj-msg-btn";
        msgBtn.type = "button";
        msgBtn.addEventListener("click", () => withLock(msgBtn, async () => {
            const res = await apiRequest("/api/v1/conversations", {
                method: "POST",
                body: { recipientUserId: counterpartyId, projectId: p.id, taskId: p.taskId }
            });
            if (res.ok && res.payload.success && res.payload.data) {
                window.location.href = `/pages/messages.html?conversationId=${res.payload.data.id}`;
            } else {
                showPageAlert("error", res.payload.message || "Could not open chat.");
            }
        }));
        actions.appendChild(msgBtn);
    }

    document.getElementById("proj-status-pill").replaceChildren(statusPill(p.status));
    document.getElementById("proj-progress-text").textContent = `Project Progress: ${p.progressPercentage}% (Official Creator-Approved)`;
    document.getElementById("proj-progress-bar").value = p.progressPercentage;

    const approvalSummaryEl = document.getElementById("proj-approval-summary");
    if (p.lastApprovedSubmissionTitle || p.progressApprovedByName) {
        const parts = [];
        if (p.lastApprovedSubmissionTitle) parts.push(`Latest approved work: ${p.lastApprovedSubmissionTitle}`);
        if (p.progressApprovedByName) parts.push(`Approved by: ${p.progressApprovedByName}`);
        if (p.progressApprovedAt) parts.push(`Last approved: ${formatDate(p.progressApprovedAt)}`);
        approvalSummaryEl.textContent = parts.join(" · ");
    } else {
        approvalSummaryEl.textContent = "No work submissions approved for progress yet. Only the task creator can approve progress.";
    }
    document.getElementById("proj-progress-note").textContent = p.progressNote ? `Creator note: ${p.progressNote}` : "";

    const submitSection = document.getElementById("submit-work-section");
    const cancelForm = document.getElementById("cancel-project-form");
    const subSectionHeading = document.getElementById("submissions-section-heading");
    const subHistoryHeading = document.getElementById("submission-history-heading");

    if (isCreator) {
        subSectionHeading.textContent = "Review Freelancer Submissions";
        subHistoryHeading.textContent = "Submitted Evidence Updates";
    } else {
        subSectionHeading.textContent = "Work Progress & Evidence";
        subHistoryHeading.textContent = "My Submission History";
    }

    const activeForWork = p.status !== "COMPLETED" && p.status !== "CANCELLED";
    if (isFreelancer && activeForWork) {
        submitSection.classList.remove("hidden");
    } else {
        submitSection.classList.add("hidden");
    }

    if (isCreator && activeForWork) {
        cancelForm.classList.remove("hidden");
    } else {
        cancelForm.classList.add("hidden");
    }
}

async function loadProgressHistory() {
    const listEl = document.getElementById("progress-history-list");
    listEl.replaceChildren();
    const { ok, payload } = await apiRequest(`/api/v1/projects/${projectId}/progress-history`);
    if (!ok || !payload.success) {
        listEl.appendChild(el("div", "empty-state", payload.message || "Could not load progress history."));
        return;
    }
    const items = payload.data || [];
    if (items.length === 0) {
        listEl.appendChild(el("div", "empty-state", "No approved progress updates recorded yet."));
        return;
    }
    const wrap = el("div", "table-wrap");
    const table = el("table", "data-table");
    const thead = el("thead");
    const hr = el("tr");
    hr.append(
        el("th", null, "Approved At"),
        el("th", null, "Approved Submission"),
        el("th", null, "Progress Change"),
        el("th", null, "Approved By"),
        el("th", null, "Creator Feedback")
    );
    thead.appendChild(hr);
    table.appendChild(thead);

    const tbody = el("tbody");
    for (const h of items) {
        const tr = el("tr");
        tr.append(
            el("td", null, formatDate(h.approvedAt)),
            el("td", null, h.submissionTitle || "-"),
            el("td", null, `${h.previousPercentage}% -> ${h.newPercentage}%`),
            el("td", null, h.approvedByName || "Task Creator"),
            el("td", null, h.note || "-")
        );
        tbody.appendChild(tr);
    }
    table.appendChild(tbody);
    wrap.appendChild(table);
    listEl.appendChild(wrap);
}

async function loadSubmissions() {
    const list = document.getElementById("submissions-list");
    const completeWrap = document.getElementById("complete-project-wrap");
    list.replaceChildren();

    const { ok, payload } = await apiRequest(`/api/v1/projects/${projectId}/submissions`);
    if (!ok || !payload.success) {
        list.appendChild(el("div", "empty-state", payload.message || "Could not load submissions."));
        completeWrap?.classList.add("hidden");
        return;
    }
    const items = payload.data || [];
    const uid = currentUserId();
    const isCreator = uid === currentProject.creatorUserId;
    const isActive = currentProject.status !== "COMPLETED" && currentProject.status !== "CANCELLED";
    const hasApproved = items.some(s => s.status === "APPROVED");

    if (isCreator && isActive && hasApproved) {
        completeWrap?.classList.remove("hidden");
    } else {
        completeWrap?.classList.add("hidden");
    }

    if (items.length === 0) {
        list.appendChild(el("div", "empty-state", "No work evidence submitted yet."));
        return;
    }

    for (const s of items) {
        const card = el("div", "market-card");
        const top = el("div", "card-top");
        const titleWrap = el("div");
        titleWrap.appendChild(el("strong", null, `v${s.versionNumber} · ${s.title || "Work Update"}`));
        titleWrap.appendChild(el("p", "card-meta", `Submitted by ${s.submittedByName} · ${formatDate(s.createdAt)}`));
        top.appendChild(titleWrap);

        const badgeRow = el("div", "inline-actions");
        if (s.approvedProgressPercentage !== null && s.approvedProgressPercentage !== undefined) {
            badgeRow.appendChild(el("span", "pill pill-success", `Approved: ${s.approvedProgressPercentage}%`));
        }
        badgeRow.appendChild(statusPill(s.status));
        top.appendChild(badgeRow);
        card.appendChild(top);

        card.appendChild(el("p", null, s.summary));
        if (s.completedWork) {
            card.appendChild(el("p", "card-meta", `Completed so far: ${s.completedWork}`));
        }
        if (s.remainingWork) {
            card.appendChild(el("p", "card-meta", `Remaining work: ${s.remainingWork}`));
        }

        const links = el("div", "inline-actions");
        const deliv = safeExternalLink(s.deliverableUrl, "GitHub Repository");
        const demo = safeExternalLink(s.demoUrl, "Live Demo / Website");
        const att = safeExternalLink(s.attachmentUrl, "External Attachment");
        if (deliv) links.appendChild(deliv);
        if (demo) links.appendChild(demo);
        if (att) links.appendChild(att);
        if (links.children.length > 0) card.appendChild(links);

        if (s.files && s.files.length > 0) {
            const filesBox = el("div", "inline-panel-box");
            filesBox.appendChild(el("strong", null, "Supporting Evidence Files:"));
            for (const f of s.files) {
                const fRow = el("div", "card-top page-section");
                fRow.appendChild(el("span", "card-meta",
                    `${f.originalFilename} (${f.contentType}, ${formatBytes(f.fileSize)}) · Uploaded ${formatDate(f.createdAt)}`));
                const dl = el("a", "btn btn-secondary btn-sm", "Download");
                dl.href = `/api/v1/submissions/files/${f.id}/download`;
                dl.setAttribute("download", f.originalFilename);
                fRow.appendChild(dl);
                filesBox.appendChild(fRow);
            }
            card.appendChild(filesBox);
        }

        if (s.reviewFeedback) {
            card.appendChild(el("p", "card-meta",
                `Creator Review (${s.reviewedAt ? formatDate(s.reviewedAt) : "Reviewed"}): ${s.reviewFeedback}`));
        }

        if (isCreator && isActive && s.status === "PENDING_REVIEW") {
            const reviewBox = el("div", "inline-panel-box");

            const actionBar = el("div", "inline-actions");
            const openApproveBtn = el("button", "btn btn-primary btn-sm", "Approve Submission");
            openApproveBtn.type = "button";
            const openRevBtn = el("button", "btn btn-secondary btn-sm", "Request Revision");
            openRevBtn.type = "button";
            const openRejBtn = el("button", "btn btn-danger btn-sm", "Reject Submission");
            openRejBtn.type = "button";
            const finalBtn = el("button", "btn btn-secondary btn-sm", "Approve as Final & Complete");
            finalBtn.type = "button";
            actionBar.append(openApproveBtn, openRevBtn, openRejBtn, finalBtn);
            reviewBox.appendChild(actionBar);

            const approveForm = el("div", "inline-panel-box hidden");
            const pctLabel = el("label", null, "Approved Project Completion Percentage (0-100)");
            const pctInput = el("input", "form-control");
            pctInput.type = "number";
            pctInput.min = "0";
            pctInput.max = "100";
            pctInput.value = String(currentProject.progressPercentage ?? 0);
            const appFb = el("input", "form-control");
            appFb.placeholder = "Approval note (optional)";
            const confirmApproveBtn = el("button", "btn btn-primary btn-sm", "Confirm Progress Approval");
            confirmApproveBtn.type = "button";
            approveForm.append(pctLabel, pctInput, appFb, confirmApproveBtn);
            reviewBox.appendChild(approveForm);

            const feedbackForm = el("div", "inline-panel-box hidden");
            const fbLabel = el("label", null, "Feedback / Reason (required, min 5 chars)");
            const fbInput = el("input", "form-control");
            fbInput.placeholder = "Enter clear revision feedback or rejection reason...";
            const fbSubmitBtn = el("button", "btn btn-danger btn-sm", "Submit");
            fbSubmitBtn.type = "button";
            feedbackForm.append(fbLabel, fbInput, fbSubmitBtn);
            reviewBox.appendChild(feedbackForm);

            let pendingMode = null;
            openApproveBtn.addEventListener("click", () => {
                feedbackForm.classList.add("hidden");
                approveForm.classList.toggle("hidden");
                if (!approveForm.classList.contains("hidden")) pctInput.focus();
            });
            openRevBtn.addEventListener("click", () => {
                approveForm.classList.add("hidden");
                pendingMode = "REVISION";
                fbLabel.textContent = "Revision Feedback (required, min 5 chars)";
                fbSubmitBtn.textContent = "Confirm Request Revision";
                fbSubmitBtn.className = "btn btn-secondary btn-sm";
                feedbackForm.classList.remove("hidden");
                fbInput.focus();
            });
            openRejBtn.addEventListener("click", () => {
                approveForm.classList.add("hidden");
                pendingMode = "REJECT";
                fbLabel.textContent = "Rejection Reason (required, min 5 chars)";
                fbSubmitBtn.textContent = "Confirm Reject Submission";
                fbSubmitBtn.className = "btn btn-danger btn-sm";
                feedbackForm.classList.remove("hidden");
                fbInput.focus();
            });

            confirmApproveBtn.addEventListener("click", () => withLock(confirmApproveBtn, async () => {
                const pct = Number(pctInput.value);
                if (!Number.isInteger(pct) || pct < 0 || pct > 100) {
                    showPageAlert("error", "Enter a whole progress percentage between 0 and 100.");
                    return;
                }
                const res = await apiRequest(`/api/v1/submissions/${s.id}/approve`, {
                    method: "POST",
                    body: { progressPercentage: pct, feedback: appFb.value.trim() || null }
                });
                showPageAlert(res.ok ? "success" : "error", res.payload.message);
                await refreshAll();
            }));

            fbSubmitBtn.addEventListener("click", () => withLock(fbSubmitBtn, async () => {
                const text = fbInput.value.trim();
                if (text.length < 5) {
                    showPageAlert("error", "Please provide at least 5 characters of feedback or reason.");
                    return;
                }
                const endpoint = pendingMode === "REJECT"
                    ? `/api/v1/submissions/${s.id}/reject`
                    : `/api/v1/submissions/${s.id}/request-revision`;
                const res = await apiRequest(endpoint, {
                    method: "POST",
                    body: { feedback: text }
                });
                showPageAlert(res.ok ? "info" : "error", res.payload.message);
                await refreshAll();
            }));

            finalBtn.addEventListener("click", () => withLock(finalBtn, async () => {
                const res = await apiRequest(`/api/v1/projects/${projectId}/complete`, {
                    method: "POST",
                    body: { submissionId: s.id, feedback: appFb.value.trim() || null }
                });
                showPageAlert(res.ok ? "success" : "error", res.payload.message);
                await refreshAll();
            }));

            card.appendChild(reviewBox);
        }
        list.appendChild(card);
    }
}

function paymentGuidanceMessage(pay) {
    switch (pay.status) {
        case "CONFIRMED_BY_BOTH":
            return { type: "success", text: "Payment is fully confirmed by both the payer and the recipient." };
        case "MARKED_PAID_BY_CREATOR":
            return { type: "warn", text: "Payer has confirmed payment made. Waiting for the recipient (freelancer) to independently confirm receipt." };
        case "PARTIALLY_PAID":
            return { type: "warn", text: `Partial payment recorded (${formatMoney(pay.paidAmount, pay.currency)} of ${formatMoney(pay.agreedAmount, pay.currency)}). Full agreed amount and dual confirmation are required to settle.` };
        case "DISPUTED":
            return { type: "error", text: "Payment is flagged as disputed. Review the reason in Payment History; the payer can record an updated transfer once resolved." };
        default:
            return { type: "info", text: "Payment not initiated yet. Once ready, the task creator (payer) can record the offline/UPI payment below." };
    }
}

async function loadPayment() {
    const summaryEl = document.getElementById("payment-summary");
    const milestonesEl = document.getElementById("milestones-list");
    const historyEl = document.getElementById("payment-history-list");
    const toggleHistBtn = document.getElementById("toggle-payment-history-btn");
    summaryEl.replaceChildren();
    milestonesEl.replaceChildren();
    historyEl.replaceChildren();

    const { ok, payload } = await apiRequest(`/api/v1/projects/${projectId}/payment`);
    if (!ok || !payload.success || !payload.data) {
        summaryEl.appendChild(el("div", "empty-state", payload.message || "Could not load payment ledger."));
        return;
    }

    const pay = payload.data;
    currentPayment = pay;
    const isPayer = currentUser.userId === pay.payerUserId;
    const isPayee = currentUser.userId === pay.payeeUserId;
    const isCancelled = currentProject?.status === "CANCELLED";

    const guidance = paymentGuidanceMessage(pay);
    summaryEl.appendChild(el("div", `alert alert-${guidance.type}`, guidance.text));

    const ledgerCard = el("div", "market-card");
    const top = el("div", "card-top");
    top.appendChild(el("strong", null,
        `Agreed: ${formatMoney(pay.agreedAmount, pay.currency)} · Recorded Paid: ${formatMoney(pay.paidAmount, pay.currency)}`));
    top.appendChild(paymentStatusPill(pay.status));
    ledgerCard.appendChild(top);

    const linkedTaskText = pay.taskId ? ` · Task #${pay.taskId}` : "";
    ledgerCard.appendChild(el("p", "card-meta",
        `Project #${pay.projectId}${linkedTaskText}${pay.projectTitle ? ` (${pay.projectTitle})` : ""}`));
    ledgerCard.appendChild(el("p", "card-meta",
        `Payer (Creator): ${pay.payerName} — ${pay.payerConfirmed ? `Confirmed on ${formatDate(pay.payerConfirmedAt)}` : "Not yet confirmed"}`));
    ledgerCard.appendChild(el("p", "card-meta",
        `Recipient (Freelancer): ${pay.payeeName} — ${pay.payeeConfirmed ? `Confirmed on ${formatDate(pay.payeeConfirmedAt)}` : "Not yet confirmed"}`));
    ledgerCard.appendChild(el("p", "card-meta",
        `Method: ${pay.paymentMethod || "Not recorded"} · Reference / UTR: ${pay.referenceNote || "-"}`));
    summaryEl.appendChild(ledgerCard);

    const payerForm = document.getElementById("payer-confirm-form");
    const payerAlreadySubmittedFull = pay.payerConfirmed && pay.status === "MARKED_PAID_BY_CREATOR";
    if (isPayer && !isCancelled && pay.status !== "CONFIRMED_BY_BOTH" && !payerAlreadySubmittedFull) {
        payerForm.classList.remove("hidden");
        document.getElementById("pay-amount").max = String(pay.agreedAmount);
        document.getElementById("pay-amount").value = String(pay.agreedAmount);
    } else {
        payerForm.classList.add("hidden");
    }

    const payeeWrap = document.getElementById("payee-confirm-wrap");
    if (isPayee && !isCancelled && pay.payerConfirmed && !pay.payeeConfirmed && pay.status !== "DISPUTED") {
        payeeWrap.classList.remove("hidden");
    } else {
        payeeWrap.classList.add("hidden");
    }

    const milestoneForm = document.getElementById("milestone-form");
    if ((isPayer || isPayee) && !isCancelled && pay.status !== "CONFIRMED_BY_BOTH") {
        milestoneForm.classList.remove("hidden");
    } else {
        milestoneForm.classList.add("hidden");
    }

    const disputeForm = document.getElementById("dispute-form");
    if ((isPayer || isPayee) && !isCancelled && pay.status !== "CONFIRMED_BY_BOTH" && pay.status !== "DISPUTED") {
        disputeForm.classList.remove("hidden");
    } else {
        disputeForm.classList.add("hidden");
    }

    if (pay.milestones && pay.milestones.length > 0) {
        milestonesEl.appendChild(el("h3", "page-section", "Milestones"));
        for (const m of pay.milestones) {
            const row = el("div", "market-card");
            const rTop = el("div", "card-top");
            rTop.appendChild(el("span", null, `${m.title} — ${formatMoney(m.amount, pay.currency)}`));
            rTop.appendChild(statusPill(m.status));
            row.appendChild(rTop);
            const rAct = el("div", "inline-actions");
            if (isPayer && !isCancelled && !m.payerConfirmed) {
                const btn = el("button", "btn btn-secondary btn-sm", "Mark Paid");
                btn.type = "button";
                btn.addEventListener("click", () => withLock(btn, async () => {
                    const res = await apiRequest(`/api/v1/payment-milestones/${m.id}/payer-confirm`, {
                        method: "POST",
                        body: { referenceNote: "Milestone paid" }
                    });
                    showPageAlert(res.ok ? "success" : "error", res.payload.message);
                    if (res.ok) await loadPayment();
                }));
                rAct.appendChild(btn);
            }
            if (isPayee && !isCancelled && m.payerConfirmed && !m.payeeConfirmed) {
                const btn = el("button", "btn btn-primary btn-sm", "Confirm Receipt");
                btn.type = "button";
                btn.addEventListener("click", () => withLock(btn, async () => {
                    const res = await apiRequest(`/api/v1/payment-milestones/${m.id}/payee-confirm`, {
                        method: "POST",
                        body: {}
                    });
                    showPageAlert(res.ok ? "success" : "error", res.payload.message);
                    if (res.ok) await loadPayment();
                }));
                rAct.appendChild(btn);
            }
            if (rAct.children.length > 0) row.appendChild(rAct);
            milestonesEl.appendChild(row);
        }
    }

    if (pay.history && pay.history.length > 0) {
        toggleHistBtn?.classList.remove("hidden");
        const wrap = el("div", "table-wrap");
        const table = el("table", "data-table");
        const thead = el("thead");
        const headRow = el("tr");
        headRow.append(
            el("th", null, "Date & Time"),
            el("th", null, "Participant"),
            el("th", null, "Action"),
            el("th", null, "Amount"),
            el("th", null, "Reference / Note")
        );
        thead.appendChild(headRow);
        table.appendChild(thead);

        const tbody = el("tbody");
        for (const h of pay.history) {
            const tr = el("tr");
            tr.append(
                el("td", null, formatDate(h.createdAt)),
                el("td", null, h.actorName),
                el("td", null, String(h.action || "").replaceAll("_", " ")),
                el("td", null, h.amount ? formatMoney(h.amount, pay.currency) : "-"),
                el("td", null, [h.referenceNote, h.note].filter(Boolean).join(" — ") || "-")
            );
            tbody.appendChild(tr);
        }
        table.appendChild(tbody);
        wrap.appendChild(table);
        historyEl.appendChild(wrap);
    } else {
        toggleHistBtn?.classList.add("hidden");
        historyEl.appendChild(el("div", "empty-state", "No payment history events recorded yet."));
    }
}

async function loadReviews() {
    const revForm = document.getElementById("review-form");
    const list = document.getElementById("project-reviews-list");
    list.replaceChildren();

    const { ok, payload } = await apiRequest(`/api/v1/projects/${projectId}/reviews`);
    if (!ok || !payload.success) return;

    const reviews = payload.data || [];
    const alreadyReviewed = reviews.some(r => r.reviewerUserId === currentUser.userId);
    if (currentProject.status === "COMPLETED" && !alreadyReviewed) {
        revForm.classList.remove("hidden");
    } else {
        revForm.classList.add("hidden");
    }

    if (reviews.length === 0) {
        list.appendChild(el("div", "empty-state",
            currentProject.status === "COMPLETED"
                ? "Project is complete! Submit the first peer review above."
                : "Reviews unlock once the project is marked COMPLETED."));
        return;
    }

    for (const r of reviews) {
        const card = el("div", "market-card");
        card.appendChild(el("strong", null, `${r.reviewerName} reviewed ${r.revieweeName} · ★ ${r.rating}/5`));
        card.appendChild(el("p", null, r.comment));
        card.appendChild(el("p", "card-meta", formatDate(r.createdAt)));
        list.appendChild(card);
    }
}

function bindForms() {
    const completeProjectBtn = document.getElementById("complete-project-btn");
    completeProjectBtn?.addEventListener("click", () => withLock(completeProjectBtn, async () => {
        const res = await apiRequest(`/api/v1/projects/${projectId}/complete`, {
            method: "POST",
            body: {}
        });
        showPageAlert(res.ok ? "success" : "error", res.payload.message);
        if (res.ok) await refreshAll();
    }));

    const cancelForm = document.getElementById("cancel-project-form");
    cancelForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        await withLock(submitBtnOf(cancelForm), async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/cancel`, {
                method: "POST",
                body: { reason: document.getElementById("cancel-reason-input").value.trim() }
            });
            showPageAlert(res.ok ? "info" : "error", res.payload.message);
            if (res.ok) await refreshAll();
        });
    });

    const subForm = document.getElementById("submit-work-form");
    subForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const title = document.getElementById("sub-title").value.trim();
        const summary = document.getElementById("sub-summary").value.trim();
        const filesInput = document.getElementById("sub-files");
        const selectedFiles = filesInput?.files ? Array.from(filesInput.files) : [];

        if (title.length < 3) {
            showPageAlert("error", "Work title must be at least 3 characters.");
            return;
        }
        if (summary.length < 10) {
            showPageAlert("error", "Work description must be at least 10 characters.");
            return;
        }
        if (selectedFiles.length > 5) {
            showPageAlert("error", "A maximum of 5 files can be attached per submission.");
            return;
        }
        for (const f of selectedFiles) {
            if (f.size > 10 * 1024 * 1024) {
                showPageAlert("error", `File "${f.name}" exceeds the 10 MB per-file size limit.`);
                return;
            }
        }

        const payloadObj = {
            title,
            summary,
            completedWork: document.getElementById("sub-completed").value.trim() || null,
            remainingWork: document.getElementById("sub-remaining").value.trim() || null,
            deliverableUrl: document.getElementById("sub-deliverable").value.trim() || null,
            demoUrl: document.getElementById("sub-demo").value.trim() || null,
            attachmentUrl: null
        };

        await withLock(submitBtnOf(subForm), async () => {
            const formData = new FormData();
            formData.append("payload", new Blob([JSON.stringify(payloadObj)], { type: "application/json" }));
            for (const f of selectedFiles) {
                formData.append("files", f);
            }
            const res = await apiRequest(`/api/v1/projects/${projectId}/submissions`, {
                method: "POST",
                body: formData,
                timeoutMs: 60000
            });
            showPageAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                subForm.reset();
                await refreshAll();
            }
        });
    });

    const payerForm = document.getElementById("payer-confirm-form");
    payerForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const paidAmount = Number(document.getElementById("pay-amount").value || 0);
        const confirmChecked = document.getElementById("pay-confirm-check")?.checked;
        if (!Number.isFinite(paidAmount) || paidAmount <= 0) {
            showPageAlert("error", "Enter a valid paid amount greater than zero.");
            return;
        }
        if (currentPayment && paidAmount > Number(currentPayment.agreedAmount)) {
            showPageAlert("error", `Paid amount cannot exceed the agreed budget (${formatMoney(currentPayment.agreedAmount, currentPayment.currency)}).`);
            return;
        }
        if (!confirmChecked) {
            showPageAlert("error", "Please confirm that you have sent the payment before submitting.");
            return;
        }
        await withLock(submitBtnOf(payerForm), async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/payment/payer-confirm`, {
                method: "POST",
                body: {
                    paidAmount,
                    paymentMethod: document.getElementById("pay-method").value,
                    referenceNote: document.getElementById("pay-ref").value.trim() || null,
                    note: document.getElementById("pay-note").value.trim() || null
                }
            });
            showPageAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                payerForm.reset();
                await loadPayment();
            }
        });
    });

    const payeeBtn = document.getElementById("payee-confirm-btn");
    payeeBtn.addEventListener("click", () => {
        const payeeChecked = document.getElementById("payee-confirm-check")?.checked;
        if (!payeeChecked) {
            showPageAlert("error", "Please check the confirmation box to confirm payment receipt.");
            return;
        }
        return withLock(payeeBtn, async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/payment/payee-confirm`, {
                method: "POST",
                body: { note: document.getElementById("payee-note").value.trim() || null }
            });
            showPageAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                document.getElementById("payee-confirm-check").checked = false;
                document.getElementById("payee-note").value = "";
                await loadPayment();
            }
        });
    });

    const toggleHistBtn = document.getElementById("toggle-payment-history-btn");
    const historyListEl = document.getElementById("payment-history-list");
    toggleHistBtn?.addEventListener("click", () => {
        if (!historyListEl) return;
        const willHide = !historyListEl.classList.contains("hidden");
        historyListEl.classList.toggle("hidden", willHide);
        toggleHistBtn.setAttribute("aria-expanded", String(!willHide));
        toggleHistBtn.textContent = willHide ? "View Payment History" : "Hide Payment History";
    });

    const milestoneForm = document.getElementById("milestone-form");
    milestoneForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        await withLock(submitBtnOf(milestoneForm), async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/payment/milestones`, {
                method: "POST",
                body: {
                    title: document.getElementById("ms-title").value.trim(),
                    amount: Number(document.getElementById("ms-amount").value || 0)
                }
            });
            showPageAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                milestoneForm.reset();
                await loadPayment();
            }
        });
    });

    const disputeForm = document.getElementById("dispute-form");
    disputeForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        await withLock(submitBtnOf(disputeForm), async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/payment/dispute`, {
                method: "POST",
                body: { reason: document.getElementById("dispute-reason").value.trim() }
            });
            showPageAlert(res.ok ? "info" : "error", res.payload.message);
            if (res.ok) {
                disputeForm.reset();
                await loadPayment();
            }
        });
    });

    const reviewForm = document.getElementById("review-form");
    reviewForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        await withLock(submitBtnOf(reviewForm), async () => {
            const res = await apiRequest(`/api/v1/projects/${projectId}/reviews`, {
                method: "POST",
                body: {
                    rating: Number(document.getElementById("rev-rating").value),
                    comment: document.getElementById("rev-comment").value.trim()
                }
            });
            showPageAlert(res.ok ? "success" : "error", res.payload.message);
            if (res.ok) {
                reviewForm.reset();
                await loadReviews();
            }
        });
    });
}

async function init() {
    currentUser = await initAppShell({ allowedRoles: ["STUDENT"] });
    if (!currentUser) return;
    const params = new URLSearchParams(window.location.search);
    projectId = Number(params.get("id"));
    if (!projectId) {
        showPageAlert("error", "Missing project ID.");
        return;
    }
    bindForms();
    await refreshAll();
}

init();
