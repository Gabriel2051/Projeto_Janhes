/* =====================================================================
   BALCÃO JANHES — Cliente
   ===================================================================== */

const API = "/api/v1";
const STATUS_LABEL = {
    PENDENTE: "Pendente",
    PREPARANDO: "Preparando",
    SAIU_PARA_ENTREGA: "Saiu p/ entrega",
    ENTREGUE: "Entregue",
    CANCELADO: "Cancelado",
    CONCLUIDO: "Concluído"
};
const CATEGORY_LABEL = {
    LANCHES: "Lanches",
    BEBIDAS: "Bebidas",
    SOBREMESAS: "Sobremesas",
    COMBOS: "Combos",
    OUTROS: "Outros"
};
const CATEGORY_EMOJI = {
    LANCHES: "🍔",
    BEBIDAS: "🥤",
    SOBREMESAS: "🍰",
    COMBOS: "🍟",
    OUTROS: "🍽"
};
const PAYMENT_LABEL = {
    DINHEIRO: "Dinheiro",
    PIX: "Pix",
    CARTAO_CREDITO: "Crédito",
    CARTAO_DEBITO: "Débito",
    VALE_REFEICAO: "Vale"
};

const state = {
    accessToken: null,
    currentUser: null,
    products: [],
    orders: [],
    expenses: [],
    notes: [],
    reminders: [],
    users: [],
    orderItems: []
};

const $ = (id) => document.getElementById(id);
const money = (v) => Number(v || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
const today = () => new Date().toISOString().slice(0, 10);
const nowLocal = () => {
    const d = new Date();
    const pad = (n) => String(n).padStart(2, "0");
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
};
const pageItems = (data) => Array.isArray(data) ? data : (data?.content || []);

function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, (c) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    }[c]));
}

function cookie(name) {
    return document.cookie.split("; ").find((c) => c.startsWith(`${name}=`))?.split("=")[1];
}

let csrfTokenMemory = null;

async function ensureCsrf() {
    if (!cookie("XSRF-TOKEN") && !csrfTokenMemory) {
        try {
            const res = await fetch("/api/auth/csrf", { credentials: "include" });
            if (res.ok) {
                const data = await res.json();
                if (data.token) csrfTokenMemory = data.token;
            }
        } catch {}
    }
}

async function api(path, options = {}) {
    const { skipAuthRefresh = false, skipLogout = false, ...rest } = options;
    const headers = { "Content-Type": "application/json", ...(options.headers || {}) };
    if (state.accessToken) headers.Authorization = `Bearer ${state.accessToken}`;
    const xsrf = cookie("XSRF-TOKEN") || csrfTokenMemory;
    if (xsrf) headers["X-XSRF-TOKEN"] = decodeURIComponent(xsrf);
    let response = await fetch(path, { ...rest, credentials: "include", headers });
    if (response.status === 401 && !skipAuthRefresh) {
        const ok = await refreshSession().then(() => true).catch(() => false);
        if (ok) {
            headers.Authorization = `Bearer ${state.accessToken}`;
            response = await fetch(path, { ...rest, credentials: "include", headers });
        }
    }
    if (response.status === 401) {
        if (!skipLogout) await logout("Sessão expirada. Faça login novamente.");
        throw new Error("Sessão expirada.");
    }
    if (response.status === 403) throw new Error(await errorMessage(response, "Acesso negado para esta operação."));
    if (!response.ok) throw new Error(await errorMessage(response, "Erro na operação"));
    if (response.status === 204 || response.headers.get("content-length") === "0") return null;
    return response.headers.get("content-type")?.includes("application/json") ? response.json() : response.blob();
}

async function errorMessage(response, fallback) {
    try {
        const json = await response.clone().json();
        if (json.fields && typeof json.fields === "object") {
            const fieldList = Object.entries(json.fields)
                .map(([f, m]) => `${f}: ${m}`).join(", ");
            return `${json.message || fallback} (${fieldList})`;
        }
        return json.message || fallback;
    } catch { return fallback; }
}

async function refreshSession() {
    const data = await api("/api/auth/refresh", { method: "POST", skipAuthRefresh: true, skipLogout: true });
    state.accessToken = data.accessToken;
    if (data.username) state.currentUser = data;
}

/* ============================== TOASTS / UI ============================== */

const toastIcons = {
    success: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12l4 4 10-10"/></svg>',
    error: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 7v6M12 16.5v.5"/></svg>',
    info: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 8v.5M12 11v6"/></svg>'
};

function toast(message, type = "info", duration = 4000) {
    const wrap = $("toasts");
    const el = document.createElement("div");
    el.className = `toast ${type}`;
    el.innerHTML = `<span class="toast-ico">${toastIcons[type] || toastIcons.info}</span><span>${escapeHtml(message)}</span>`;
    wrap.appendChild(el);
    setTimeout(() => {
        el.classList.add("leaving");
        setTimeout(() => el.remove(), 240);
    }, duration);
}

function showError(error) {
    const msg = error?.message || error || "Algo deu errado.";
    $("message").textContent = msg;
    toast(msg, "error", 5000);
    setTimeout(() => { if ($("message").textContent === msg) $("message").textContent = ""; }, 6000);
}

