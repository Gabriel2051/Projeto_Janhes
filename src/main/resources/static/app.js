const API = "/api/v1";
const state = {
    accessToken: null,
    products: [],
    orders: [],
    expenses: [],
    notes: [],
    reminders: [],
    users: [],
    orderItems: []
};

const $ = (id) => document.getElementById(id);
const money = (value) => Number(value || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
const today = () => new Date().toISOString().slice(0, 10);
const pageItems = (data) => Array.isArray(data) ? data : (data.content || []);
const statusLabel = {
    PENDENTE: "Pendente",
    PREPARANDO: "Preparando",
    SAIU_PARA_ENTREGA: "Saiu para entrega",
    ENTREGUE: "Entregue",
    CANCELADO: "Cancelado",
    CONCLUIDO: "Concluido"
};

function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, (char) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    }[char]));
}

function cookie(name) {
    return document.cookie.split("; ").find((item) => item.startsWith(`${name}=`))?.split("=")[1];
}

async function ensureCsrf() {
    if (!cookie("XSRF-TOKEN")) {
        await fetch("/api/auth/csrf", { credentials: "include" });
    }
}

async function api(path, options = {}) {
    const { skipAuthRefresh = false, skipLogout = false, ...fetchOptions } = options;
    const headers = { "Content-Type": "application/json", ...(options.headers || {}) };
    if (state.accessToken) headers.Authorization = `Bearer ${state.accessToken}`;
    const xsrf = cookie("XSRF-TOKEN");
    if (xsrf) headers["X-XSRF-TOKEN"] = decodeURIComponent(xsrf);
    let response = await fetch(path, { ...fetchOptions, credentials: "include", headers });
    if (response.status === 401 && !skipAuthRefresh) {
        const refreshed = await refreshSession().then(() => true).catch(() => false);
        if (refreshed) {
            headers.Authorization = `Bearer ${state.accessToken}`;
            response = await fetch(path, { ...fetchOptions, credentials: "include", headers });
        }
    }
    if (response.status === 401) {
        if (!skipLogout) await logout("Sessao expirada. Faca login novamente.");
        throw new Error("Sessao expirada. Faca login novamente.");
    }
    if (response.status === 403) {
        throw new Error(await errorMessage(response, "Acesso negado para esta operacao."));
    }
    if (!response.ok) {
        throw new Error(await errorMessage(response, "Erro na operacao"));
    }
    if (response.status === 204 || response.headers.get("content-length") === "0") return null;
    return response.headers.get("content-type")?.includes("application/json") ? response.json() : response.blob();
}

async function errorMessage(response, fallback) {
    try {
        return (await response.clone().json()).message || fallback;
    } catch {
        return fallback;
    }
}

async function refreshSession() {
    const data = await api("/api/auth/refresh", { method: "POST", skipAuthRefresh: true, skipLogout: true });
    state.accessToken = data.accessToken;
}

function showError(error) {
    $("message").textContent = error.message || error;
    setTimeout(() => $("message").textContent = "", 4500);
}

function openApp() {
    document.body.classList.remove("locked");
}

async function logout(message = "") {
    try {
        await api("/api/auth/logout", { method: "POST", skipAuthRefresh: true, skipLogout: true });
    } catch {}
    state.accessToken = null;
    document.body.classList.add("locked");
    $("login-message").textContent = message;
    $("password").value = "";
}

async function loadAll() {
    const [products, orders, expenses, notes, reminders, users, dashboard] = await Promise.all([
        api(`${API}/products?size=200`),
        api(`${API}/orders?size=200`),
        api(`${API}/expenses`),
        api(`${API}/notes`),
        api(`${API}/reminders`),
        api(`${API}/users?size=100`).catch(() => ({ content: [] })),
        api(`${API}/finance/dashboard`)
    ]);
    state.products = pageItems(products);
    state.orders = pageItems(orders);
    state.expenses = expenses;
    state.notes = notes;
    state.reminders = reminders;
    state.users = pageItems(users);
    renderProducts();
    renderOrders();
    renderExpenses();
    renderNotes();
    renderReminders();
    renderUsers();
    renderDashboard(dashboard);
    fillProducts();
    openApp();
}

function renderDashboard(data) {
    $("m-sales").textContent = money(data.vendasDia);
    $("m-open").textContent = (data.pedidosPendentes || 0) + (data.pedidosPreparando || 0);
    $("m-cash").textContent = money(data.caixaAtual.total);
    $("m-profit").textContent = money(data.lucroMes);
    $("dashboard-alerts").innerHTML = data.alertas.length
        ? data.alertas.map(reminderCard).join("")
        : "<div class='muted'>Nenhum lembrete nas proximas 24 horas.</div>";
}

