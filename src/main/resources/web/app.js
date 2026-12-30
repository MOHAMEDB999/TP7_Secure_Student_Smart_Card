// app.js — Browser client for WebDemoServer.java (jCardSim StudentCardApplet).
// Contains NO local authentication or access-control logic; every action calls
// the Java server, which transmits real ISO 7816-4 APDUs to StudentCardApplet.

const el = (id) => document.getElementById(id);

function setBanner(type, message) {
  const banner = el("feedbackBanner");
  banner.className = `banner banner-${type}`;
  banner.textContent = message;
}

function parseKeyValues(raw) {
  const result = {};
  if (!raw) return result;
  raw.split(";").forEach((pair) => {
    const idx = pair.indexOf("=");
    if (idx > 0) {
      result[pair.slice(0, idx).trim()] = pair.slice(idx + 1).trim();
    }
  });
  return result;
}

function clearStudentFields() {
  el("fieldStudentId").textContent = "—";
  el("fieldStudentName").textContent = "—";
  el("fieldCardType").textContent = "—";
  el("fieldCardStatus").textContent = "—";
  el("cardHolderName").textContent = "Locked — Authenticate with PIN";
  el("cardHolderId").textContent = "ID: •••••••••••••••";
}

function updateCardStatus(statusStr) {
  const kv = parseKeyValues(statusStr);
  const status = kv.STATUS || "UNKNOWN";
  const auth = kv.AUTH === "1";
  const tries = kv.TRIES ?? "?";

  const visual = el("cardVisual");
  const stateBadge = el("badgeCardState");
  const authBadge = el("badgeAuthState");

  stateBadge.textContent = status;
  stateBadge.className = status === "BLOCKED" ? "pill pill-blocked" : "pill pill-active";
  visual.classList.toggle("blocked", status === "BLOCKED");

  authBadge.textContent = auth ? "AUTHENTICATED" : "UNAUTHENTICATED";
  authBadge.className = auth ? "pill pill-auth" : "pill pill-locked";

  el("triesValue").textContent = `${tries} / 3`;

  if (!auth) {
    clearStudentFields();
  }
}

function createTextCell(text, className) {
  const td = document.createElement("td");
  if (className) {
    td.className = className;
  }
  td.textContent = text;
  return td;
}

function createCodeCell(text, className) {
  const td = document.createElement("td");
  if (className) {
    td.className = className;
  }
  const code = document.createElement("code");
  code.textContent = text;
  td.appendChild(code);
  return td;
}

function appendApduLog(operation, payload) {
  const tbody = el("apduLogBody");
  const tr = document.createElement("tr");
  const time = new Date().toLocaleTimeString();
  const swClass = payload.success ? "sw-ok" : "sw-err";

  tr.appendChild(createTextCell(time));
  tr.appendChild(createTextCell(operation));
  tr.appendChild(createCodeCell(payload.commandHex || ""));
  tr.appendChild(createCodeCell(payload.responseData || "—"));
  tr.appendChild(createCodeCell(payload.swHex || "ERR", swClass));
  tr.appendChild(createTextCell(payload.swMeaning || payload.error || ""));

  tbody.prepend(tr);
}

async function apiRequest(url, options, operationLabel) {
  try {
    const res = await fetch(url, {
      headers: { "Content-Type": "application/json" },
      ...options,
    });
    const data = await res.json();
    if (data.cardStatus) {
      updateCardStatus(data.cardStatus);
    }
    appendApduLog(operationLabel, data);
    return { httpStatus: res.status, data };
  } catch (err) {
    setBanner("error", `Network error communicating with WebDemoServer: ${err.message}`);
    return null;
  }
}

async function refreshStatus() {
  const res = await apiRequest("/api/status", { method: "GET" }, "GET_STATUS");
  if (!res) return;
  if (res.data.success) {
    setBanner("info", `Card status refreshed: ${res.data.responseData} (SW ${res.data.swHex})`);
  } else {
    setBanner("error", `Status check failed: ${res.data.swMeaning}`);
  }
}

async function verifyPin() {
  const pinInput = el("pinInput");
  const pin = pinInput.value;
  pinInput.value = "";

  const res = await apiRequest(
    "/api/verify-pin",
    { method: "POST", body: JSON.stringify({ pin }) },
    "VERIFY_PIN"
  );
  if (!res) return;

  if (res.data.success) {
    setBanner("success", `PIN verified successfully (SW ${res.data.swHex}). Session authenticated.`);
  } else if (res.data.swHex === "6983") {
    setBanner("error", `Card BLOCKED (SW 6983): 0 PIN attempts remaining. Click "Insert New Card" to reset.`);
  } else {
    setBanner("warn", `PIN rejected (SW ${res.data.swHex}): ${res.data.swMeaning}`);
  }
}