function confirmModal({ title = "Tem certeza?", body = "Essa ação não pode ser desfeita.", confirmText = "Confirmar", danger = true } = {}) {
    return new Promise((resolve) => {
        const modal = $("modal");
        $("modal-title").textContent = title;
        $("modal-body").textContent = body;
        const btn = $("modal-confirm");
        btn.textContent = confirmText;
        btn.className = `btn ${danger ? "btn-danger" : "btn-primary"}`;
        modal.hidden = false;
        modal.setAttribute("aria-hidden", "false");

        const cleanup = (val) => {
            modal.hidden = true;
            modal.setAttribute("aria-hidden", "true");
            btn.removeEventListener("click", onConfirm);
            modal.querySelectorAll("[data-modal-close]").forEach((el) => el.removeEventListener("click", onCancel));
            document.removeEventListener("keydown", onKey);
            resolve(val);
        };
        const onConfirm = () => cleanup(true);
        const onCancel = () => cleanup(false);
        const onKey = (e) => { if (e.key === "Escape") cleanup(false); };
        btn.addEventListener("click", onConfirm);
        modal.querySelectorAll("[data-modal-close]").forEach((el) => el.addEventListener("click", onCancel));
        document.addEventListener("keydown", onKey);
        setTimeout(() => btn.focus(), 30);
    });
}

/* ============================== AUTH ============================== */

function openApp() {
    document.body.classList.remove("locked");
    updateWhoAmI();
    startClock();
}

async function logout(message = "") {
    try { await api("/api/auth/logout", { method: "POST", skipAuthRefresh: true, skipLogout: true }); } catch {}
    state.accessToken = null;
    state.currentUser = null;
    document.body.classList.add("locked");
    $("who-am-i").hidden = true;
    $("login-message").textContent = message;
    $("password").value = "";
    $("username").focus();
}

function updateWhoAmI() {
    if (!state.currentUser?.username) {
        $("who-am-i").hidden = true;
        return;
    }
    const u = state.currentUser;
    $("who-am-i").hidden = false;
    $("who-avatar").textContent = (u.username || "?").charAt(0).toUpperCase();
    $("who-name").textContent = u.username;
    const roleMap = { ADMIN: "Administrador", GERENTE: "Gerente", FUNCIONARIO: "Funcionário" };
    $("who-role").textContent = roleMap[u.role] || u.role;
}

/* ============================== CLOCK ============================== */

let clockTimer = null;
function startClock() {
    if (clockTimer) clearInterval(clockTimer);
    const tick = () => {
        const d = new Date();
        $("live-clock").textContent = d.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" });
    };
    tick();
    clockTimer = setInterval(tick, 30000);
}

/* ============================== LOADERS ============================== */

async function loadAll() {
    const [products, orders, expenses, notes, reminders, users, dashboard] = await Promise.all([
        api(`${API}/products?size=200`).catch(() => []),
        api(`${API}/orders?size=200`).catch(() => []),
        api(`${API}/expenses`).catch(() => []),
        api(`${API}/notes`).catch(() => []),
        api(`${API}/reminders`).catch(() => []),
        api(`${API}/users?size=100`).catch(() => []),
        api(`${API}/finance/dashboard`).catch(() => ({}))
    ]);
    state.products = pageItems(products);
    state.orders = pageItems(orders);
    state.expenses = Array.isArray(expenses) ? expenses : (expenses?.content || []);
    state.notes = Array.isArray(notes) ? notes : (notes?.content || []);
    state.reminders = Array.isArray(reminders) ? reminders : (reminders?.content || []);
    state.users = pageItems(users);
    renderAll();
    renderDashboard(dashboard);
    fillProducts();
    updateBadges();
    openApp();
}

function renderAll() {
    renderProducts();
    renderOrders();
    renderExpenses();
    renderNotes();
    renderReminders();
    renderUsers();
    updateOrderTotals();
}

/* ============================== DASHBOARD ============================== */

function renderDashboard(data) {
    if (!data) return;
    $("m-sales").textContent = money(data.vendasDia);
    $("m-open").textContent = (data.pedidosPendentes || 0) + (data.pedidosPreparando || 0);
    $("m-open-sub").textContent = `${data.pedidosPendentes || 0} pendente(s) • ${data.pedidosPreparando || 0} preparando`;
    $("m-cash").textContent = money(data.caixaAtual?.total || 0);
    const caixa = data.caixaAtual || {};
    const subCash = (caixa.pix && Number(caixa.pix) > 0)
        ? `Pix ${money(caixa.pix)}`
        : (caixa.dinheiro && Number(caixa.dinheiro) > 0 ? `Dinheiro ${money(caixa.dinheiro)}` : "Aguardando vendas");
    $("m-cash-sub").textContent = subCash;
    $("m-profit").textContent = money(data.lucroMes);

    const paidToday = state.orders.filter((o) => o.status === "ENTREGUE" && o.paidAt && o.paidAt.startsWith(today()));
    $("m-sales-sub").textContent = `${paidToday.length} pedido(s) pago(s) hoje`;

    $("dashboard-alerts").innerHTML = data.alertas?.length
        ? data.alertas.map(reminderRow).join("")
        : `<div class="empty">
               <span class="empty-ico" aria-hidden="true">☕</span>
               <strong>Tudo em dia</strong>
               <small>Nenhum lembrete nas próximas 24 horas.</small>
           </div>`;

    // Top products
    const counts = new Map();
    paidToday.forEach((o) => o.items?.forEach((it) => {
        counts.set(it.productName, (counts.get(it.productName) || 0) + it.quantity);
    }));
    const top = [...counts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 5);
    $("dashboard-top-products").innerHTML = top.length
        ? top.map(([name, qty], i) => `
            <div class="row-card">
                <span><strong style="font-family:var(--font-mono);color:var(--c-terracotta);margin-right:8px">#${i + 1}</strong>${escapeHtml(name)}</span>
                <strong>${qty}×</strong>
            </div>`).join("")
        : `<div class="empty">
               <span class="empty-ico" aria-hidden="true">🍔</span>
               <strong>Sem dados ainda</strong>
               <small>Comece a registrar pedidos pagos.</small>
           </div>`;
}

