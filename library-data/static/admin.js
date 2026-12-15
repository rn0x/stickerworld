"use strict";

(() => {
  const CATEGORY_LABELS = {
    FUNNY: "مضحكة",
    TEXT: "كتابة",
    ISLAMIC: "إسلامية",
    LOVE: "حب",
    OTHER: "غير ذلك",
  };

  const ERROR_TEXT = {
    invalid_credentials: "بيانات الدخول غير صحيحة.",
    rate_limited: "محاولات كثيرة. حاول بعد قليل.",
    invalid_category: "الفئة غير صالحة.",
    invalid_id: "معرّف الحزمة غير صالح.",
    invalid_pack: "الملف ليس حزمة .stkpack صالحة.",
    pack_too_large: "حجم الملف أكبر من الحد المسموح.",
    exists: "توجد حزمة بنفس المعرّف. فعّل «استبدال» أو أعد تسمية الملف.",
    weak_password: "كلمة المرور قصيرة جدًا (10 أحرف على الأقل).",
    unauthorized: "انتهت الجلسة. سجّل الدخول مجددًا.",
    csrf: "فشل التحقق الأمني. أعد تحميل الصفحة.",
    forbidden: "طلب مرفوض.",
    not_found: "العنصر غير موجود.",
    server_error: "خطأ غير متوقع في الخادم.",
  };

  const $ = (id) => document.getElementById(id);

  let csrfToken = null;
  let selectedFile = null;
  let packsCache = [];
  let toastTimer = null;

  function toast(message, isError = false) {
    const el = $("toast");
    el.textContent = message;
    el.classList.toggle("error", isError);
    el.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove("show"), 3600);
  }

  function textForError(payload) {
    if (!payload) return "حدث خطأ.";
    return ERROR_TEXT[payload.code] || payload.error || "حدث خطأ.";
  }

  async function api(path, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    if (options.json !== undefined) {
      headers["Content-Type"] = "application/json";
    }
    if (options.csrf && csrfToken) {
      headers["X-CSRF-Token"] = csrfToken;
    }
    const response = await fetch(path, {
      method: options.method || "GET",
      credentials: "same-origin",
      headers,
      body: options.json !== undefined ? JSON.stringify(options.json) : options.body,
    });
    let payload = null;
    try {
      payload = await response.json();
    } catch (_) {
      payload = null;
    }
    if (!response.ok) {
      const error = new Error(textForError(payload));
      error.status = response.status;
      error.payload = payload;
      throw error;
    }
    return payload;
  }

  function showLogin() {
    csrfToken = null;
    $("dash-view").classList.add("hidden");
    $("login-view").classList.remove("hidden");
    $("password").value = "";
    $("password").focus();
  }

  function showDashboard() {
    $("login-view").classList.add("hidden");
    $("dash-view").classList.remove("hidden");
  }

  function formatSize(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "0 KB";
    if (bytes >= 1024 * 1024) return (bytes / (1024 * 1024)).toFixed(1) + " MB";
    return Math.max(1, Math.round(bytes / 1024)) + " KB";
  }

  function formatDate(iso) {
    if (!iso) return "";
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return "";
    return date.toLocaleString("ar", { dateStyle: "medium", timeStyle: "short" });
  }

  async function loadSession() {
    try {
      const session = await api("/api/session");
      if (session.authenticated) {
        csrfToken = session.csrfToken;
        showDashboard();
        await loadPacks();
      } else {
        showLogin();
      }
    } catch (_) {
      showLogin();
    }
  }

  async function loadPacks() {
    try {
      const data = await api("/api/packs");
      packsCache = data.packs || [];
      renderPacks();
    } catch (error) {
      if (error.status === 401) {
        showLogin();
      } else {
        toast(error.message, true);
      }
    }
  }

  function renderPacks() {
    const grid = $("packs-grid");
    grid.replaceChildren();
    $("packs-empty").classList.toggle("hidden", packsCache.length > 0);
    let total = 0;
    for (const pack of packsCache) {
      total += Number(pack.bytes) || 0;
      grid.appendChild(buildPackCard(pack));
    }
    $("stat-count").textContent = String(packsCache.length);
    $("stat-size").textContent = formatSize(total);
  }

  function buildPackCard(pack) {
    const card = document.createElement("article");
    card.className = "pack-card";

    const cover = document.createElement("div");
    cover.className = "pack-cover";
    const img = document.createElement("img");
    img.loading = "lazy";
    img.alt = pack.name;
    img.src = "/" + pack.cover + "?v=" + encodeURIComponent(pack.version);
    img.addEventListener("error", () => img.remove());
    cover.appendChild(img);

    const badges = document.createElement("div");
    badges.className = "pack-badges";
    const typeBadge = document.createElement("span");
    typeBadge.className = "badge" + (pack.animated ? " animated" : "");
    typeBadge.textContent = pack.animated ? "متحركة" : "ثابتة";
    badges.appendChild(typeBadge);
    if (pack.hasSound) {
      const soundBadge = document.createElement("span");
      soundBadge.className = "badge sound";
      soundBadge.textContent = "بصوت";
      badges.appendChild(soundBadge);
    }
    cover.appendChild(badges);

    const versionBadge = document.createElement("span");
    versionBadge.className = "badge version";
    versionBadge.textContent = "v" + pack.version;
    cover.appendChild(versionBadge);
    card.appendChild(cover);

    const body = document.createElement("div");
    body.className = "pack-body";

    const name = document.createElement("div");
    name.className = "pack-name";
    name.textContent = pack.name;
    body.appendChild(name);

    const meta = document.createElement("div");
    meta.className = "pack-meta";
    meta.textContent = pack.id + " • " + pack.stickerCount + " ملصق • " + formatSize(pack.bytes);
    body.appendChild(meta);

    const actions = document.createElement("div");
    actions.className = "pack-actions";

    const select = document.createElement("select");
    select.setAttribute("aria-label", "فئة " + pack.name);
    for (const [value, label] of Object.entries(CATEGORY_LABELS)) {
      const option = document.createElement("option");
      option.value = value;
      option.textContent = label;
      if (value === pack.category) option.selected = true;
      select.appendChild(option);
    }
    select.addEventListener("change", async () => {
      select.disabled = true;
      try {
        await api("/api/packs/" + encodeURIComponent(pack.id), {
          method: "PATCH",
          csrf: true,
          json: { category: select.value },
        });
        toast("تم تحديث الفئة.");
        await loadPacks();
      } catch (error) {
        toast(error.message, true);
        select.value = pack.category;
        select.disabled = false;
      }
    });
    actions.appendChild(select);

    const link = document.createElement("a");
    link.href = "/" + pack.file;
    link.target = "_blank";
    link.rel = "noopener";
    link.textContent = "فتح الملف";
    actions.appendChild(link);

    const removeBtn = document.createElement("button");
    removeBtn.type = "button";
    removeBtn.className = "btn danger small";
    removeBtn.textContent = "حذف";
    removeBtn.addEventListener("click", async () => {
      if (!window.confirm("حذف الحزمة «" + pack.name + "» نهائيًا من المكتبة؟")) return;
      removeBtn.disabled = true;
      try {
        await api("/api/packs/" + encodeURIComponent(pack.id), { method: "DELETE", csrf: true });
        toast("تم حذف الحزمة.");
        await loadPacks();
      } catch (error) {
        toast(error.message, true);
        removeBtn.disabled = false;
      }
    });
    actions.appendChild(removeBtn);

    body.appendChild(actions);
    card.appendChild(body);
    return card;
  }

  function setSelectedFile(file) {
    selectedFile = file || null;
    const info = $("file-info");
    if (selectedFile) {
      info.textContent = selectedFile.name + " • " + formatSize(selectedFile.size);
      info.classList.add("has-file");
    } else {
      info.textContent = "الحد الأقصى 64MB • يجب أن يكون الأرشيف صالحًا حسب مواصفة Sticker World";
      info.classList.remove("has-file");
    }
  }

  function uploadPack(replace) {
    if (!selectedFile) {
      toast("اختر ملف .stkpack أولًا.", true);
      return;
    }
    const category = $("upload-category").value;
    const params = new URLSearchParams({
      filename: selectedFile.name,
      category,
      replace: replace ? "1" : "0",
    });
    const xhr = new XMLHttpRequest();
    xhr.open("POST", "/api/packs?" + params.toString());
    xhr.withCredentials = true;
    xhr.setRequestHeader("Content-Type", "application/octet-stream");
    if (csrfToken) xhr.setRequestHeader("X-CSRF-Token", csrfToken);
    $("upload-status").classList.add("hidden");
    $("upload-progress-wrap").classList.remove("hidden");
    $("upload-progress").style.width = "0%";
    $("upload-progress-text").textContent = "0%";
    $("upload-btn").disabled = true;

    xhr.upload.addEventListener("progress", (event) => {
      if (!event.lengthComputable) return;
      const percent = Math.round((event.loaded / event.total) * 100);
      $("upload-progress").style.width = percent + "%";
      $("upload-progress-text").textContent = percent + "%";
    });

    xhr.addEventListener("load", async () => {
      $("upload-btn").disabled = false;
      let payload = null;
      try {
        payload = JSON.parse(xhr.responseText);
      } catch (_) {
        payload = null;
      }
      if (xhr.status >= 200 && xhr.status < 300) {
        $("upload-progress").style.width = "100%";
        $("upload-progress-text").textContent = "تم";
        toast("تم رفع الحزمة وتحديث الكتالوج.");
        setSelectedFile(null);
        $("pack-file").value = "";
        $("upload-replace").checked = false;
        await loadPacks();
        return;
      }
      if (xhr.status === 409 && payload && payload.code === "exists" && !replace) {
        const ok = window.confirm(
          "توجد حزمة بنفس المعرّف (" + (payload.existingId || "") + "). هل تريد استبدالها ورفع رقم الإصدار؟"
        );
        if (ok) {
          uploadPack(true);
          return;
        }
      }
      if (xhr.status === 401) {
        showLogin();
        return;
      }
      $("upload-progress-wrap").classList.add("hidden");
      const status = $("upload-status");
      status.textContent = textForError(payload);
      status.classList.remove("hidden");
    });

    xhr.addEventListener("error", () => {
      $("upload-btn").disabled = false;
      $("upload-progress-wrap").classList.add("hidden");
      const status = $("upload-status");
      status.textContent = "تعذّر الاتصال بالخادم.";
      status.classList.remove("hidden");
    });

    xhr.send(selectedFile);
  }

  async function init() {
    $("login-form").addEventListener("submit", async (event) => {
      event.preventDefault();
      const errorEl = $("login-error");
      errorEl.classList.add("hidden");
      $("login-btn").disabled = true;
      try {
        const result = await api("/api/login", {
          method: "POST",
          json: { password: $("password").value },
        });
        csrfToken = result.csrfToken;
        showDashboard();
        await loadPacks();
      } catch (error) {
        errorEl.textContent = error.message;
        errorEl.classList.remove("hidden");
      } finally {
        $("login-btn").disabled = false;
      }
    });

    $("logout-btn").addEventListener("click", async () => {
      try {
        await api("/api/logout", { method: "POST", csrf: true, json: {} });
      } catch (_) {
        // Session may already be gone.
      }
      showLogin();
    });

    const dropzone = $("dropzone");
    const fileInput = $("pack-file");
    dropzone.addEventListener("click", () => fileInput.click());
    dropzone.addEventListener("keydown", (event) => {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        fileInput.click();
      }
    });
    fileInput.addEventListener("change", () => {
      setSelectedFile(fileInput.files && fileInput.files[0] ? fileInput.files[0] : null);
    });
    ["dragenter", "dragover"].forEach((name) => {
      dropzone.addEventListener(name, (event) => {
        event.preventDefault();
        dropzone.classList.add("dragover");
      });
    });
    ["dragleave", "drop"].forEach((name) => {
      dropzone.addEventListener(name, (event) => {
        event.preventDefault();
        dropzone.classList.remove("dragover");
      });
    });
    dropzone.addEventListener("drop", (event) => {
      const file = event.dataTransfer && event.dataTransfer.files ? event.dataTransfer.files[0] : null;
      if (file) setSelectedFile(file);
    });

    $("upload-form").addEventListener("submit", (event) => {
      event.preventDefault();
      uploadPack($("upload-replace").checked);
    });

    $("refresh-btn").addEventListener("click", () => loadPacks());

    await loadSession();
  }

  document.addEventListener("DOMContentLoaded", init);
})();