function fillProducts() {
    const options = state.products
        .filter((product) => product.active && product.stockQuantity > 0)
        .map((product) => `<option value="${product.id}">${escapeHtml(product.name)} - ${money(product.price)} (${product.stockQuantity})</option>`)
        .join("");
    $("order-product").innerHTML = options || "<option value=''>Cadastre um produto com estoque</option>";
}

function renderProducts() {
    const term = $("product-search")?.value?.toLowerCase() || "";
    const products = state.products.filter((product) => product.name.toLowerCase().includes(term));
    $("products-list").innerHTML = products.length ? products.map((product) => `
        <article class="card">
            ${product.imageUrl ? `<img src="${escapeHtml(product.imageUrl)}" alt="${escapeHtml(product.name)}">` : "<div class='food-placeholder' aria-hidden='true'></div>"}
            <h3>${escapeHtml(product.name)}</h3>
            <p class="muted">${escapeHtml(product.category)} | Estoque: ${product.stockQuantity}</p>
            <p class="muted">${escapeHtml(product.description || "")}</p>
            <strong>${money(product.price)}</strong>
            <p><span class="status ${product.active ? "paid" : "canceled"}">${product.active ? "Ativo" : "Inativo"}</span> ${product.lowStock ? "<span class='status open'>Estoque baixo</span>" : ""}</p>
            <div class="actions">
                <button type="button" data-action="edit-product" data-id="${product.id}">Editar</button>
                <button type="button" class="danger" data-action="remove" data-path="${API}/products/${product.id}">Excluir</button>
            </div>
        </article>`).join("") : "<article class='card'><h3>Cardapio vazio</h3><p class='muted'>Nenhum produto encontrado.</p></article>";
}

function renderOrders() {
    const term = $("order-search")?.value?.toLowerCase() || "";
    const orders = state.orders.filter((order) => order.customerName.toLowerCase().includes(term));
    $("orders-table").innerHTML = orders.length ? orders.map((order) => `
        <tr>
            <td><strong>${escapeHtml(order.customerName)}</strong><br><span class="muted">${order.items.map((item) => `${item.quantity}x ${escapeHtml(item.productName)}`).join(", ")}</span></td>
            <td>${statusBadge(order.status)}<br><span class="muted">${order.paymentMethod}</span></td>
            <td>${money(order.total)}<br><span class="muted">Troco ${money(order.changeAmount)}</span></td>
            <td class="actions"><button type="button" data-action="edit-order" data-id="${order.id}">Editar</button><button type="button" class="danger" data-action="remove" data-path="${API}/orders/${order.id}">Excluir</button></td>
        </tr>`).join("") : "<tr><td colspan='4' class='muted'>Nenhum pedido encontrado.</td></tr>";
}

function renderExpenses() {
    $("expenses-table").innerHTML = state.expenses.length ? state.expenses.map((expense) => `
        <tr><td><strong>${escapeHtml(expense.description)}</strong><br><span class="muted">${expense.expenseDate}</span></td><td>${money(expense.amount)}</td>
        <td class="actions"><button type="button" data-action="edit-expense" data-id="${expense.id}">Editar</button><button type="button" class="danger" data-action="remove" data-path="${API}/expenses/${expense.id}">Excluir</button></td></tr>`).join("")
        : "<tr><td class='muted'>Nenhum gasto registrado.</td></tr>";
}

function renderNotes() {
    $("notes-list").innerHTML = state.notes.length ? state.notes.map((note) => `
        <article class="card"><h3>${escapeHtml(note.title)}</h3><p>${escapeHtml(note.content || "")}</p><p class="muted">${new Date(note.updatedAt).toLocaleString("pt-BR")}</p>
        <div class="actions"><button type="button" data-action="edit-note" data-id="${note.id}">Editar</button><button type="button" class="danger" data-action="remove" data-path="${API}/notes/${note.id}">Excluir</button></div></article>`).join("")
        : "<article class='card'><h3>Nenhuma anotacao</h3><p class='muted'>Recados internos aparecem aqui.</p></article>";
}

function reminderClass(reminder) {
    if (reminder.status === "CONCLUIDO") return "";
    const due = new Date(reminder.dueAt).getTime();
    if (due < Date.now()) return "late";
    if (due - Date.now() < 24 * 60 * 60 * 1000) return "warn";
    return "";
}

function reminderCard(reminder) {
    return `<article class="card ${reminderClass(reminder)}"><h3>${escapeHtml(reminder.description)}</h3><p>${new Date(reminder.dueAt).toLocaleString("pt-BR")}</p><p>${statusBadge(reminder.status)}</p>
        <div class="actions"><button type="button" data-action="edit-reminder" data-id="${reminder.id}">Editar</button><button type="button" class="danger" data-action="remove" data-path="${API}/reminders/${reminder.id}">Excluir</button></div></article>`;
}