function reminderRow(r) {
    const due = new Date(r.dueAt);
    const klass = reminderClass(r);
    return `<div class="row-card ${klass}">
        <span><strong>${escapeHtml(r.description)}</strong><br><small class="muted">${due.toLocaleString("pt-BR")}</small></span>
        <strong>${statusBadge(r.status)}</strong>
    </div>`;
}

function updateBadges() {
    const open = state.orders.filter((o) => o.status === "PENDENTE" || o.status === "PREPARANDO").length;
    const rem = state.reminders.filter((r) => r.status === "PENDENTE").length;
    setBadge("badge-orders", open);
    setBadge("badge-reminders", rem);
}

function setBadge(id, n) {
    const el = $(id);
    if (!el) return;
    if (n > 0) { el.textContent = n > 99 ? "99+" : n; el.hidden = false; }
    else { el.hidden = true; }
}

/* ============================== PRODUCTS ============================== */

function fillProducts() {
    const selectedIds = new Set(state.orderItems.map((i) => Number(i.productId)));
    const opts = state.products
        .filter((p) => p.active && (p.stockQuantity > 0 || selectedIds.has(p.id)))
        .map((p) => `<option value="${p.id}">${escapeHtml(p.name)} — ${money(p.price)} (Estoque: ${p.stockQuantity})</option>`)
        .join("");
    $("order-product").innerHTML = opts || `<option value="">Nenhum produto disponível</option>`;
}

function renderProducts() {
    const term = $("product-search")?.value?.toLowerCase() || "";
    const cat = $("product-filter-category")?.value || "";
    const list = state.products
        .filter((p) => p.name.toLowerCase().includes(term))
        .filter((p) => !cat || p.category === cat)
        .sort((a, b) => a.name.localeCompare(b.name));

    $("products-list").innerHTML = list.length
        ? list.map(productCard).join("")
        : `<div class="empty"><span class="empty-ico">🍽</span><strong>Cardápio vazio</strong><small>Nenhum produto encontrado.</small></div>`;
}

function productCard(p) {
    const stockKlass = p.stockQuantity === 0 ? "out" : (p.lowStock ? "low" : "ok");
    const stockLabel = p.stockQuantity === 0 ? "Esgotado" : (p.lowStock ? "Estoque baixo" : "Em estoque");
    const media = p.imageUrl
        ? `<img src="${escapeHtml(p.imageUrl)}" alt="${escapeHtml(p.name)}" loading="lazy" onerror="this.replaceWith(Object.assign(document.createElement('div'),{className:'food-placeholder',textContent:'${CATEGORY_EMOJI[p.category] || "🍽"}'}))">`
        : `<div class="food-placeholder">${CATEGORY_EMOJI[p.category] || "🍽"}</div>`;
    return `
    <article class="product-card">
        <div class="product-card-media">${media}</div>
        <div class="product-card-body">
            <h3>${escapeHtml(p.name)}</h3>
            <p>${escapeHtml(p.description || (CATEGORY_LABEL[p.category] || "Sem descrição"))}</p>
            <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:4px">
                <span class="status status-concluido">${CATEGORY_LABEL[p.category] || p.category}</span>
                ${p.active ? '<span class="status status-concluido">Disponível</span>' : '<span class="status status-cancelado">Inativo</span>'}
            </div>
            <div class="price">${money(p.price)}</div>
        </div>
        <div class="product-card-foot">
            <span class="stock-tag ${stockKlass}">${stockLabel} • ${p.stockQuantity}</span>
            <div class="actions">
                <button class="action-btn" data-action="edit-product" data-id="${p.id}" title="Editar" aria-label="Editar">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                </button>
                <button class="action-btn danger" data-action="remove" data-path="${API}/products/${p.id}" title="Excluir" aria-label="Excluir">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>
                </button>
            </div>
        </div>
    </article>`;
}

/* ============================== ORDERS ============================== */