async function changePin() {
  const oldPinEl = el("oldPinInput");
  const newPinEl = el("newPinInput");
  const oldPin = oldPinEl.value;
  const newPin = newPinEl.value;
  oldPinEl.value = "";
  newPinEl.value = "";

  const res = await apiRequest(
    "/api/change-pin",
    { method: "POST", body: JSON.stringify({ oldPin, newPin }) },
    "CHANGE_PIN"
  );
  if (!res) return;

  if (res.data.success) {
    setBanner("success", "PIN changed successfully (SW 9000). Session cleared — please verify using your new PIN.");
  } else {
    setBanner("error", `Change PIN failed (SW ${res.data.swHex}): ${res.data.swMeaning}`);
  }
}

async function getStudentInfo() {
  const res = await apiRequest("/api/student", { method: "GET" }, "GET_STUDENT_ID");
  if (!res) return;

  if (res.data.success) {
    const kv = parseKeyValues(res.data.responseData);
    el("fieldStudentId").textContent = kv.ID || "—";
    el("fieldStudentName").textContent = kv.NAME || "—";
    el("fieldCardType").textContent = kv.TYPE || "—";
    el("fieldCardStatus").textContent = kv.STATUS || "—";
    el("cardHolderName").textContent = kv.NAME || "Demo Student";
    el("cardHolderId").textContent = `ID: ${kv.ID || ""}`;
    setBanner("success", `Student profile retrieved from applet (SW ${res.data.swHex}).`);
  } else {
    clearStudentFields();
    setBanner("error", `Cannot read student info (SW ${res.data.swHex}): ${res.data.swMeaning}`);
  }
}

async function checkAccess(area) {
  const res = await apiRequest(
    "/api/access",
    { method: "POST", body: JSON.stringify({ area }) },
    `CHECK_ACCESS (${area})`
  );
  if (!res) return;

  const box = el("accessResultBox");
  if (res.data.success) {
    const decision = res.data.responseData;
    const allowed = decision === "ALLOWED";
    box.className = `access-result ${allowed ? "allowed" : "denied"}`;
    box.textContent = `${area}: ${decision} (SW ${res.data.swHex})`;
    setBanner(allowed ? "success" : "warn", `On-card access decision for ${area}: ${decision} (SW ${res.data.swHex})`);
  } else {
    box.className = "access-result denied";
    box.textContent = `${area}: REJECTED — SW ${res.data.swHex} (${res.data.swMeaning})`;
    setBanner("error", `Access check rejected (SW ${res.data.swHex}): ${res.data.swMeaning}`);
  }
}

async function logout() {
  const res = await apiRequest("/api/logout", { method: "POST" }, "LOGOUT");
  if (!res) return;
  el("accessResultBox").className = "access-result";
  el("accessResultBox").textContent = "Session logged out. Authenticate again to check access.";
  setBanner("info", `Logged out (SW ${res.data.swHex}). Protected commands now require PIN authentication.`);
}

async function resetCard() {
  const res = await apiRequest("/api/card/reset", { method: "POST" }, "INSERT_NEW_CARD");
  if (!res) return;
  el("accessResultBox").className = "access-result";
  el("accessResultBox").textContent = "Fresh virtual card inserted. Default demo PIN: 1234.";
  setBanner("info", "Fresh virtual card inserted into jCardSim (ACTIVE, 3 attempts, default PIN 1234).");
}

async function warmReset() {
  const res = await apiRequest("/api/card/warm-reset", { method: "POST" }, "WARM_RESET (DESELECT)");
  if (!res) return;
  el("accessResultBox").className = "access-result";
  el("accessResultBox").textContent = "Card power reset (deselected). Auth session cleared; try counter preserved.";
  setBanner("info", "Card warm-reset complete: session cleared while preserving OwnerPIN try counter / block state.");
}

// Event wiring
el("btnRefreshStatus").addEventListener("click", refreshStatus);
el("btnVerifyPin").addEventListener("click", verifyPin);
el("pinInput").addEventListener("keydown", (e) => { if (e.key === "Enter") verifyPin(); });
el("btnChangePin").addEventListener("click", changePin);
el("btnGetStudent").addEventListener("click", getStudentInfo);
el("btnLogout").addEventListener("click", logout);
el("btnResetCard").addEventListener("click", resetCard);
el("btnWarmReset").addEventListener("click", warmReset);
el("btnClearLog").addEventListener("click", () => { el("apduLogBody").replaceChildren(); });

document.querySelectorAll(".btn-area").forEach((btn) => {
  btn.addEventListener("click", () => checkAccess(btn.dataset.area));
});

// Load real initial card status on startup
refreshStatus();