function renderReminders() {
    $("reminders-list").innerHTML = state.reminders.length ? state.reminders.map(reminderCard).join("")
        : "<article class='card'><h3>Nenhum lembrete</h3><p class='muted'>Prazos e alertas aparecem aqui.</p></article>";
}

function renderUsers() {
    $("users-table").innerHTML = state.users.length ? state.users.map((user) => `
        <tr><td><strong>${escapeHtml(user.username)}</strong><br><span class="muted">${escapeHtml(user.email)}</span></td><td>${user.role}</td><td>${user.active ? "Ativo" : "Inativo"}</td>
        <td class="actions"><button type="button" data-action="edit-user" data-id="${user.id}">Editar</button></td></tr>`).join("")
        : "<tr><td class='muted'>Apenas administradores visualizam usuarios.</td></tr>";
}

function statusBadge(status) {
    const className = status === "ENTREGUE" || status === "CONCLUIDO" ? "paid" : status === "CANCELADO" ? "canceled" : "open";
    return `<span class="status ${className}">${statusLabel[status] || status}</span>`;
}

async function removeItem(path) {
    if (!confirm("Excluir registro?")) return;
    try {
        await api(path, { method: "DELETE" });
        await loadAll();
    } catch (error) {
        showError(error);
    }
}

function editProduct(id) {
    const product = state.products.find((item) => item.id === id);
    $("product-id").value = product.id;
    $("product-name").value = product.name;
    $("product-description").value = product.description || "";
    $("product-image").value = product.imageUrl || "";
    $("product-category").value = product.category;
    $("product-price").value = product.price;
    $("product-stock").value = product.stockQuantity;
    $("product-low-stock").value = product.lowStockThreshold;
    $("product-active").checked = product.active;
}

function editOrder(id) {
    const order = state.orders.find((item) => item.id === id);
    $("order-id").value = order.id;
    $("order-customer").value = order.customerName;
    $("order-phone").value = order.customerPhone || "";
    $("order-address").value = order.customerAddress || "";
    $("order-notes").value = order.notes || "";
    $("order-paid").value = order.amountPaid || 0;
    $("order-payment").value = order.paymentMethod;
    $("order-status").value = order.status;
    state.orderItems = order.items.map((item) => ({ productId: item.productId, quantity: item.quantity }));
    renderOrderItems();
}

function editExpense(id) {
    const expense = state.expenses.find((item) => item.id === id);
    $("expense-id").value = expense.id;
    $("expense-description").value = expense.description;
    $("expense-amount").value = expense.amount;
    $("expense-date").value = expense.expenseDate;
}

function editNote(id) {
    const note = state.notes.find((item) => item.id === id);
    $("note-id").value = note.id;
    $("note-title").value = note.title;
    $("note-content").value = note.content || "";
}

function editReminder(id) {
    const reminder = state.reminders.find((item) => item.id === id);
    $("reminder-id").value = reminder.id;
    $("reminder-description").value = reminder.description;
    $("reminder-due").value = reminder.dueAt.slice(0, 16);
    $("reminder-status").value = reminder.status;
}

function editUser(id) {
    const user = state.users.find((item) => item.id === id);
    $("user-id").value = user.id;
    $("user-name").value = user.username;
    $("user-email").value = user.email;
    $("user-password").value = "";
    $("user-role").value = user.role;
    $("user-active").checked = user.active;
}

function renderOrderItems() {
    $("order-items").innerHTML = state.orderItems.map((item, index) => {
        const product = state.products.find((candidate) => candidate.id == item.productId);
        return `<div><span>${item.quantity}x ${escapeHtml(product?.name || "Produto")}</span><strong>${money((product?.price || 0) * item.quantity)}</strong>
            <button type="button" class="danger" data-action="remove-order-item" data-index="${index}">Remover</button></div>`;
    }).join("");
}