function renderOrders() {
    const term = $("order-search")?.value?.toLowerCase() || "";
    const status = $("order-filter-status")?.value || "";
    const orders = state.orders
        .filter((o) => !term || o.customerName.toLowerCase().includes(term))
        .filter((o) => !status || o.status === status)
        .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));

    $("orders-table").innerHTML = orders.length
        ? orders.map((o) => `
        <tr>
            <td>
                <strong>#${o.id} • ${escapeHtml(o.customerName)}</strong>
                <small>${o.items.map((i) => `${i.quantity}× ${escapeHtml(i.productName)}`).join(", ")}</small>
                ${o.notes ? `<br><small class="muted">📝 ${escapeHtml(o.notes)}</small>` : ""}
            </td>
            <td>${statusBadge(o.status)}</td>
            <td><span class="payment-pill">${PAYMENT_LABEL[o.paymentMethod] || o.paymentMethod}</span></td>
            <td class="num">${money(o.total)}</td>
            <td class="end">
                <div class="actions" style="justify-content:flex-end">
                    <button class="action-btn" data-action="edit-order" data-id="${o.id}" title="Editar" aria-label="Editar">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                    </button>
                    <button class="action-btn danger" data-action="remove" data-path="${API}/orders/${o.id}" title="Excluir" aria-label="Excluir">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>
                    </button>
                </div>
            </td>
        </tr>`).join("")
        : `<tr><td colspan="5" style="text-align:center;padding:32px"><div class="empty" style="border:0;background:transparent"><span class="empty-ico">📋</span><strong>Nenhum pedido</strong><small>Tente ajustar a busca ou filtros.</small></div></td></tr>`;
}

function renderOrderItems() {
    if (!state.orderItems.length) {
        $("order-items").innerHTML = `<div class="empty" style="padding:14px"><span class="empty-ico">🛒</span><strong>Sem itens</strong><small>Adicione produtos abaixo.</small></div>`;
    } else {
        $("order-items").innerHTML = state.orderItems.map((item, idx) => {
            const p = state.products.find((x) => x.id == item.productId);
            return `<div class="row-card">
                <span><strong>${item.quantity}×</strong> ${escapeHtml(p?.name || "Produto")} <small class="muted">${money(p?.price || 0)} un.</small></span>
                <strong>${money((p?.price || 0) * item.quantity)}</strong>
                <button class="action-btn danger" data-action="remove-order-item" data-index="${idx}" title="Remover" aria-label="Remover">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 6l12 12M18 6L6 18"/></svg>
                </button>
            </div>`;
        }).join("");
    }
    updateOrderTotals();
}

function updateOrderTotals() {
    let subtotal = 0;
    state.orderItems.forEach((item) => {
        const p = state.products.find((x) => x.id == item.productId);
        if (p) subtotal += Number(p.price) * item.quantity;
    });
    const paid = Number($("order-paid")?.value || 0);
    const change = ($("order-payment")?.value === "DINHEIRO" && paid > subtotal) ? paid - subtotal : 0;
    $("order-subtotal").textContent = money(subtotal);
    $("order-change").textContent = money(change);
    $("order-total").textContent = money(subtotal);
}

/* ============================== EXPENSES / NOTES / REMINDERS ============================== */

function renderExpenses() {
    $("expenses-table").innerHTML = state.expenses.length
        ? state.expenses.map((e) => `
        <tr>
            <td><strong>${escapeHtml(e.description)}</strong></td>
            <td>${new Date(e.expenseDate + "T00:00").toLocaleDateString("pt-BR")}</td>
            <td class="num" style="color:var(--c-oven-deep)">${money(e.amount)}</td>
            <td class="end">
                <div class="actions" style="justify-content:flex-end">
                    <button class="action-btn" data-action="edit-expense" data-id="${e.id}" title="Editar" aria-label="Editar">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                    </button>
                    <button class="action-btn danger" data-action="remove" data-path="${API}/expenses/${e.id}" title="Excluir" aria-label="Excluir">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>
                    </button>
                </div>
            </td>
        </tr>`).join("")
        : `<tr><td colspan="4" style="text-align:center;padding:24px;color:var(--c-muted)">Nenhum gasto registrado.</td></tr>`;
}

function renderNotes() {
    $("notes-list").innerHTML = state.notes.length
        ? state.notes.map((n) => `
        <article class="note-card">
            <h3>${escapeHtml(n.title)}</h3>
            <p>${escapeHtml(n.content || "")}</p>
            <div class="meta">
                <span>Atualizado</span>
                <strong>${new Date(n.updatedAt).toLocaleString("pt-BR")}</strong>
            </div>
            <div class="actions" style="margin-top:auto">
                <button class="action-btn" data-action="edit-note" data-id="${n.id}" title="Editar">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                </button>
                <button class="action-btn danger" data-action="remove" data-path="${API}/notes/${n.id}" title="Excluir">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>
                </button>
            </div>
        </article>`).join("")
        : `<div class="empty"><span class="empty-ico">📌</span><strong>Mural vazio</strong><small>Recados internos aparecem aqui.</small></div>`;
}

function reminderClass(r) {
    if (r.status === "CONCLUIDO") return "";
    const due = new Date(r.dueAt).getTime();
    if (due < Date.now()) return "late";
    if (due - Date.now() < 24 * 60 * 60 * 1000) return "warn";
    return "";
}

function statusBadge(status) {
    const map = {
        PENDENTE: "status-pendente",
        PREPARANDO: "status-preparando",
        SAIU_PARA_ENTREGA: "status-saiu",
        ENTREGUE: "status-entregue",
        CANCELADO: "status-cancelado",
        CONCLUIDO: "status-concluido"
    };
    return `<span class="status ${map[status] || ""}">${STATUS_LABEL[status] || status}</span>`;
}

