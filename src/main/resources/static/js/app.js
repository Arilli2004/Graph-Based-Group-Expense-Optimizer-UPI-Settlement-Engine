(() => {
    "use strict";

    const state = {
        groups: [],
        activeGroupId: null,
        activeGroup: null,
        expenses: [],
        simplifyData: null,
        splitType: "EQUAL",
        graphMode: "split",
        beforeNetwork: null,
        afterNetwork: null,
        currentQrUpiLink: ""
    };

    const el = {
        groupSelect: document.getElementById("groupSelect"),
        openNewGroupBtn: document.getElementById("openNewGroupBtn"),
        newGroupModal: document.getElementById("newGroupModal"),
        closeNewGroupModalBtn: document.getElementById("closeNewGroupModalBtn"),
        cancelNewGroupBtn: document.getElementById("cancelNewGroupBtn"),
        newGroupForm: document.getElementById("newGroupForm"),
        newGroupName: document.getElementById("newGroupName"),

        kpiTotalSpend: document.getElementById("kpiTotalSpend"),
        kpiExpenseCount: document.getElementById("kpiExpenseCount"),
        kpiRawEdges: document.getElementById("kpiRawEdges"),
        kpiSimplifiedEdges: document.getElementById("kpiSimplifiedEdges"),
        kpiSavedCount: document.getElementById("kpiSavedCount"),
        kpiCycleCount: document.getElementById("kpiCycleCount"),

        memberCountBadge: document.getElementById("memberCountBadge"),
        membersList: document.getElementById("membersList"),
        addMemberForm: document.getElementById("addMemberForm"),
        memberName: document.getElementById("memberName"),
        memberUpi: document.getElementById("memberUpi"),
        memberEmail: document.getElementById("memberEmail"),

        addExpenseForm: document.getElementById("addExpenseForm"),
        expenseDesc: document.getElementById("expenseDesc"),
        expenseAmount: document.getElementById("expenseAmount"),
        expensePayer: document.getElementById("expensePayer"),
        splitEqualBtn: document.getElementById("splitEqualBtn"),
        splitExactBtn: document.getElementById("splitExactBtn"),
        splitParticipantsContainer: document.getElementById("splitParticipantsContainer"),
        exactSplitValidationRow: document.getElementById("exactSplitValidationRow"),
        exactSplitSumStatus: document.getElementById("exactSplitSumStatus"),

        cycleAlertBanner: document.getElementById("cycleAlertBanner"),
        cycleAlertList: document.getElementById("cycleAlertList"),
        graphsGrid: document.getElementById("graphsGrid"),
        beforeGraphCard: document.getElementById("beforeGraphCard"),
        afterGraphCard: document.getElementById("afterGraphCard"),
        beforeEdgeBadge: document.getElementById("beforeEdgeBadge"),
        afterEdgeBadge: document.getElementById("afterEdgeBadge"),
        beforeGraphCanvas: document.getElementById("beforeGraphCanvas"),
        afterGraphCanvas: document.getElementById("afterGraphCanvas"),

        settlementCardsContainer: document.getElementById("settlementCardsContainer"),
        ledgerCountBadge: document.getElementById("ledgerCountBadge"),
        expensesListContainer: document.getElementById("expensesListContainer"),

        qrModal: document.getElementById("qrModal"),
        closeQrModalBtn: document.getElementById("closeQrModalBtn"),
        qrModalSubtitle: document.getElementById("qrModalSubtitle"),
        qrCodeContainer: document.getElementById("qrCodeContainer"),
        qrAmountDisplay: document.getElementById("qrAmountDisplay"),
        qrReceiverUpi: document.getElementById("qrReceiverUpi"),
        qrOpenUpiAppLink: document.getElementById("qrOpenUpiAppLink"),
        qrCopyUriBtn: document.getElementById("qrCopyUriBtn"),
        toastContainer: document.getElementById("toastContainer")
    };

    function formatInr(value) {
        const num = Number(value || 0);
        return "₹" + num.toLocaleString("en-IN", {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        });
    }

    function escapeHtml(str) {
        const div = document.createElement("div");
        div.textContent = str == null ? "" : String(str);
        return div.innerHTML;
    }

    function showToast(message, type = "success") {
        const toast = document.createElement("div");
        const colorClasses = type === "error"
            ? "bg-rose-900 text-white border-rose-700"
            : "bg-slate-900 text-white border-slate-700";
        toast.className = `px-4 py-3 rounded-xl border shadow-lg text-sm font-medium flex items-center justify-between gap-3 ${colorClasses}`;
        toast.textContent = message;
        el.toastContainer.appendChild(toast);
        setTimeout(() => toast.remove(), 4000);
    }

    async function apiFetch(url, options = {}) {
        const response = await fetch(url, {
            headers: {
                "Content-Type": "application/json",
                ...(options.headers || {})
            },
            ...options
        });

        if (response.status === 204) {
            return null;
        }

        const payload = await response.json().catch(() => null);
        if (!response.ok) {
            const detailMsg = payload?.details?.length
                ? payload.details.join("; ")
                : (payload?.message || `Request failed (${response.status})`);
            throw new Error(detailMsg);
        }
        return payload;
    }

    async function loadGroups(selectGroupId = null) {
        state.groups = await apiFetch("/api/groups");
        renderGroupSelector();

        if (state.groups.length === 0) {
            state.activeGroupId = null;
            state.activeGroup = null;
            state.expenses = [];
            state.simplifyData = null;
            renderAll();
            return;
        }

        const targetId = selectGroupId || state.activeGroupId || state.groups[0].id;
        const exists = state.groups.some(g => g.id === Number(targetId));
        state.activeGroupId = exists ? Number(targetId) : state.groups[0].id;
        el.groupSelect.value = String(state.activeGroupId);
        await loadActiveGroupData();
    }

    async function loadActiveGroupData() {
        if (!state.activeGroupId) {
            return;
        }
        const [group, expenses, simplify] = await Promise.all([
            apiFetch(`/api/groups/${state.activeGroupId}`),
            apiFetch(`/api/groups/${state.activeGroupId}/expenses`),
            apiFetch(`/api/groups/${state.activeGroupId}/simplify`)
        ]);
        state.activeGroup = group;
        state.expenses = expenses;
        state.simplifyData = simplify;
        renderAll();
    }

    function renderGroupSelector() {
        if (state.groups.length === 0) {
            el.groupSelect.innerHTML = `<option value="">No groups yet</option>`;
            return;
        }
        el.groupSelect.innerHTML = state.groups
            .map(g => `<option value="${g.id}">${escapeHtml(g.groupName)} (${g.members.length} members)</option>`)
            .join("");
        if (state.activeGroupId) {
            el.groupSelect.value = String(state.activeGroupId);
        }
    }

    function renderAll() {
        renderKpis();
        renderMembers();
        renderExpenseFormControls();
        renderCycleBanner();
        renderGraphs();
        renderSettlementCards();
        renderExpensesLedger();
    }

    function renderKpis() {
        const s = state.simplifyData;
        if (!s) {
            el.kpiTotalSpend.textContent = "₹0.00";
            el.kpiExpenseCount.textContent = "0 recorded expenses";
            el.kpiRawEdges.textContent = "0";
            el.kpiSimplifiedEdges.textContent = "0";
            el.kpiSavedCount.textContent = "0";
            el.kpiCycleCount.textContent = "0 circular cycles detected";
            return;
        }
        el.kpiTotalSpend.textContent = formatInr(s.totalGroupSpend);
        el.kpiExpenseCount.textContent = `${state.expenses.length} recorded expense${state.expenses.length === 1 ? "" : "s"}`;
        el.kpiRawEdges.textContent = String(s.rawTransactionCount);
        el.kpiSimplifiedEdges.textContent = String(s.simplifiedTransactionCount);
        el.kpiSavedCount.textContent = String(s.transactionsSaved);
        const cycleCount = s.detectedCycles.length;
        el.kpiCycleCount.textContent = `${cycleCount} circular debt cycle${cycleCount === 1 ? "" : "s"}`;
    }

    function renderMembers() {
        const members = state.activeGroup?.members || [];
        el.memberCountBadge.textContent = String(members.length);

        if (members.length === 0) {
            el.membersList.innerHTML = `<li class="p-4 text-sm text-slate-500 text-center">No members yet. Add friends below.</li>`;
            return;
        }

        const balanceMap = new Map();
        (state.simplifyData?.netBalances || []).forEach(b => {
            balanceMap.set(b.user.id, b);
        });

        el.membersList.innerHTML = members.map(member => {
            const bal = balanceMap.get(member.id);
            const net = bal ? bal.netBalance : 0;
            const status = bal ? bal.status : "SETTLED";
            const initials = member.name
                .split(/\s+/)
                .filter(Boolean)
                .slice(0, 2)
                .map(part => part[0].toUpperCase())
                .join("");

            let badgeHtml = `<span class="text-xs font-mono font-semibold text-slate-500">Settled</span>`;
            if (status === "CREDITOR") {
                badgeHtml = `<span class="text-xs font-mono font-semibold text-emerald-700 bg-emerald-50 border border-emerald-200 px-2 py-0.5 rounded-md">+${formatInr(net)}</span>`;
            } else if (status === "DEBTOR") {
                badgeHtml = `<span class="text-xs font-mono font-semibold text-rose-700 bg-rose-50 border border-rose-200 px-2 py-0.5 rounded-md">-${formatInr(Math.abs(net))}</span>`;
            }

            return `
                <li class="px-5 py-3 flex items-center justify-between gap-3">
                    <div class="flex items-center gap-3 min-w-0">
                        <div class="w-8 h-8 rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100 flex items-center justify-center text-xs font-bold shrink-0">
                            ${escapeHtml(initials)}
                        </div>
                        <div class="min-w-0">
                            <p class="text-sm font-medium text-slate-900 truncate">${escapeHtml(member.name)}</p>
                            <p class="text-xs font-mono text-slate-500 truncate">${escapeHtml(member.upiId)}</p>
                        </div>
                    </div>
                    <div class="shrink-0">${badgeHtml}</div>
                </li>
            `;
        }).join("");
    }

    function renderExpenseFormControls() {
        const members = state.activeGroup?.members || [];
        if (members.length === 0) {
            el.expensePayer.innerHTML = `<option value="">Add members first</option>`;
            el.splitParticipantsContainer.innerHTML = `<p class="text-xs text-slate-500">Add at least two members to split expenses.</p>`;
            el.exactSplitValidationRow.classList.add("hidden");
            return;
        }

        const previousPayer = el.expensePayer.value;
        el.expensePayer.innerHTML = members
            .map(m => `<option value="${m.id}">${escapeHtml(m.name)}</option>`)
            .join("");
        if (previousPayer && members.some(m => String(m.id) === previousPayer)) {
            el.expensePayer.value = previousPayer;
        }

        if (state.splitType === "EQUAL") {
            el.exactSplitValidationRow.classList.add("hidden");
            el.splitParticipantsContainer.innerHTML = `
                <div class="flex items-center justify-between">
                    <span class="text-xs font-medium text-slate-600">Participants</span>
                    <button type="button" id="selectAllEqualBtn" class="text-xs font-medium text-indigo-600 hover:underline">Select all</button>
                </div>
                <div class="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-40 overflow-y-auto pr-1">
                    ${members.map(m => `
                        <label class="flex items-center gap-2 px-2.5 py-1.5 rounded-lg border border-slate-200 bg-slate-50 text-xs cursor-pointer hover:bg-slate-100">
                            <input type="checkbox" name="equalParticipant" value="${m.id}" checked
                                   class="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500">
                            <span class="truncate text-slate-800 font-medium">${escapeHtml(m.name)}</span>
                        </label>
                    `).join("")}
                </div>
            `;
            const selectAllBtn = document.getElementById("selectAllEqualBtn");
            if (selectAllBtn) {
                selectAllBtn.addEventListener("click", () => {
                    el.splitParticipantsContainer
                        .querySelectorAll('input[name="equalParticipant"]')
                        .forEach(cb => { cb.checked = true; });
                });
            }
        } else {
            el.exactSplitValidationRow.classList.remove("hidden");
            el.splitParticipantsContainer.innerHTML = `
                <div class="flex items-center justify-between">
                    <span class="text-xs font-medium text-slate-600">Exact Share per Member (₹)</span>
                    <button type="button" id="autoDistributeExactBtn" class="text-xs font-medium text-indigo-600 hover:underline">Split evenly</button>
                </div>
                <div class="space-y-2 max-h-48 overflow-y-auto pr-1">
                    ${members.map(m => `
                        <div class="flex items-center justify-between gap-2">
                            <label for="exact-${m.id}" class="text-xs font-medium text-slate-700 truncate flex-1">${escapeHtml(m.name)}</label>
                            <input id="exact-${m.id}" data-user-id="${m.id}" type="number" step="0.01" min="0" placeholder="0.00"
                                   class="exact-split-input w-28 rounded-lg border border-slate-300 px-2.5 py-1 text-xs font-mono text-right focus:outline-none focus:ring-2 focus:ring-indigo-500">
                        </div>
                    `).join("")}
                </div>
            `;

            el.splitParticipantsContainer.querySelectorAll(".exact-split-input").forEach(input => {
                input.addEventListener("input", updateExactSplitSumIndicator);
            });

            const autoBtn = document.getElementById("autoDistributeExactBtn");
            if (autoBtn) {
                autoBtn.addEventListener("click", () => {
                    const total = parseFloat(el.expenseAmount.value || "0");
                    const inputs = Array.from(el.splitParticipantsContainer.querySelectorAll(".exact-split-input"));
                    if (!total || total <= 0 || inputs.length === 0) {
                        return;
                    }
                    const totalPaise = Math.round(total * 100);
                    const base = Math.floor(totalPaise / inputs.length);
                    const rem = totalPaise % inputs.length;
                    inputs.forEach((inp, idx) => {
                        inp.value = ((base + (idx < rem ? 1 : 0)) / 100).toFixed(2);
                    });
                    updateExactSplitSumIndicator();
                });
            }
            updateExactSplitSumIndicator();
        }
    }

    function updateExactSplitSumIndicator() {
        if (state.splitType !== "EXACT") {
            return;
        }
        const total = parseFloat(el.expenseAmount.value || "0");
        const inputs = Array.from(el.splitParticipantsContainer.querySelectorAll(".exact-split-input"));
        const sum = inputs.reduce((acc, inp) => acc + (parseFloat(inp.value || "0") || 0), 0);

        el.exactSplitSumStatus.textContent = `${formatInr(sum)} / ${formatInr(total)}`;
        const matches = total > 0 && Math.abs(sum - total) <= 0.02;
        el.exactSplitSumStatus.className = matches
            ? "font-semibold text-emerald-700"
            : "font-semibold text-rose-600";
    }

    function renderCycleBanner() {
        const cycles = state.simplifyData?.detectedCycles || [];
        if (cycles.length === 0) {
            el.cycleAlertBanner.classList.add("hidden");
            el.cycleAlertList.innerHTML = "";
            return;
        }

        el.cycleAlertBanner.classList.remove("hidden");
        el.cycleAlertList.innerHTML = cycles.map(cycle => `
            <div>
                <span class="font-semibold">Circular debt loop detected:</span>
                <span class="font-mono">${escapeHtml(cycle.cyclePath)}</span>
                <span class="text-rose-700 font-medium">(${formatInr(cycle.bottleneckAmount)} loop eliminated)</span>
            </div>
        `).join("");
    }

    function buildCycleEdgeKeySet(cycles) {
        const keys = new Set();
        cycles.forEach(cycle => {
            const ids = cycle.cycleNodeIds || [];
            for (let i = 0; i < ids.length - 1; i++) {
                keys.add(`${ids[i]}->${ids[i + 1]}`);
            }
        });
        return keys;
    }

    function buildVisNodes(netBalances) {
        return (netBalances || []).map(entry => {
            const firstName = entry.user.name.split(/\s+/)[0];
            let bg = "#F1F5F9";
            let border = "#94A3B8";
            let fontColor = "#0F172A";
            let subLabel = "₹0";

            if (entry.status === "CREDITOR") {
                bg = "#ECFDF5";
                border = "#059669";
                fontColor = "#065F46";
                subLabel = `+₹${entry.netBalance.toFixed(0)}`;
            } else if (entry.status === "DEBTOR") {
                bg = "#FFF1F2";
                border = "#E11D48";
                fontColor = "#9F1239";
                subLabel = `-₹${Math.abs(entry.netBalance).toFixed(0)}`;
            }

            return {
                id: entry.user.id,
                label: `${firstName}\n(${subLabel})`,
                title: `${entry.user.name} (${entry.user.upiId}) • Net: ${formatInr(entry.netBalance)}`,
                shape: "box",
                margin: 10,
                borderWidth: 2,
                color: {
                    background: bg,
                    border: border,
                    highlight: { background: bg, border: "#4F46E5" }
                },
                font: {
                    color: fontColor,
                    size: 13,
                    face: "Inter, sans-serif",
                    bold: true
                },
                shapeProperties: { borderRadius: 10 }
            };
        });
    }

    function renderGraphs() {
        const s = state.simplifyData;
        if (!s) {
            return;
        }

        el.beforeEdgeBadge.textContent = `${s.rawDebtEdges.length} edge${s.rawDebtEdges.length === 1 ? "" : "s"}`;
        el.afterEdgeBadge.textContent = `${s.simplifiedTransactions.length} transfer${s.simplifiedTransactions.length === 1 ? "" : "s"}`;

        if (state.graphMode === "split") {
            el.graphsGrid.className = "p-4 grid grid-cols-1 md:grid-cols-2 gap-4 bg-slate-50/50";
            el.beforeGraphCard.classList.remove("hidden");
            el.afterGraphCard.classList.remove("hidden");
        } else if (state.graphMode === "before") {
            el.graphsGrid.className = "p-4 grid grid-cols-1 gap-4 bg-slate-50/50";
            el.beforeGraphCard.classList.remove("hidden");
            el.afterGraphCard.classList.add("hidden");
        } else {
            el.graphsGrid.className = "p-4 grid grid-cols-1 gap-4 bg-slate-50/50";
            el.beforeGraphCard.classList.add("hidden");
            el.afterGraphCard.classList.remove("hidden");
        }

        if (typeof vis === "undefined") {
            const fallback = `<div class="h-full flex items-center justify-center text-xs text-slate-500 p-4">Vis.js network library unavailable offline.</div>`;
            el.beforeGraphCanvas.innerHTML = fallback;
            el.afterGraphCanvas.innerHTML = fallback;
            return;
        }

        const nodes = buildVisNodes(s.netBalances);
        const cycleEdges = buildCycleEdgeKeySet(s.detectedCycles || []);

        const beforeEdges = s.rawDebtEdges.map((edge, idx) => {
            const isCycle = cycleEdges.has(`${edge.from.id}->${edge.to.id}`);
            return {
                id: `raw-${idx}`,
                from: edge.from.id,
                to: edge.to.id,
                label: `₹${edge.amount.toFixed(0)}`,
                title: `${edge.from.name} owes ${edge.to.name} ${formatInr(edge.amount)}${isCycle ? " (part of circular cycle)" : ""}`,
                arrows: { to: { enabled: true, scaleFactor: 0.85 } },
                dashes: isCycle,
                width: isCycle ? 2.6 : 1.8,
                color: {
                    color: isCycle ? "#E11D48" : "#64748B",
                    highlight: "#4F46E5"
                },
                font: {
                    size: 12,
                    face: "JetBrains Mono, monospace",
                    color: isCycle ? "#BE123C" : "#334155",
                    background: "#FFFFFF",
                    strokeWidth: 0
                },
                smooth: { type: "curvedCW", roundness: 0.16 }
            };
        });

        const afterEdges = s.simplifiedTransactions.map((tx, idx) => ({
            id: `opt-${idx}`,
            from: tx.from.id,
            to: tx.to.id,
            label: `₹${tx.amount.toFixed(0)}`,
            title: `${tx.from.name} pays ${tx.to.name} ${formatInr(tx.amount)}`,
            arrows: { to: { enabled: true, scaleFactor: 0.95 } },
            width: 2.6,
            color: { color: "#4F46E5", highlight: "#059669" },
            font: {
                size: 12,
                face: "JetBrains Mono, monospace",
                color: "#3730A3",
                background: "#FFFFFF",
                strokeWidth: 0
            },
            smooth: { type: "curvedCW", roundness: 0.14 }
        }));

        const networkOptions = {
            layout: { randomSeed: 42 },
            physics: {
                enabled: true,
                solver: "repulsion",
                repulsion: { nodeDistance: 155, springLength: 150, springConstant: 0.04 },
                stabilization: { iterations: 120 }
            },
            interaction: {
                hover: true,
                zoomView: false,
                dragNodes: true
            }
        };

        if (state.beforeNetwork) {
            state.beforeNetwork.destroy();
        }
        if (state.afterNetwork) {
            state.afterNetwork.destroy();
        }

        state.beforeNetwork = new vis.Network(
            el.beforeGraphCanvas,
            { nodes: new vis.DataSet(nodes), edges: new vis.DataSet(beforeEdges) },
            networkOptions
        );
        state.afterNetwork = new vis.Network(
            el.afterGraphCanvas,
            { nodes: new vis.DataSet(nodes), edges: new vis.DataSet(afterEdges) },
            networkOptions
        );
    }

    function renderSettlementCards() {
        const transactions = state.simplifyData?.simplifiedTransactions || [];
        if (transactions.length === 0) {
            el.settlementCardsContainer.innerHTML = `
                <div class="col-span-full py-8 text-center space-y-1">
                    <p class="text-sm font-semibold text-emerald-700">All balances are settled!</p>
                    <p class="text-xs text-slate-500">Zero UPI transfers required for this group right now.</p>
                </div>
            `;
            return;
        }

        el.settlementCardsContainer.innerHTML = transactions.map((tx, idx) => `
            <article class="rounded-xl border border-slate-200 bg-slate-50/70 p-4 flex flex-col justify-between gap-4 hover:border-indigo-200 transition-colors">
                <div class="flex items-start justify-between gap-3">
                    <div class="space-y-1 min-w-0">
                        <p class="text-sm text-slate-800 leading-snug">
                            <span class="font-semibold text-slate-900">${escapeHtml(tx.from.name)}</span>
                            <span class="text-slate-500">pays</span>
                            <span class="font-semibold text-slate-900">${escapeHtml(tx.to.name)}</span>
                        </p>
                        <p class="text-xs font-mono text-slate-500 truncate">UPI: ${escapeHtml(tx.to.upiId)}</p>
                    </div>
                    <span class="text-lg font-bold font-mono tabular-nums text-emerald-700 shrink-0">
                        ${formatInr(tx.amount)}
                    </span>
                </div>

                <div class="flex items-center gap-2">
                    <a href="${escapeHtml(tx.upiLink)}"
                       class="flex-1 inline-flex items-center justify-center gap-1.5 py-2 px-3 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-700 focus:outline-none focus:ring-2 focus:ring-emerald-500 transition-colors">
                        Pay via UPI
                    </a>
                    <button type="button" data-qr-idx="${idx}"
                            class="open-qr-btn inline-flex items-center justify-center gap-1 py-2 px-3 rounded-lg text-xs font-semibold bg-white border border-slate-300 text-slate-700 hover:bg-slate-100 focus:outline-none focus:ring-2 focus:ring-indigo-500 transition-colors">
                        QR Code
                    </button>
                </div>
            </article>
        `).join("");

        el.settlementCardsContainer.querySelectorAll(".open-qr-btn").forEach(btn => {
            btn.addEventListener("click", () => {
                const tx = transactions[Number(btn.dataset.qrIdx)];
                if (tx) {
                    openQrModal(tx);
                }
            });
        });
    }

    function renderExpensesLedger() {
        el.ledgerCountBadge.textContent = String(state.expenses.length);
        if (state.expenses.length === 0) {
            el.expensesListContainer.innerHTML = `<p class="p-6 text-sm text-slate-500 text-center">No expenses recorded in this group yet.</p>`;
            return;
        }

        el.expensesListContainer.innerHTML = state.expenses.map(exp => {
            const splitBadgeClass = exp.splitType === "EQUAL"
                ? "bg-indigo-50 text-indigo-700 border-indigo-200"
                : "bg-amber-50 text-amber-800 border-amber-200";
            const splitSummary = exp.splits
                .map(s => `${escapeHtml(s.user.name.split(/\s+/)[0])}: ${formatInr(s.owedAmount)}`)
                .join(" • ");

            return `
                <div class="px-5 py-3.5 flex flex-wrap items-center justify-between gap-3 hover:bg-slate-50/70">
                    <div class="min-w-0 flex-1 space-y-1">
                        <div class="flex items-center gap-2 flex-wrap">
                            <p class="text-sm font-semibold text-slate-900">${escapeHtml(exp.description)}</p>
                            <span class="px-2 py-0.5 rounded text-[10px] font-mono font-semibold border ${splitBadgeClass}">
                                ${escapeHtml(exp.splitType)}
                            </span>
                        </div>
                        <p class="text-xs text-slate-500">
                            Paid by <span class="font-medium text-slate-700">${escapeHtml(exp.paidBy.name)}</span>
                            <span class="mx-1">·</span>
                            <span>${splitSummary}</span>
                        </p>
                    </div>
                    <div class="flex items-center gap-3 shrink-0">
                        <span class="text-sm font-bold font-mono tabular-nums text-slate-900">${formatInr(exp.amount)}</span>
                        <button type="button" data-delete-expense="${exp.id}"
                                title="Delete expense"
                                aria-label="Delete ${escapeHtml(exp.description)}"
                                class="delete-expense-btn p-1.5 rounded-lg text-slate-400 hover:text-rose-600 hover:bg-rose-50 transition-colors">
                            <svg class="w-4 h-4" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24">
                                <path stroke-linecap="round" stroke-linejoin="round" d="m14.74 9-.346 9m-4.788 0L9.26 9m9.968-3.21c.342.052.682.107 1.022.166m-1.022-.165L18.16 19.673a2.25 2.25 0 0 1-2.244 2.077H8.084a2.25 2.25 0 0 1-2.244-2.077L4.772 5.79m14.456 0a48.108 48.108 0 0 0-3.478-.397m-12 .562c.34-.059.68-.114 1.022-.165m0 0a48.11 48.11 0 0 1 3.478-.397m7.5 0v-.916c0-1.18-.91-2.164-2.09-2.201a51.964 51.964 0 0 0-3.32 0c-1.18.037-2.09 1.022-2.09 2.201v.916m7.5 0a48.667 48.667 0 0 0-7.5 0"></path>
                            </svg>
                        </button>
                    </div>
                </div>
            `;
        }).join("");

        el.expensesListContainer.querySelectorAll(".delete-expense-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                const expenseId = Number(btn.dataset.deleteExpense);
                try {
                    await apiFetch(`/api/groups/${state.activeGroupId}/expenses/${expenseId}`, {
                        method: "DELETE"
                    });
                    showToast("Expense removed and debt graph recalculated.");
                    await loadGroups(state.activeGroupId);
                } catch (err) {
                    showToast(err.message, "error");
                }
            });
        });
    }

    function openQrModal(tx) {
        state.currentQrUpiLink = tx.upiLink;
        el.qrModalSubtitle.textContent = `${tx.from.name} -> ${tx.to.name}`;
        el.qrAmountDisplay.textContent = formatInr(tx.amount);
        el.qrReceiverUpi.textContent = tx.to.upiId;
        el.qrOpenUpiAppLink.href = tx.upiLink;

        el.qrCodeContainer.innerHTML = "";
        if (typeof QRCode !== "undefined") {
            new QRCode(el.qrCodeContainer, {
                text: tx.upiLink,
                width: 184,
                height: 184,
                colorDark: "#0F172A",
                colorLight: "#FFFFFF",
                correctLevel: QRCode.CorrectLevel.M
            });
        } else {
            el.qrCodeContainer.innerHTML = `<p class="text-xs text-slate-500 p-4">QR generator unavailable offline.</p>`;
        }
        el.qrModal.classList.remove("hidden");
    }

    function bindEvents() {
        el.groupSelect.addEventListener("change", async (e) => {
            state.activeGroupId = Number(e.target.value);
            await loadActiveGroupData();
        });

        el.openNewGroupBtn.addEventListener("click", () => {
            el.newGroupModal.classList.remove("hidden");
            el.newGroupName.focus();
        });
        [el.closeNewGroupModalBtn, el.cancelNewGroupBtn].forEach(btn => {
            btn.addEventListener("click", () => el.newGroupModal.classList.add("hidden"));
        });
        el.closeQrModalBtn.addEventListener("click", () => el.qrModal.classList.add("hidden"));

        document.addEventListener("keydown", (e) => {
            if (e.key === "Escape") {
                el.newGroupModal.classList.add("hidden");
                el.qrModal.classList.add("hidden");
            }
        });

        el.qrCopyUriBtn.addEventListener("click", async () => {
            if (!state.currentQrUpiLink) {
                return;
            }
            try {
                await navigator.clipboard.writeText(state.currentQrUpiLink);
                showToast("UPI payment link copied to clipboard.");
            } catch {
                showToast("Unable to copy automatically — use Open UPI App.", "error");
            }
        });

        el.newGroupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            try {
                const created = await apiFetch("/api/groups", {
                    method: "POST",
                    body: JSON.stringify({ groupName: el.newGroupName.value })
                });
                el.newGroupName.value = "";
                el.newGroupModal.classList.add("hidden");
                showToast(`Created group "${created.groupName}".`);
                await loadGroups(created.id);
            } catch (err) {
                showToast(err.message, "error");
            }
        });

        el.addMemberForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            if (!state.activeGroupId) {
                showToast("Create or select a group first.", "error");
                return;
            }
            try {
                await apiFetch(`/api/groups/${state.activeGroupId}/members`, {
                    method: "POST",
                    body: JSON.stringify({
                        name: el.memberName.value,
                        upiId: el.memberUpi.value,
                        email: el.memberEmail.value || null
                    })
                });
                el.addMemberForm.reset();
                showToast("Member added to group.");
                await loadGroups(state.activeGroupId);
            } catch (err) {
                showToast(err.message, "error");
            }
        });

        document.querySelectorAll(".split-toggle-btn").forEach(btn => {
            btn.addEventListener("click", () => {
                state.splitType = btn.dataset.split;
                document.querySelectorAll(".split-toggle-btn").forEach(b => {
                    const active = b.dataset.split === state.splitType;
                    b.className = active
                        ? "split-toggle-btn py-1.5 text-xs font-semibold rounded-md bg-white text-slate-900 shadow-xs transition-all"
                        : "split-toggle-btn py-1.5 text-xs font-semibold rounded-md text-slate-600 hover:text-slate-900 transition-all";
                });
                renderExpenseFormControls();
            });
        });

        el.expenseAmount.addEventListener("input", updateExactSplitSumIndicator);

        el.addExpenseForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            if (!state.activeGroupId) {
                showToast("Create or select a group first.", "error");
                return;
            }

            const amount = parseFloat(el.expenseAmount.value);
            const paidByUserId = Number(el.expensePayer.value);
            const payload = {
                description: el.expenseDesc.value,
                amount,
                paidByUserId,
                splitType: state.splitType
            };

            if (state.splitType === "EQUAL") {
                const selectedIds = Array.from(
                    el.splitParticipantsContainer.querySelectorAll('input[name="equalParticipant"]:checked')
                ).map(cb => Number(cb.value));
                if (selectedIds.length === 0) {
                    showToast("Select at least one participant to split equally.", "error");
                    return;
                }
                payload.participantUserIds = selectedIds;
            } else {
                const exactSplits = {};
                el.splitParticipantsContainer.querySelectorAll(".exact-split-input").forEach(inp => {
                    const val = parseFloat(inp.value || "0");
                    if (val > 0) {
                        exactSplits[Number(inp.dataset.userId)] = val;
                    }
                });
                payload.exactSplits = exactSplits;
            }

            try {
                await apiFetch(`/api/groups/${state.activeGroupId}/expenses`, {
                    method: "POST",
                    body: JSON.stringify(payload)
                });
                el.expenseDesc.value = "";
                el.expenseAmount.value = "";
                showToast("Expense recorded and debt graph optimized.");
                await loadGroups(state.activeGroupId);
            } catch (err) {
                showToast(err.message, "error");
            }
        });

        document.querySelectorAll(".graph-mode-btn").forEach(btn => {
            btn.addEventListener("click", () => {
                state.graphMode = btn.dataset.graphMode;
                document.querySelectorAll(".graph-mode-btn").forEach(b => {
                    const active = b.dataset.graphMode === state.graphMode;
                    b.className = active
                        ? "graph-mode-btn px-2.5 py-1 text-xs font-semibold rounded-md bg-white text-slate-900 shadow-xs"
                        : "graph-mode-btn px-2.5 py-1 text-xs font-semibold rounded-md text-slate-600 hover:text-slate-900";
                });
                renderGraphs();
            });
        });
    }

    document.addEventListener("DOMContentLoaded", async () => {
        bindEvents();
        try {
            await loadGroups();
        } catch (err) {
            showToast(err.message || "Failed to load SplitGraph data", "error");
        }
    });
})();