function bindForms() {
    $("login-form").addEventListener("submit", async (event) => {
        event.preventDefault();
        try {
            await ensureCsrf();
            const data = await api("/api/auth/login", {
                method: "POST",
                skipAuthRefresh: true,
                skipLogout: true,
                body: JSON.stringify({ username: $("username").value, password: $("password").value })
            });
            state.accessToken = data.accessToken;
            await loadAll();
        } catch (error) {
            $("login-message").textContent = error.message || "Erro ao entrar.";
        }
    });

    $("logout").addEventListener("click", () => logout());

    document.querySelectorAll(".sidebar button").forEach((button) => button.addEventListener("click", () => {
        document.querySelectorAll(".sidebar button,.view").forEach((element) => element.classList.remove("active"));
        button.classList.add("active");
        $(button.dataset.view).classList.add("active");
        $("view-title").textContent = button.textContent;
    }));

    $("add-item").addEventListener("click", () => {
        const productId = Number($("order-product").value);
        const quantity = Number($("order-qty").value);
        if (!productId || quantity < 1) return showError("Selecione um produto ativo e informe a quantidade.");
        const existing = state.orderItems.find((item) => item.productId === productId);
        if (existing) existing.quantity += quantity; else state.orderItems.push({ productId, quantity });
        renderOrderItems();
    });

    $("product-form").addEventListener("submit", (event) => submitJson(event, `${API}/products`, $("product-id").value, {
        name: $("product-name").value,
        description: $("product-description").value,
        imageUrl: $("product-image").value,
        category: $("product-category").value,
        price: Number($("product-price").value),
        stockQuantity: Number($("product-stock").value),
        lowStockThreshold: Number($("product-low-stock").value),
        active: $("product-active").checked
    }));
    $("order-form").addEventListener("submit", (event) => {
        if (!state.orderItems.length) {
            event.preventDefault();
            return showError("Adicione pelo menos um produto ao pedido.");
        }
        submitJson(event, `${API}/orders`, $("order-id").value, {
            customerName: $("order-customer").value,
            customerPhone: $("order-phone").value,
            customerAddress: $("order-address").value,
            notes: $("order-notes").value,
            paymentMethod: $("order-payment").value,
            status: $("order-status").value,
            amountPaid: Number($("order-paid").value || 0),
            items: state.orderItems
        }, () => { state.orderItems = []; renderOrderItems(); });
    });
    $("expense-form").addEventListener("submit", (event) => submitJson(event, `${API}/expenses`, $("expense-id").value, {
        description: $("expense-description").value,
        amount: Number($("expense-amount").value),
        expenseDate: $("expense-date").value
    }));
    $("note-form").addEventListener("submit", (event) => submitJson(event, `${API}/notes`, $("note-id").value, {
        title: $("note-title").value,
        content: $("note-content").value
    }));
    $("reminder-form").addEventListener("submit", (event) => submitJson(event, `${API}/reminders`, $("reminder-id").value, {
        description: $("reminder-description").value,
        dueAt: $("reminder-due").value,
        status: $("reminder-status").value
    }));
    $("user-form").addEventListener("submit", (event) => {
        const id = $("user-id").value;
        submitJson(event, `${API}/users`, id, {
            username: $("user-name").value,
            email: $("user-email").value,
            password: id && !$("user-password").value ? null : $("user-password").value,
            role: $("user-role").value,
            active: $("user-active").checked
        });
    });
    $("product-search").addEventListener("input", debounce(renderProducts, 220));
    $("order-search").addEventListener("input", debounce(renderOrders, 220));
    $("load-report").addEventListener("click", loadReport);
    $("download-pdf").addEventListener("click", downloadPdf);
    document.addEventListener("click", handleActionClick);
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
        "remove": () => removeItem(button.dataset.path),
        "remove-order-item": () => {
            state.orderItems.splice(Number(button.dataset.index), 1);
            renderOrderItems();
        }
    };
    actions[button.dataset.action]?.();
}

async function submitJson(event, basePath, id, data, after) {
    event.preventDefault();
    try {
        await api(id ? `${basePath}/${id}` : basePath, {
            method: id ? "PUT" : "POST",
            body: JSON.stringify(data)
        });
        event.target.reset();
        event.target.querySelector("input[type=hidden]").value = "";
        after?.();
        $("expense-date").value = today();
        await loadAll();
    } catch (error) {
        showError(error);
    }
}

async function loadReport() {
    try {
        validateReportPeriod();
        const data = await api(`${API}/finance/report?start=${$("report-start").value}&end=${$("report-end").value}`);
        $("report-output").innerHTML = `
            <article><span>Vendas</span><strong>${money(data.vendas)}</strong></article>
            <article><span>Gastos</span><strong>${money(data.gastos)}</strong></article>
            <article><span>Lucro/Prejuizo</span><strong>${money(data.lucro)}</strong></article>
            <article><span>Pedidos validos</span><strong>${data.pedidosPagosValidos}</strong></article>`;
    } catch (error) {
        showError(error);
    }
}

async function downloadPdf() {
    try {
        validateReportPeriod();
        const blob = await api(`${API}/finance/report.pdf?start=${$("report-start").value}&end=${$("report-end").value}`);
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = "relatorio-janhes.pdf";
        link.click();
        URL.revokeObjectURL(url);
    } catch (error) {
        showError(error);
    }
}

function validateReportPeriod() {
    const start = $("report-start").value;
    const end = $("report-end").value;
    if (!start || !end) throw new Error("Informe data inicial e data final.");
    if (start > end) throw new Error("A data inicial nao pode ser maior que a data final.");
}

function debounce(fn, delay) {
    let timer;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), delay);
    };
}

$("expense-date").value = today();
$("report-start").value = today();
$("report-end").value = today();
bindForms();
ensureCsrf();
