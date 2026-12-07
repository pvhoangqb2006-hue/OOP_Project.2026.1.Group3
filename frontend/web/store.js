"use strict";
const $ = id => document.getElementById(id);
const money = amount => new Intl.NumberFormat("vi-VN", {style:"currency", currency:"VND"}).format(amount);
let csrf, user, cart, etag, cursor, query = "", busy = false;
const samples = new Map([
  ["9000000001", ["#e1d5ba", "Kem"]], ["9000000002", ["#99afc8", "Xanh biển"]],
  ["9000000003", ["#777772", "Than"]], ["9000000004", ["#99afc8", "Xanh biển"]],
  ["9000000005", ["#e1d5ba", "Kem"]], ["9000000006", ["#e1d5ba", "Kem"]],
  ["9000000007", ["#99afc8", "Xanh biển"]], ["9000000008", ["#777772", "Than"]],
  ["9000000009", ["#e1d5ba", "Kem"]], ["9000000010", ["#777772", "Than"]],
  ["9000000011", ["#99afc8", "Xanh biển"]], ["9000000012", ["#777772", "Than"]]
]);

async function run(action) {
  if (busy) return;
  busy = true;
  $("message").textContent = "";
  try { await action(); }
  catch (error) { $($("panel").open ? "message" : "status").textContent = error.message; }
  finally { busy = false; }
}
async function api(path, method = "GET", data, extra = {}) {
  const headers = {...extra};
  if (csrf && method !== "GET") headers["X-CSRF-TOKEN"] = csrf;
  if (data) headers["Content-Type"] = "application/json";
  const res = await fetch("/api/v1/" + path, {method, headers, credentials:"same-origin", body:JSON.stringify(data)});
  const value = res.status === 204 ? null : await res.json();
  if (!res.ok) throw new Error(value.detail || value.code || ("HTTP " + res.status));
  if (value?.csrf_token) csrf = value.csrf_token;
  if (path === "cart") etag = res.headers.get("ETag");
  return value;
}
function node(tag, text, cls) {
  const el = document.createElement(tag);
  if (text != null) el.textContent = text;
  if (cls) el.className = cls;
  return el;
}
function button(text, action, cls) {
  const el = node("button", text, cls);
  el.type = "button";
  el.onclick = () => run(action);
  return el;
}
function panel(title) {
  $("heading").textContent = title;
  $("body").replaceChildren();
  $("message").textContent = "";
  if (!$("panel").open) $("panel").showModal();
  return $("body");
}
function field(form, name, label, type = "text") {
  const wrap = node("label", label);
  const input = node("input");
  Object.assign(input, {name, type, required:true});
  wrap.append(input);
  form.append(wrap);
}
function submit(form, label, fn) {
  form.append(node("button", label, "primary"));
  form.onsubmit = e => { e.preventDefault(); run(() => fn(Object.fromEntries(new FormData(form)))); };
}
async function refreshCart() {
  cart = await api("cart");
  const count = cart.lines.reduce((sum, line) => sum + line.quantity, 0);
  $("basket").textContent = "Giỏ hàng (" + count + ")";
}
async function session() {
  const state = await api("session", "POST");
  user = state.authenticated ? await api("users/me") : null;
  $("account").textContent = user ? user.full_name : "Tài khoản";
  await refreshCart();
}
function preview(item) {
  const [color, label] = samples.get(item.article_id) || ["#d3d0c7", "Chưa có ảnh"];
  const tile = node("div", null, "sample");
  tile.style.setProperty("--tone", color);
  tile.append(node("span", samples.has(item.article_id) ? "Mẫu màu · " + label : label));
  if (!item.image_url) return tile;
  const image = node("img");
  image.alt = item.title;
  image.onerror = () => image.replaceWith(tile);
  image.src = item.image_url;
  return image;
}
async function catalog(append = false) {
  const params = new URLSearchParams({q:query, limit:"24"});
  if (append && cursor) params.set("cursor", cursor);
  const page = await api("catalog/articles?" + params);
  if (!append) $("products").replaceChildren();
  for (const item of page.items) {
    const card = button("", () => detail(item.article_id), "card");
    card.append(preview(item), node("span",item.title,"title"), node("span",money(item.price.amount),"price"));
    $("products").append(card);
  }
  cursor = page.next_cursor;
  $("more").hidden = !cursor;
  $("status").textContent = $("products").childElementCount ? "" : "Không có sản phẩm phù hợp.";
}
async function detail(id) {
  const item = await api("catalog/articles/" + encodeURIComponent(id));
  const body = panel(item.title);
  const select = node("select");
  for (const sku of item.skus) {
    const option = node("option", sku.size + " · " + sku.color + " · còn " + sku.available_quantity);
    option.value = sku.sku_id;
    option.disabled = sku.available_quantity < 1;
    select.append(option);
  }
  const available = item.skus.find(s => s.available_quantity > 0);
  if (available) select.value = available.sku_id;
  const label = node("label","Chọn phiên bản");
  label.append(select);
  const add = button("Thêm vào giỏ", async () => {
    await refreshCart();
    const before = cart.lines.find(l => l.sku_id === select.value)?.quantity || 0;
    await change(select.value, before + 1);
  }, "primary");
  add.disabled = !available || !item.purchasable;
  body.append(node("p",item.description), node("strong",money(item.price.amount)), label, add);
}
async function change(id, quantity) {
  try {
    await api("cart/items/" + encodeURIComponent(id), quantity ? "PUT" : "DELETE",
      quantity ? {quantity} : undefined, {"If-Match":etag, "Idempotency-Key":crypto.randomUUID()});
  } catch (error) {
    await showCart();
    throw error;
  }
  await showCart();
}
async function showCart() {
  await refreshCart();
  const body = panel("Giỏ hàng");
  if (!cart.lines.length) { body.append(node("p","Giỏ hàng đang trống.")); return; }
  for (const l of cart.lines) {
    const row = node("div",null,"row");
    const controls = node("div");
    controls.append(button("−", () => change(l.sku_id,l.quantity-1)), node("span",l.quantity),
                    button("+", () => change(l.sku_id,l.quantity+1)));
    row.append(node("span", l.title + " · " + money(l.line_total.amount)), controls);
    body.append(row);
  }
  body.append(node("strong","Tiền hàng: " + money(cart.total.amount)),
    button(user ? "Đặt hàng" : "Đăng nhập để đặt hàng", () => user ? checkout() : auth(false,showCart), "primary"));
}
function auth(register = false, next) {
  const body = panel(register ? "Tạo tài khoản" : "Đăng nhập");
  const form = node("form",null,"fields");
  if (register) { field(form,"full_name","Họ tên"); field(form,"phone","Điện thoại","tel"); }
  field(form,"email","Email","email");
  field(form,"password","Mật khẩu","password");
  submit(form,register ? "Tạo tài khoản" : "Đăng nhập",async values => {
    if (register) await api("auth/register","POST",values);
    await api("auth/login","POST",{email:values.email,password:values.password});
    await session();
    if (next) await next(); else $("panel").close();
  });
  body.append(form,button(register ? "Đã có tài khoản" : "Tạo tài khoản mới", () => auth(!register,next)));
}
async function checkout() {
  await refreshCart();
  if (!cart.quote_token || !cart.lines.length) return showCart();
  const quote = cart;
  const form = node("form",null,"fields");
  field(form,"receiver_name","Người nhận"); field(form,"phone","Điện thoại","tel");
  field(form,"street","Địa chỉ"); field(form,"city","Thành phố");
  form.elements.receiver_name.value = user.full_name;
  form.elements.phone.value = user.phone || "";
  let lastPayload, key;
  submit(form,"Xác nhận đơn COD",async address => {
    const payload = {payment_method:"COD", address, quote_token:quote.quote_token, expected_cart_revision:quote.revision};
    const signature = JSON.stringify(payload);
    if (signature !== lastPayload) { lastPayload = signature; key = crypto.randomUUID(); }
    const order = await api("orders","POST",payload,{"Idempotency-Key":key});
    panel("Đã đặt hàng").append(node("p","Mã đơn: " + order.order_id),node("strong","Tổng thanh toán: " + money(order.total.amount)));
    await refreshCart();
  });
  const shipping = Number(quote.total.amount) < 500000 ? 30000 : 0;
  panel("Giao hàng").append(node("p","Phí giao hàng: " + money(shipping)),
    node("strong","Tổng COD: " + money(Number(quote.total.amount) + shipping)), form);
}
async function account() {
  if (!user) return auth();
  const orders = await api("orders?limit=20");
  const body = panel(user.full_name);
  body.append(node("h3","Đơn hàng gần đây"));
  if (!orders.items.length) body.append(node("p","Bạn chưa đặt đơn hàng nào."));
  for (const o of orders.items) body.append(node("p",o.order_id + " · " + money(o.total.amount) + " · " + o.status));
  body.append(button("Đăng xuất",async () => { await api("auth/logout","POST"); await session(); $("panel").close(); }));
}
$("close").onclick = () => $("panel").close();
$("search").onsubmit = e => { e.preventDefault(); run(async () => { query = $("term").value.trim(); await catalog(); }); };
$("basket").onclick = () => run(showCart);
$("account").onclick = () => run(account);
$("more").onclick = () => run(() => catalog(true));
run(async () => { await session(); await catalog(); });