function renderReminders() {
    const sorted = [...state.reminders].sort((a, b) => {
        if (a.status !== b.status) return a.status === "PENDENTE" ? -1 : 1;
        return new Date(a.dueAt) - new Date(b.dueAt);
    });
    $("reminders-list").innerHTML = sorted.length
        ? sorted.map((r) => `
        <article class="note-card ${reminderClass(r)}">
            <h3>${escapeHtml(r.description)}</h3>
            <p><strong style="font-family:var(--font-mono);color:var(--c-coffee)">${new Date(r.dueAt).toLocaleString("pt-BR")}</strong></p>
            <div class="meta">${statusBadge(r.status)}</div>
            <div class="actions" style="margin-top:auto">
                <button class="action-btn" data-action="edit-reminder" data-id="${r.id}" title="Editar">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                </button>
                <button class="action-btn danger" data-action="remove" data-path="${API}/reminders/${r.id}" title="Excluir">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>
                </button>
            </div>
        </article>`).join("")
        : `<div class="empty"><span class="empty-ico">⏰</span><strong>Nenhum lembrete</strong><small>Prazos e alertas aparecem aqui.</small></div>`;
}

function renderUsers() {
    $("users-table").innerHTML = state.users.length
        ? state.users.map((u) => `
        <tr>
            <td><strong>${escapeHtml(u.username)}</strong><br><small>${escapeHtml(u.email)}</small></td>
            <td>${u.role}</td>
            <td>${u.active ? '<span class="status status-concluido">Ativo</span>' : '<span class="status status-cancelado">Inativo</span>'}</td>
            <td class="end">
                <button class="action-btn" data-action="edit-user" data-id="${u.id}" title="Editar">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20h4l10-10-4-4L4 16z"/><path d="M14 6l4 4"/></svg>
                </button>
            </td>
        </tr>`).join("")
        : `<tr><td colspan="4" style="text-align:center;padding:24px;color:var(--c-muted)">Apenas administradores visualizam usuários.</td></tr>`;
}

/* ============================== REMOVE ============================== */

async function removeItem(path, name = "este registro") {
    const ok = await confirmModal({
        title: "Excluir registro",
        body: `Tem certeza que deseja excluir ${name}? Essa ação não pode ser desfeita.`,
        confirmText: "Excluir"
    });
    if (!ok) return;
    try {
        await api(path, { method: "DELETE" });
        toast("Registro excluído.", "success");
        await loadAll();
    } catch (error) { showError(error); }
}

/* ============================== FORMS RESET ============================== */

function resetOrderForm() {
    $("order-form").reset();
    $("order-id").value = "";
    $("order-form-title").textContent = "Pedido no balcão";
    $("order-form-eyebrow").textContent = "Novo";
    $("cancel-order").hidden = true;
    state.orderItems = [];
    renderOrderItems();
    fillProducts();
}
function resetProductForm() {
    $("product-form").reset();
    $("product-id").value = "";
    $("product-form-title").textContent = "Produto";
    $("product-form-eyebrow").textContent = "Cardápio";
    $("cancel-product").hidden = true;
    $("product-active").checked = true;
}
function resetExpenseForm() {
    $("expense-form").reset();
    $("expense-id").value = "";
    $("expense-form-title").textContent = "Registrar gasto";
    $("expense-form-eyebrow").textContent = "Saída";
    $("cancel-expense").hidden = true;
    $("expense-date").value = today();
}
function resetNoteForm() {
    $("note-form").reset();
    $("note-id").value = "";
    $("note-form-title").textContent = "Anotação rápida";
    $("note-form-eyebrow").textContent = "Mural";
    $("cancel-note").hidden = true;
}
function resetReminderForm() {
    $("reminder-form").reset();
    $("reminder-id").value = "";
    $("reminder-form-title").textContent = "Novo lembrete";
    $("reminder-form-eyebrow").textContent = "Agenda";
    $("cancel-reminder").hidden = true;
}
function resetUserForm() {
    $("user-form").reset();
    $("user-id").value = "";
    $("user-form-title").textContent = "Membro da equipe";
    $("user-form-eyebrow").textContent = "Equipe";
    $("cancel-user").hidden = true;
    $("user-active").checked = true;
}

/* ============================== EDITORS ============================== */

function editProduct(id) {
    const p = state.products.find((x) => x.id === id);
    if (!p) return;
    $("product-id").value = p.id;
    $("product-name").value = p.name;
    $("product-description").value = p.description || "";
    $("product-image").value = p.imageUrl || "";
    $("product-category").value = p.category;
    $("product-price").value = p.price;
    $("product-stock").value = p.stockQuantity;
    $("product-low-stock").value = p.lowStockThreshold;
    $("product-active").checked = p.active;
    $("product-form-title").textContent = `Editar produto #${p.id}`;
    $("product-form-eyebrow").textContent = "Editando";
    $("cancel-product").hidden = false;
    goToView("products");
    $("product-name").focus();
    window.scrollTo({ top: 0, behavior: "smooth" });
}

function editOrder(id) {
    const o = state.orders.find((x) => x.id === id);
    if (!o) return;
    $("order-id").value = o.id;
    $("order-customer").value = o.customerName;
    $("order-phone").value = o.customerPhone || "";
    $("order-address").value = o.customerAddress || "";
    $("order-notes").value = o.notes || "";
    $("order-paid").value = o.amountPaid || 0;
    $("order-payment").value = o.paymentMethod;
    $("order-status").value = o.status;
    state.orderItems = o.items.map((it) => ({ productId: it.productId, quantity: it.quantity }));
    fillProducts();
    renderOrderItems();
    $("order-form-title").textContent = `Editar pedido #${o.id}`;
    $("order-form-eyebrow").textContent = "Editando";
    $("cancel-order").hidden = false;
    goToView("orders");
    $("order-customer").focus();
    window.scrollTo({ top: 0, behavior: "smooth" });
}

function editExpense(id) {
    const e = state.expenses.find((x) => x.id === id);
    if (!e) return;
    $("expense-id").value = e.id;
    $("expense-description").value = e.description;
    $("expense-amount").value = e.amount;
    $("expense-date").value = e.expenseDate;
    $("expense-form-title").textContent = `Editar gasto #${e.id}`;
    $("expense-form-eyebrow").textContent = "Editando";
    $("cancel-expense").hidden = false;
    $("expense-description").focus();
}
function editNote(id) {
    const n = state.notes.find((x) => x.id === id);
    if (!n) return;
    $("note-id").value = n.id;
    $("note-title").value = n.title;
    $("note-content").value = n.content || "";
    $("note-form-title").textContent = `Editar anotação #${n.id}`;
    $("note-form-eyebrow").textContent = "Editando";
    $("cancel-note").hidden = false;
    $("note-title").focus();
}
function editReminder(id) {
    const r = state.reminders.find((x) => x.id === id);
    if (!r) return;
    $("reminder-id").value = r.id;
    $("reminder-description").value = r.description;
    $("reminder-due").value = r.dueAt.slice(0, 16);
    $("reminder-status").value = r.status;
    $("reminder-form-title").textContent = `Editar lembrete #${r.id}`;
    $("reminder-form-eyebrow").textContent = "Editando";
    $("cancel-reminder").hidden = false;
    $("reminder-description").focus();
}
function editUser(id) {
    const u = state.users.find((x) => x.id === id);
    if (!u) return;
    $("user-id").value = u.id;
    $("user-name").value = u.username;
    $("user-email").value = u.email;
    $("user-password").value = "";
    $("user-role").value = u.role;
    $("user-active").checked = u.active;
    $("user-form-title").textContent = `Editar usuário #${u.id}`;
    $("user-form-eyebrow").textContent = "Editando";
    $("cancel-user").hidden = false;
    $("user-name").focus();
}

/* ============================== VIEW SWITCH ============================== */

const VIEW_TITLES = {
    dashboard: { title: "Painel", eyebrow: "Visão geral" },
    orders: { title: "Pedidos", eyebrow: "Atendimento" },
    products: { title: "Cardápio", eyebrow: "Produtos" },
    expenses: { title: "Gastos", eyebrow: "Saídas do caixa" },
    notes: { title: "Anotações", eyebrow: "Mural" },
    reminders: { title: "Lembretes", eyebrow: "Agenda" },
    reports: { title: "Relatórios", eyebrow: "Fechamento" },
    users: { title: "Equipe", eyebrow: "Usuários" }
};

function goToView(view) {
    document.querySelectorAll(".nav-item, .view").forEach((el) => el.classList.remove("active"));
    document.querySelector(`.nav-item[data-view="${view}"]`)?.classList.add("active");
    $(view)?.classList.add("active");
    const meta = VIEW_TITLES[view] || { title: view, eyebrow: "" };
    $("view-title").textContent = meta.title;
    $("view-eyebrow").textContent = meta.eyebrow;
    document.body.classList.remove("sidebar-open");
    if (window.innerWidth <= 980) document.querySelector(".sidebar")?.classList.remove("open");
}

function bindForms() {
    $("login-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        $("login-message").textContent = "";
        try {
            await ensureCsrf();
            const data = await api("/api/auth/login", {
                method: "POST",
                skipAuthRefresh: true,
                skipLogout: true,
                body: JSON.stringify({ username: $("username").value.trim(), password: $("password").value })
            });
            state.accessToken = data.accessToken;
            state.currentUser = data;
            await loadAll();
            toast(`Bem-vindo de volta, ${data.username}!`, "success");
        } catch (error) {
            $("login-message").textContent = error.message || "Erro ao entrar.";
        }
    });

    $("logout").addEventListener("click", () => logout("Turno encerrado. Até a próxima!"));
    $("reveal-password")?.addEventListener("click", () => {
        const p = $("password");
        p.type = p.type === "password" ? "text" : "password";
    });

    document.querySelectorAll(".nav-item").forEach((btn) => {
        btn.addEventListener("click", () => goToView(btn.dataset.view));
    });
    document.querySelectorAll("[data-go]").forEach((btn) => {
        btn.addEventListener("click", () => goToView(btn.dataset.go));
    });

    $("sidebar-collapse")?.addEventListener("click", () => {
        document.querySelector(".sidebar")?.classList.toggle("open");
    });
    $("hamburger")?.addEventListener("click", () => {
        document.querySelector(".sidebar")?.classList.toggle("open");
    });

    $("add-item").addEventListener("click", () => {
        const productId = Number($("order-product").value);
        const quantity = Number($("order-qty").value);
        if (!productId || quantity < 1) return showError("Selecione um produto válido e informe a quantidade.");
        const p = state.products.find((x) => x.id === productId);
        if (!p) return showError("Produto não encontrado.");
        if (p.stockQuantity < quantity) return showError(`Estoque insuficiente. Disponível: ${p.stockQuantity}.`);
        const existing = state.orderItems.find((it) => it.productId === productId);
        if (existing) existing.quantity += quantity;
        else state.orderItems.push({ productId, quantity });
        renderOrderItems();
        fillProducts();
    });

    $("cancel-order").addEventListener("click", resetOrderForm);
    $("cancel-product").addEventListener("click", resetProductForm);
    $("cancel-expense").addEventListener("click", resetExpenseForm);
    $("cancel-note").addEventListener("click", resetNoteForm);
    $("cancel-reminder").addEventListener("click", resetReminderForm);
    $("cancel-user").addEventListener("click", resetUserForm);

    $("order-paid")?.addEventListener("input", updateOrderTotals);
    $("order-payment")?.addEventListener("change", updateOrderTotals);

    $("product-form").addEventListener("submit", (e) => submitJson(e, `${API}/products`, $("product-id").value, {
        name: $("product-name").value,
        description: $("product-description").value,
        imageUrl: $("product-image").value || null,
        category: $("product-category").value,
        price: Number($("product-price").value),
        stockQuantity: Number($("product-stock").value),
        lowStockThreshold: Number($("product-low-stock").value),
        active: $("product-active").checked
    }, resetProductForm, "Produto salvo."));

    $("order-form").addEventListener("submit", (e) => {
        if (!state.orderItems.length) { e.preventDefault(); return showError("Adicione pelo menos um produto ao pedido."); }
        submitJson(e, `${API}/orders`, $("order-id").value, {
            customerName: $("order-customer").value,
            customerPhone: $("order-phone").value,
            customerAddress: $("order-address").value,
            notes: $("order-notes").value,
            paymentMethod: $("order-payment").value,
            status: $("order-status").value,
            amountPaid: Number($("order-paid").value || 0),
            items: state.orderItems
        }, resetOrderForm, "Pedido salvo.");
    });

    $("expense-form").addEventListener("submit", (e) => submitJson(e, `${API}/expenses`, $("expense-id").value, {
        description: $("expense-description").value,
        amount: Number($("expense-amount").value),
        expenseDate: $("expense-date").value
    }, resetExpenseForm, "Gasto registrado."));

    $("note-form").addEventListener("submit", (e) => submitJson(e, `${API}/notes`, $("note-id").value, {
        title: $("note-title").value,
        content: $("note-content").value
    }, resetNoteForm, "Anotação salva."));

    $("reminder-form").addEventListener("submit", (e) => submitJson(e, `${API}/reminders`, $("reminder-id").value, {
        description: $("reminder-description").value,
        dueAt: $("reminder-due").value,
        status: $("reminder-status").value
    }, resetReminderForm, "Lembrete salvo."));

    $("user-form").addEventListener("submit", (e) => {
        const id = $("user-id").value;
        submitJson(e, `${API}/users`, id, {
            username: $("user-name").value,
            email: $("user-email").value,
            password: id && !$("user-password").value ? null : $("user-password").value,
            role: $("user-role").value,
            active: $("user-active").checked
        }, resetUserForm, "Usuário salvo.");
    });

    $("product-search")?.addEventListener("input", debounce(renderProducts, 200));
    $("product-filter-category")?.addEventListener("change", renderProducts);
    $("order-search")?.addEventListener("input", debounce(renderOrders, 200));
    $("order-filter-status")?.addEventListener("change", renderOrders);

    $("load-report")?.addEventListener("click", loadReport);
    $("download-pdf")?.addEventListener("click", downloadPdf);

    document.querySelectorAll(".chip[data-period]").forEach((chip) => {
        chip.addEventListener("click", () => applyQuickPeriod(chip.dataset.period));
    });

    document.addEventListener("click", handleActionClick);
    document.addEventListener("keydown", (e) => {
        if ((e.ctrlKey || e.metaKey) && e.key === "k") {
            e.preventDefault();
            const map = { dashboard: "orders", orders: "products", products: "orders" };
            const next = map[$("view-title").textContent.toLowerCase().replace("cardápio", "products")];
        }
        if (e.key === "Escape") document.querySelector(".sidebar")?.classList.remove("open");
    });
}

function applyQuickPeriod(period) {
    document.querySelectorAll(".chip[data-period]").forEach((c) => c.classList.remove("active"));
    document.querySelector(`.chip[data-period="${period}"]`)?.classList.add("active");
    const todayDate = new Date();
    const fmt = (d) => d.toISOString().slice(0, 10);
    const start = new Date(todayDate);
    let end = new Date(todayDate);
    if (period === "today") { /* same */ }
    else if (period === "yesterday") { start.setDate(start.getDate() - 1); end.setDate(end.getDate() - 1); }
    else if (period === "week") { start.setDate(start.getDate() - start.getDay()); }
    else if (period === "month") { start.setDate(1); }
    else if (period === "year") { start.setMonth(0, 1); }
    $("report-start").value = fmt(start);
    $("report-end").value = fmt(end);
    loadReport();
}

function handleActionClick(event) {
    const button = event.target.closest("[data-action]");
    if (!button) return;
    const id = Number(button.dataset.id);
    const actions = {
        "edit-product": () => editProduct(id),
        "edit-order": () => editOrder(id),
        "edit-expense": () => editExpense(id),
        "edit-note": () => editNote(id),
        "edit-reminder": () => editReminder(id),
        "edit-user": () => editUser(id),
        "remove": () => removeItem(button.dataset.path, "este registro"),
        "remove-order-item": () => {
            state.orderItems.splice(Number(button.dataset.index), 1);
            renderOrderItems();
            fillProducts();
        }
    };
    actions[button.dataset.action]?.();
}

async function submitJson(event, basePath, id, data, after, successMessage) {
    event.preventDefault();
    try {
        await api(id ? `${basePath}/${id}` : basePath, {
            method: id ? "PUT" : "POST",
            body: JSON.stringify(data)
        });
        if (after) after(); else event.target.reset();
        if (successMessage) toast(successMessage, "success");
        await loadAll();
    } catch (error) { showError(error); }
}

async function loadReport() {
    try {
        validateReportPeriod();
        document.querySelectorAll(".chip[data-period]").forEach((c) => c.classList.remove("active"));
        const data = await api(`${API}/finance/report?start=${$("report-start").value}&end=${$("report-end").value}`);
        const cash = data.caixa || {};
        $("report-output").innerHTML = `
            <article class="kpi kpi-sales"><div class="kpi-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19h16"/><path d="M7 16V9M11 16V5M15 16v-4M19 16v-9"/></svg></div><div><span class="kpi-label">Vendas</span><strong>${money(data.vendas)}</strong><small>${data.pedidosPagosValidos} pedido(s)</small></div></article>
            <article class="kpi kpi-orders"><div class="kpi-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 5h12l4 4v10a1 1 0 0 1-1 1H4z"/></svg></div><div><span class="kpi-label">Gastos</span><strong>${money(data.gastos)}</strong><small>${data.gastosRegistrados} lançamento(s)</small></div></article>
            <article class="kpi ${data.lucro >= 0 ? "kpi-cash" : "kpi-profit"}" style="${data.lucro < 0 ? "border-color:var(--c-oven)" : ""}"><div class="kpi-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 17l5-6 4 4 6-8"/><path d="M14 7h6v6"/></svg></div><div><span class="kpi-label">${data.lucro >= 0 ? "Lucro" : "Prejuízo"}</span><strong style="color:${data.lucro >= 0 ? "var(--c-moss)" : "var(--c-oven-deep)"}">${money(Math.abs(data.lucro))}</strong><small>${data.lucro >= 0 ? "Resultado positivo" : "Resultado negativo"}</small></div></article>
            <article class="kpi kpi-cash"><div class="kpi-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="6" width="18" height="12" rx="2"/><path d="M3 10h18"/></svg></div><div><span class="kpi-label">Caixa do período</span><strong>${money(cash.total || 0)}</strong><small>Dinheiro + Pix + cartões</small></div></article>`;

        $("report-cash-breakdown").hidden = !cash || !cash.total;
        if (cash) {
            $("report-cash-list").innerHTML = [
                ["Dinheiro", cash.dinheiro],
                ["Pix", cash.pix],
                ["Crédito", cash.cartaoCredito],
                ["Débito", cash.cartaoDebito],
                ["Vale-refeição", cash.valeRefeicao]
            ].map(([label, val]) => `<div class="cash-item"><span>${label}</span><strong>${money(val)}</strong></div>`).join("");
        }
        toast("Relatório gerado.", "success");
    } catch (error) { showError(error); }
}

async function downloadPdf() {
    try {
        validateReportPeriod();
        const blob = await api(`${API}/finance/report.pdf?start=${$("report-start").value}&end=${$("report-end").value}`);
        const url = URL.createObjectURL(blob);
        const a = document.createElement("a");
        a.href = url;
        a.download = `balcao-janhes-${$("report-start").value}-a-${$("report-end").value}.pdf`;
        a.click();
        URL.revokeObjectURL(url);
        toast("PDF baixado.", "success");
    } catch (error) { showError(error); }
}

function validateReportPeriod() {
    const start = $("report-start").value;
    const end = $("report-end").value;
    if (!start || !end) throw new Error("Informe data inicial e data final.");
    if (start > end) throw new Error("A data inicial não pode ser maior que a data final.");
}

function debounce(fn, delay) {
    let timer;
    return (...args) => { clearTimeout(timer); timer = setTimeout(() => fn(...args), delay); };
}

/* ============================== INIT ============================== */

$("expense-date").value = today();
$("report-start").value = today();
$("report-end").value = today();
$("reminder-due") && ($("reminder-due").value = nowLocal());
$("username").focus();
bindForms();
ensureCsrf();
