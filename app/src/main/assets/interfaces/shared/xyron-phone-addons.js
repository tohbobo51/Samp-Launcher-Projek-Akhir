/* Xyron Phone Addons (Modular Runtime Layer)
 * - Fase 1: Server-authoritative Data Quota HUD (5G/signal/red<10%/X when 0), requireInternet(appKey),
 *           Pengaturan > Data Seluler + WiFi toggle + usage breakdown + Tech Zone GPS shortcut
 * - Fase 2: Shared XyronMapEngine integration for Full Map overlay + Phone GPS screen (pinch zoom + POI cards)
 * - Fase 3: Real YouTube IFrame Player API (origin/error 150/153, getPlaybackQuality(), Hemat Data, 15s EV_DATA_TICK)
 * - Fase 4: Real Live Camera (transparent viewfinder, rear/selfie, 2-finger pinch zoom 1x-5x, grid, flash,
 *           filters baked to JPEG, real files/gallery/ viewer & quota-metered share) + Call/VC quota UI
 * - Gojek/Grab Super-App (GoRide, GoFood, GoSend)
 */
(function () {
    "use strict";

    const EV = {
        GPS_SET: 6,
        DATA_SYNC: 26,
        DATA_TICK: 27,
        DATA_DENIED: 28,
        FACTION_SYNC: 29,
        ATM_OPEN: 30,
        GOJEK_ACTION: 31,
        DATA_WIFI: 32,
        CALL_ACTION: 33,
        CHAT_SEND: 34
    };

    const bridge = window.Android || window.samp || null;
    function callBridge(fn, ...args) {
        if (!bridge || typeof bridge[fn] !== "function") return null;
        try { return bridge[fn](...args); } catch (_) { return null; }
    }
    function sendPkt(evId, obj) {
        callBridge("sendCustomPacketJson", evId, JSON.stringify(obj || {}));
    }

    const state = {
        dataKb: 512000,
        maxKb: 512000,
        wifi: false,
        wifiToggle: false,
        wifiReqProp: false,
        usedToday: 0,
        usage: { wa: 0, x: 0, yt: 0, gojek: 0, bank: 0, gps: 0, call: 0, vc: 0 },
        faction: { faction: 0, factionName: "Warga", rank: 0, duty: false, salary: 0, admin: 0 },
        warned10: false,
        warned0: false,
        ytPlayer: null,
        ytTickTimer: null,
        ytPlaying: false,
        ytHemat: true,
        ytProxyUrl: localStorage.getItem("xyron_yt_proxy") || "",
        camMode: 0, // 0 off, 1 rear, 2 selfie
        camZoom: 1.0,
        camYaw: 0.0,
        camPitch: 0.0,
        camFilter: "Normal",
        camGrid: false,
        callActive: false,
        callIsVideo: false,
        callSec: 0,
        callTimer: null,
        gpsMapInstance: null,
        fullMapInstance: null
    };

    const DEMO_YT_VIDEOS = [
        { id: "aqz-KE-bpKQ", title: "Big Buck Bunny (Demo Offline/Embed)", channel: "Blender Open Movie" },
        { id: "ysz5S6PUM-U", title: "City Drive Ambient (Demo)", channel: "Open Demo" },
        { id: "M7lc1UVf-VE", title: "YouTube Player API Demo", channel: "YouTube Developers" }
    ];

    const CAM_FILTERS = {
        Normal: "none",
        Warm: "sepia(0.28) saturate(1.28) brightness(1.04)",
        Cool: "hue-rotate(18deg) saturate(1.1) contrast(1.05)",
        Vintage: "sepia(0.5) contrast(1.12) brightness(0.95)",
        "B&W": "grayscale(1) contrast(1.15)",
        Vivid: "saturate(1.5) contrast(1.1)"
    };

    function fmtQuota(kb) {
        if (kb >= 1048576) return `${(kb / 1048576).toFixed(2)} GB`;
        if (kb >= 1024) return `${(kb / 1024).toFixed(0)} MB`;
        return `${Math.max(0, Math.round(kb))} KB`;
    }

    function routeToNearestTechZone() {
        sendPkt(EV.GPS_SET, { active: true, x: 1466.2, y: -1742.5, z: 13.5, label: "Tech Zone LS (Paket Data)" });
        toast("GPS diarahkan ke Tech Zone LS untuk beli Paket Data!");
    }

    function injectCss() {
        const st = document.createElement("style");
        st.textContent = `
#xy-toast{position:fixed;top:14px;left:50%;transform:translateX(-50%);background:rgba(15,23,42,.95);color:#fff;padding:10px 16px;border-radius:99px;font:700 12.5px Inter,sans-serif;z-index:99999;border:1px solid rgba(56,189,248,.6);box-shadow:0 8px 24px rgba(0,0,0,.5);display:none;max-width:90vw;text-align:center}
#xy-toast.show{display:block}
#xy-dock{position:fixed;right:10px;bottom:14px;display:flex;flex-direction:column;gap:7px;z-index:8800}
.xy-fab{width:46px;height:46px;border-radius:14px;border:1px solid rgba(255,255,255,.22);background:rgba(10,16,26,.92);color:#fff;font-size:19px;display:flex;align-items:center;justify-content:center;cursor:pointer;box-shadow:0 6px 18px rgba(0,0,0,.5)}
.xy-fab:active{transform:scale(.93)}
.xy-sheet{position:fixed;inset:0;background:rgba(6,10,16,.96);color:#f8fafc;z-index:9500;display:none;flex-direction:column;font-family:Inter,Roboto,system-ui,sans-serif}
.xy-sheet.open{display:flex}
.xy-sheet-head{display:flex;align-items:center;justify-content:space-between;padding:12px 14px;background:rgba(15,23,42,.95);border-bottom:1px solid rgba(255,255,255,.1);gap:10px}
.xy-sheet-title{font-size:15px;font-weight:800}
.xy-sheet-close{min-width:44px;min-height:40px;border-radius:10px;border:1px solid rgba(255,255,255,.2);background:rgba(255,255,255,.08);color:#fff;font-weight:800;cursor:pointer}
.xy-sheet-body{flex:1;overflow-y:auto;padding:12px;display:flex;flex-direction:column;gap:10px}
.xy-card{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.1);border-radius:14px;padding:12px}
.xy-btn{min-height:44px;border:none;border-radius:12px;padding:0 14px;font:800 13.5px Inter,sans-serif;cursor:pointer;background:#38bdf8;color:#082f49}
.xy-btn.green{background:#22c55e;color:#052e16}
.xy-btn.red{background:#ef4444;color:#fff}
.xy-btn.dark{background:rgba(255,255,255,.12);color:#fff}
.xy-bar{height:10px;border-radius:99px;background:rgba(255,255,255,.1);overflow:hidden;margin-top:8px}
.xy-bar-fill{height:100%;background:linear-gradient(90deg,#22c55e,#38bdf8);transition:width .25s ease}
.xy-bar-fill.low{background:linear-gradient(90deg,#ef4444,#f97316)}
.xy-usage-row{display:flex;justify-content:space-between;font-size:13px;padding:6px 0;border-bottom:1px solid rgba(255,255,255,.06)}
.xy-tabs{display:flex;gap:6px}
.xy-tab{flex:1;min-height:42px;border-radius:10px;border:1px solid rgba(255,255,255,.14);background:rgba(255,255,255,.06);color:#cbd5e1;font-weight:700;font-size:13px;cursor:pointer}
.xy-tab.active{background:#22c55e;color:#052e16;border-color:#22c55e}
.xy-input{width:100%;min-height:42px;border-radius:10px;border:1px solid rgba(255,255,255,.18);background:rgba(0,0,0,.35);color:#fff;padding:0 12px;font-size:13px}
/* Camera Live Transparent Viewfinder */
#xy-cam-sheet{background:transparent !important}
#xy-cam-sheet .xy-cam-view{position:relative;flex:1;background:transparent;overflow:hidden;touch-action:none}
.xy-cam-grid{position:absolute;inset:0;pointer-events:none;display:none;background-image:linear-gradient(to right,rgba(255,255,255,.28) 1px,transparent 1px),linear-gradient(to bottom,rgba(255,255,255,.28) 1px,transparent 1px);background-size:33.33% 33.33%}
.xy-cam-grid.show{display:block}
.xy-cam-filter-tint{position:absolute;inset:0;pointer-events:none;mix-blend-mode:soft-light;opacity:.32}
.xy-cam-focus{position:absolute;width:64px;height:64px;border:2px solid #facc15;border-radius:10px;transform:translate(-50%,-50%);pointer-events:none;display:none}
.xy-cam-flash{position:absolute;inset:0;background:#fff;opacity:0;pointer-events:none;transition:opacity .12s ease}
.xy-cam-bar{background:rgba(6,10,16,.84);padding:10px 14px;display:flex;align-items:center;justify-content:space-between;gap:10px}
.xy-shutter{width:64px;height:64px;border-radius:50%;border:4px solid #fff;background:rgba(255,255,255,.25);cursor:pointer}
.xy-shutter:active{transform:scale(.92);background:#fff}
.xy-filters{display:flex;gap:6px;overflow-x:auto;padding:6px 12px;background:rgba(6,10,16,.78)}
.xy-chip{min-height:34px;padding:0 12px;border-radius:99px;border:1px solid rgba(255,255,255,.22);background:rgba(255,255,255,.08);color:#fff;font-size:12px;font-weight:700;white-space:nowrap;cursor:pointer}
.xy-chip.active{background:#facc15;color:#0f172a;border-color:#facc15}
.xy-gal-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:8px}
.xy-gal-item{position:relative;border-radius:10px;overflow:hidden;background:#0f172a;border:1px solid rgba(255,255,255,.12)}
.xy-gal-item img{width:100%;height:110px;object-fit:cover;display:block}
.xy-gal-meta{padding:5px;font-size:10.5px;display:flex;justify-content:space-between;align-items:center;gap:4px}
`;
        document.head.appendChild(st);
    }

    let toastT = null;
    function toast(msg) {
        const el = document.getElementById("xy-toast");
        if (!el) return;
        el.textContent = msg;
        el.classList.add("show");
        if (toastT) clearTimeout(toastT);
        toastT = setTimeout(() => el.classList.remove("show"), 2600);
    }

    function updateStatusBar() {
        const el = document.getElementById("statusNetLabel");
        if (!el) return;
        const pct = state.maxKb > 0 ? (state.dataKb / state.maxKb) : 0;
        if (state.wifi) {
            el.textContent = "WiFi";
            el.style.color = "#38bdf8";
        } else if (state.dataKb <= 0) {
            el.textContent = "✕ No Data";
            el.style.color = "#ef4444";
        } else if (pct < 0.10) {
            el.textContent = `5G ${fmtQuota(state.dataKb)}`;
            el.style.color = "#ef4444";
        } else {
            el.textContent = `5G ${fmtQuota(state.dataKb)}`;
            el.style.color = "";
        }
        const bar = document.getElementById("xy-data-bar");
        const val = document.getElementById("xy-data-val");
        const wifiBtn = document.getElementById("xy-wifi-toggle");
        const usageEl = document.getElementById("xy-usage-list");
        if (bar) {
            bar.style.width = `${Math.min(100, Math.max(0, Math.round(pct * 100)))}%`;
            bar.classList.toggle("low", !state.wifi && pct < 0.10);
        }
        if (val) val.textContent = state.wifi ? `WiFi Aktif (${fmtQuota(state.dataKb)})` : `${fmtQuota(state.dataKb)} / ${fmtQuota(state.maxKb)}`;
        if (wifiBtn) wifiBtn.textContent = state.wifiToggle ? "Matikan WiFi" : "Aktifkan WiFi";
        if (usageEl) {
            const labels = [["wa","WhatsApp / DM"],["x","X / Feed"],["yt","YouTube"],["gojek","Gojek / Grab"],["bank","Bank / ATM"],["gps","GPS / Peta"],["call","Telepon"],["vc","Video Call"]];
            usageEl.innerHTML = labels.map(([k, lbl]) => `<div class="xy-usage-row"><span>${lbl}</span><strong>${fmtQuota(state.usage[k] || 0)}</strong></div>`).join("");
        }
    }

    function stopAllMeteredMedia() {
        if (state.ytPlayer && typeof state.ytPlayer.pauseVideo === "function") {
            try { state.ytPlayer.pauseVideo(); } catch (_) {}
        }
        if (state.ytTickTimer) { clearInterval(state.ytTickTimer); state.ytTickTimer = null; }
        state.ytPlaying = false;
        if (state.callActive) endCall();
    }

    window.requireInternet = function requireInternet(appKey) {
        if (appKey === "camera" || appKey === "airdrop") return true;
        if (state.wifi || state.dataKb > 0) return true;
        stopAllMeteredMedia();
        openSheet("xy-offline-sheet");
        return false;
    };

    function playShutterSound() {
        try {
            const ac = new (window.AudioContext || window.webkitAudioContext)();
            const osc = ac.createOscillator();
            const g = ac.createGain();
            osc.type = "triangle";
            osc.frequency.setValueAtTime(920, ac.currentTime);
            osc.frequency.exponentialRampToValueAtTime(140, ac.currentTime + 0.08);
            g.gain.setValueAtTime(0.18, ac.currentTime);
            g.gain.exponentialRampToValueAtTime(0.001, ac.currentTime + 0.09);
            osc.connect(g); g.connect(ac.destination);
            osc.start(); osc.stop(ac.currentTime + 0.1);
        } catch (_) {}
    }

    function openSheet(id) {
        document.querySelectorAll(".xy-sheet").forEach((s) => s.classList.remove("open"));
        const el = document.getElementById(id);
        if (el) el.classList.add("open");
    }
    function closeAllSheets() {
        document.querySelectorAll(".xy-sheet").forEach((s) => s.classList.remove("open"));
        if (state.camMode !== 0) setCameraLens(0);
        if (state.ytPlayer && typeof state.ytPlayer.pauseVideo === "function") {
            try { state.ytPlayer.pauseVideo(); } catch (_) {}
        }
        if (state.ytTickTimer) { clearInterval(state.ytTickTimer); state.ytTickTimer = null; }
    }

    function setCameraLens(mode) {
        state.camMode = mode;
        callBridge("setPhoneCameraLens", mode, state.camZoom, state.camYaw, state.camPitch);
        const zLbl = document.getElementById("xy-cam-zoom-lbl");
        if (zLbl) zLbl.textContent = `${state.camZoom.toFixed(1)}x`;
        const lensBtn = document.getElementById("xy-cam-flip");
        if (lensBtn) lensBtn.textContent = mode === 2 ? "Selfie" : "Belakang";
    }

    function bakeFilterAndSave(dataUrl, filterName, cb) {
        const css = CAM_FILTERS[filterName] || "none";
        if (css === "none" && state.camMode !== 2) { cb(dataUrl); return; }
        const img = new Image();
        img.onload = () => {
            const c = document.createElement("canvas");
            c.width = img.width; c.height = img.height;
            const cx = c.getContext("2d");
            cx.filter = css;
            if (state.camMode === 2) { cx.translate(c.width, 0); cx.scale(-1, 1); }
            cx.drawImage(img, 0, 0);
            cb(c.toDataURL("image/jpeg", 0.8));
        };
        img.onerror = () => cb(dataUrl);
        img.src = dataUrl;
    }

    function refreshGallery() {
        const grid = document.getElementById("xy-gal-grid");
        if (!grid) return;
        const raw = callBridge("listGalleryPhotos");
        let list = [];
        try { list = JSON.parse(raw || "[]"); } catch (_) {}
        if (!list.length) {
            grid.innerHTML = `<div class="xy-card" style="grid-column:1/-1;text-align:center;color:#94a3b8;">Belum ada foto asli. Ambil foto lewat Kamera Live!</div>`;
            return;
        }
        grid.innerHTML = list.map((p) => `
            <div class="xy-gal-item">
                <img src="${p.path}" alt="${p.name}" loading="lazy">
                <div class="xy-gal-meta">
                    <span>${p.sizeKb || 120} KB</span>
                    <button class="xy-chip" data-share="${p.name}" type="button">WA</button>
                    <button class="xy-chip" data-del="${p.name}" type="button">🗑</button>
                </div>
            </div>
        `).join("");
        grid.querySelectorAll("[data-del]").forEach((b) => b.addEventListener("click", () => {
            callBridge("deleteGalleryPhoto", b.dataset.del);
            refreshGallery();
        }));
        grid.querySelectorAll("[data-share]").forEach((b) => b.addEventListener("click", () => {
            if (!window.requireInternet("wa")) return;
            sendPkt(EV.CHAT_SEND, { app: "wa", photo: true });
            toast("Foto dikirim via WA (250 KB)!");
        }));
    }

    function startCall(isVideo) {
        if (!window.requireInternet(isVideo ? "vc" : "call")) return;
        state.callActive = true;
        state.callIsVideo = !!isVideo;
        state.callSec = 0;
        sendPkt(EV.CALL_ACTION, { action: isVideo ? "video" : "start", targetId: -1 });
        document.getElementById("xy-call-mode").textContent = isVideo ? "VIDEO CALL (100 KB/dtk)" : "TELEPON SUARA (7 KB/dtk)";
        openSheet("xy-call-sheet");
        if (state.callTimer) clearInterval(state.callTimer);
        state.callTimer = setInterval(() => {
            state.callSec++;
            const m = String(Math.floor(state.callSec / 60)).padStart(2, "0");
            const s = String(state.callSec % 60).padStart(2, "0");
            const el = document.getElementById("xy-call-timer");
            if (el) el.textContent = `${m}:${s}`;
        }, 1000);
    }

    function endCall() {
        state.callActive = false;
        if (state.callTimer) { clearInterval(state.callTimer); state.callTimer = null; }
        sendPkt(EV.CALL_ACTION, { action: "end" });
        const el = document.getElementById("xy-call-sheet");
        if (el) el.classList.remove("open");
    }

    function ensureYouTubeApi(cb) {
        if (window.YT && window.YT.Player) { cb(); return; }
        const prev = window.onYouTubeIframeAPIReady;
        window.onYouTubeIframeAPIReady = () => { if (prev) prev(); cb(); };
        if (!document.getElementById("xy-yt-api-script")) {
            const sc = document.createElement("script");
            sc.id = "xy-yt-api-script";
            sc.src = "https://www.youtube.com/iframe_api";
            document.head.appendChild(sc);
        }
    }

    function playYouTubeVideo(videoId, title) {
        if (!window.requireInternet("yt")) return;
        const wrap = document.getElementById("xy-yt-player-wrap");
        const errBox = document.getElementById("xy-yt-err");
        errBox.style.display = "none";
        document.getElementById("xy-yt-now").textContent = title || videoId;
        sendPkt(EV.CHAT_SEND, { ytLoad: true });

        const maxW = state.ytHemat ? 320 : 640;
        const maxH = state.ytHemat ? 180 : 360;
        wrap.style.maxWidth = `${maxW}px`;
        wrap.innerHTML = `<div id="xy-yt-iframe"></div>`;

        ensureYouTubeApi(() => {
            try {
                state.ytPlayer = new window.YT.Player("xy-yt-iframe", {
                    width: String(maxW),
                    height: String(maxH),
                    videoId,
                    playerVars: {
                        autoplay: 1,
                        playsinline: 1,
                        rel: 0,
                        origin: location.origin && location.origin !== "null" ? location.origin : "https://xyron-rp.app"
                    },
                    events: {
                        onStateChange: (ev) => {
                            state.ytPlaying = (ev.data === window.YT.PlayerState.PLAYING);
                            if (state.ytPlaying && !state.ytTickTimer) {
                                state.ytTickTimer = setInterval(() => {
                                    if (!state.ytPlaying) return;
                                    let q = "medium";
                                    try { q = state.ytPlayer.getPlaybackQuality() || "medium"; } catch (_) {}
                                    const qLbl = document.getElementById("xy-yt-qual");
                                    if (qLbl) qLbl.textContent = `Kualitas aktual: ${q}`;
                                    sendPkt(EV.DATA_TICK, { app: "yt", quality: q });
                                }, 15000);
                            } else if (!state.ytPlaying && state.ytTickTimer) {
                                clearInterval(state.ytTickTimer);
                                state.ytTickTimer = null;
                            }
                        },
                        onError: (ev) => {
                            state.ytPlaying = false;
                            errBox.textContent = (ev.data === 150 || ev.data === 153 || ev.data === 101)
                                ? "Video tidak bisa diputar di sini (embed dibatasi pemilik video / error 150/153). Pilih video lain."
                                : `Gagal memuat video (kode ${ev.data}). Pilih video lain.`;
                            errBox.style.display = "block";
                        }
                    }
                });
            } catch (_) {
                errBox.textContent = "Player YouTube belum tersedia saat offline.";
                errBox.style.display = "block";
            }
        });
    }

    function buildUi() {
        injectCss();
        const toastEl = document.createElement("div");
        toastEl.id = "xy-toast";
        document.body.appendChild(toastEl);

        // Quick-access modular dock (Data, Full Map, Camera Live, YouTube, Gojek/Grab)
        const dock = document.createElement("div");
        dock.id = "xy-dock";
        dock.innerHTML = `
            <button class="xy-fab" data-open="xy-map-sheet" title="Peta Penuh" type="button">🗺</button>
            <button class="xy-fab" data-open="xy-cam-sheet" title="Kamera Live" type="button">📷</button>
            <button class="xy-fab" data-open="xy-yt-sheet" title="YouTube Asli" type="button">▶</button>
            <button class="xy-fab" data-open="xy-gojek-sheet" title="Gojek / Grab" type="button">🛵</button>
            <button class="xy-fab" data-open="xy-data-sheet" title="Data Seluler" type="button">📶</button>
        `;
        document.body.appendChild(dock);

        const sheetsHtml = `
<section id="xy-offline-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title">✕ Tidak Ada Koneksi</span><button class="xy-sheet-close" data-close>Tutup</button></div>
  <div class="xy-sheet-body" style="justify-content:center;align-items:center;text-align:center;">
    <div style="font-size:48px;">📵</div>
    <h2 style="margin:6px 0;">Kuota Internet Habis</h2>
    <p style="color:#94a3b8;max-width:300px;font-size:13.5px;">Aktifkan WiFi atau beli Paket Data di Tech Zone terdekat untuk memakai WhatsApp, X, YouTube, Gojek, Bank, GPS, dan Telepon.</p>
    <button id="xy-offline-gps" class="xy-btn green" type="button">Arahkan GPS ke Tech Zone</button>
  </div>
</section>

<section id="xy-data-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title">📶 Pengaturan › Data Seluler</span><button class="xy-sheet-close" data-close>Tutup</button></div>
  <div class="xy-sheet-body">
    <div class="xy-card">
      <div style="display:flex;justify-content:space-between;align-items:center;"><span>Sisa Kuota</span><strong id="xy-data-val">500 MB</strong></div>
      <div class="xy-bar"><div id="xy-data-bar" class="xy-bar-fill" style="width:100%"></div></div>
      <div style="display:flex;gap:8px;margin-top:12px;">
        <button id="xy-wifi-toggle" class="xy-btn" type="button" style="flex:1;">Aktifkan WiFi</button>
        <button id="xy-buy-data-gps" class="xy-btn green" type="button" style="flex:1;">Beli Paket Data</button>
      </div>
    </div>
    <div class="xy-card">
      <div style="font-weight:800;margin-bottom:6px;">Pemakaian Hari Ini</div>
      <div id="xy-usage-list"></div>
    </div>
    <div class="xy-card" style="display:flex;gap:8px;">
      <button id="xy-call-btn" class="xy-btn green" type="button" style="flex:1;">📞 Telepon (7 KB/dtk)</button>
      <button id="xy-vc-btn" class="xy-btn" type="button" style="flex:1;">📹 Video Call (100 KB/dtk)</button>
    </div>
  </div>
</section>

<section id="xy-map-sheet" class="xy-sheet">
  <div id="xy-map-mount" style="position:absolute;inset:0;"></div>
</section>

<section id="xy-gojek-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title">🛵 Gojek / Grab Super-App</span><button class="xy-sheet-close" data-close>Tutup</button></div>
  <div class="xy-sheet-body">
    <div class="xy-tabs">
      <button class="xy-tab active" data-gmode="goride" type="button">GoRide</button>
      <button class="xy-tab" data-gmode="gofood" type="button">GoFood</button>
      <button class="xy-tab" data-gmode="gosend" type="button">GoSend</button>
    </div>
    <div class="xy-card" style="display:flex;flex-direction:column;gap:8px;">
      <input id="xy-goj-item" class="xy-input" placeholder="Nama makanan / barang (untuk GoFood/GoSend)">
      <input id="xy-goj-note" class="xy-input" placeholder="Catatan lokasi / tujuan...">
      <button id="xy-goj-order" class="xy-btn green" type="button">Pesan Sekarang (8 KB)</button>
    </div>
    <div class="xy-card" style="font-size:12.5px;color:#94a3b8;">
      Fraksi: <strong id="xy-fac-label" style="color:#fff;">Warga</strong> • Gunakan <code>/duty</code> untuk menerima orderan sebagai driver.
    </div>
  </div>
</section>

<section id="xy-yt-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title">▶ YouTube</span><button class="xy-sheet-close" data-close>Tutup</button></div>
  <div class="xy-sheet-body">
    <div style="display:flex;gap:6px;">
      <input id="xy-yt-query" class="xy-input" placeholder="Cari video / tempel ID video YouTube...">
      <button id="xy-yt-search" class="xy-btn" type="button">Cari</button>
    </div>
    <div style="display:flex;justify-content:space-between;align-items:center;font-size:12.5px;">
      <label><input id="xy-yt-hemat" type="checkbox" checked> Hemat Data (player kecil)</label>
      <span id="xy-yt-qual" style="color:#38bdf8;">Kualitas aktual: -</span>
    </div>
    <div id="xy-yt-now" style="font-weight:800;font-size:13.5px;"></div>
    <div id="xy-yt-err" class="xy-card" style="display:none;border-color:#ef4444;color:#fecaca;font-size:13px;"></div>
    <div id="xy-yt-player-wrap" style="width:100%;max-width:320px;margin:0 auto;aspect-ratio:16/9;background:#000;border-radius:12px;overflow:hidden;"></div>
    <div style="font-size:11.5px;color:#94a3b8;">Daftar demo/fallback (isi proxy Vercel API v3 di Pengaturan untuk pencarian langsung):</div>
    <div id="xy-yt-list" style="display:flex;flex-direction:column;gap:6px;"></div>
  </div>
</section>

<section id="xy-cam-sheet" class="xy-sheet">
  <div class="xy-sheet-head" style="background:rgba(6,10,16,.72);">
    <span class="xy-sheet-title">📷 Kamera Live</span>
    <div style="display:flex;gap:6px;">
      <button id="xy-cam-grid-btn" class="xy-chip" type="button">Grid</button>
      <button id="xy-cam-gal-btn" class="xy-chip" type="button">Galeri</button>
      <button class="xy-sheet-close" data-close>Tutup</button>
    </div>
  </div>
  <div id="xy-cam-view" class="xy-cam-view">
    <div id="xy-cam-tint" class="xy-cam-filter-tint"></div>
    <div id="xy-cam-grid" class="xy-cam-grid"></div>
    <div id="xy-cam-focus" class="xy-cam-focus"></div>
    <div id="xy-cam-flash" class="xy-cam-flash"></div>
    <div id="xy-cam-zoom-lbl" style="position:absolute;top:12px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.6);padding:4px 12px;border-radius:99px;font-weight:800;font-size:12px;">1.0x</div>
  </div>
  <div id="xy-cam-filters" class="xy-filters"></div>
  <div class="xy-cam-bar">
    <button id="xy-cam-flip" class="xy-btn dark" type="button" style="min-width:94px;">Belakang</button>
    <button id="xy-cam-shutter" class="xy-shutter" type="button" aria-label="Ambil Foto"></button>
    <button id="xy-cam-zoom-btn" class="xy-btn dark" type="button" style="min-width:74px;">Zoom +</button>
  </div>
</section>

<section id="xy-gal-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title">🖼 Galeri Foto Asli</span><button class="xy-sheet-close" data-close>Tutup</button></div>
  <div class="xy-sheet-body"><div id="xy-gal-grid" class="xy-gal-grid"></div></div>
</section>

<section id="xy-call-sheet" class="xy-sheet">
  <div class="xy-sheet-head"><span class="xy-sheet-title" id="xy-call-mode">TELEPON</span><button class="xy-sheet-close" data-close>Minimize</button></div>
  <div class="xy-sheet-body" style="justify-content:center;align-items:center;text-align:center;">
    <div style="width:96px;height:96px;border-radius:50%;background:#1e293b;display:flex;align-items:center;justify-content:center;font-size:44px;border:3px solid #38bdf8;">👤</div>
    <div id="xy-call-timer" style="font-size:28px;font-weight:800;margin-top:8px;">00:00</div>
    <div style="font-size:12px;color:#94a3b8;">Terhubung • Kuota dipotong server per detik</div>
    <button id="xy-call-end" class="xy-btn red" type="button" style="min-width:160px;margin-top:16px;">Tutup Panggilan</button>
  </div>
</section>
`;
        document.body.insertAdjacentHTML("beforeend", sheetsHtml);

        // Bind dock buttons
        dock.querySelectorAll("[data-open]").forEach((btn) => btn.addEventListener("click", () => {
            const id = btn.dataset.open;
            if ((id === "xy-yt-sheet" || id === "xy-gojek-sheet" || id === "xy-map-sheet") && !window.requireInternet(id)) return;
            openSheet(id);
            if (id === "xy-map-sheet") {
                const mount = document.getElementById("xy-map-mount");
                if (!state.fullMapInstance && window.XyronMapEngine) {
                    state.fullMapInstance = window.XyronMapEngine.create(mount, {
                        mapImage: "../shared/map_gta5.jpg",
                        manifestUrl: "../shared/poi/poi_manifest.json",
                        compact: false,
                        onSetGps: (g) => { sendPkt(EV.GPS_SET, { active: true, x: g.x, y: g.y, z: 0, label: g.label }); toast(`GPS: ${g.label}`); },
                        onCancelGps: () => sendPkt(EV.GPS_SET, { active: false }),
                        onSearch: () => sendPkt(EV.CHAT_SEND, { gpsSearch: true }),
                        onClose: closeAllSheets
                    });
                } else if (state.fullMapInstance) {
                    state.fullMapInstance.resize();
                }
            } else if (id === "xy-cam-sheet") {
                setCameraLens(1);
            } else if (id === "xy-data-sheet") {
                sendPkt(EV.DATA_SYNC, {});
                updateStatusBar();
            }
        }));
        document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", closeAllSheets));

        document.getElementById("xy-offline-gps").addEventListener("click", () => { routeToNearestTechZone(); closeAllSheets(); });
        document.getElementById("xy-buy-data-gps").addEventListener("click", () => { routeToNearestTechZone(); closeAllSheets(); });
        document.getElementById("xy-wifi-toggle").addEventListener("click", () => sendPkt(EV.DATA_WIFI, { enabled: !state.wifiToggle }));
        document.getElementById("xy-call-btn").addEventListener("click", () => startCall(false));
        document.getElementById("xy-vc-btn").addEventListener("click", () => startCall(true));
        document.getElementById("xy-call-end").addEventListener("click", endCall);

        // Gojek/Grab tabs & order
        let gMode = "goride";
        document.querySelectorAll("[data-gmode]").forEach((t) => t.addEventListener("click", () => {
            gMode = t.dataset.gmode;
            document.querySelectorAll("[data-gmode]").forEach((x) => x.classList.toggle("active", x === t));
        }));
        document.getElementById("xy-goj-order").addEventListener("click", () => {
            if (!window.requireInternet("gojek")) return;
            sendPkt(EV.GOJEK_ACTION, {
                mode: gMode,
                item: document.getElementById("xy-goj-item").value.trim(),
                note: document.getElementById("xy-goj-note").value.trim()
            });
            toast(`Pesanan ${gMode.toUpperCase()} dikirim!`);
        });

        // YouTube list & controls
        const ytList = document.getElementById("xy-yt-list");
        ytList.innerHTML = DEMO_YT_VIDEOS.map((v) => `<button class="xy-card" style="text-align:left;color:#fff;cursor:pointer;" data-ytvid="${v.id}" data-ytt="${v.title}" type="button"><strong>${v.title}</strong><div style="font-size:11.5px;color:#94a3b8;">${v.channel}</div></button>`).join("");
        ytList.querySelectorAll("[data-ytvid]").forEach((b) => b.addEventListener("click", () => playYouTubeVideo(b.dataset.ytvid, b.dataset.ytt)));
        document.getElementById("xy-yt-hemat").addEventListener("change", (e) => { state.ytHemat = e.target.checked; });
        document.getElementById("xy-yt-search").addEventListener("click", () => {
            const q = document.getElementById("xy-yt-query").value.trim();
            if (/^[a-zA-Z0-9_-]{11}$/.test(q)) { playYouTubeVideo(q, `Video ${q}`); return; }
            if (state.ytProxyUrl && q) {
                fetch(`${state.ytProxyUrl}?q=${encodeURIComponent(q)}`).then((r) => r.json()).then((d) => {
                    if (Array.isArray(d.items) && d.items.length) playYouTubeVideo(d.items[0].id, d.items[0].title);
                }).catch(() => toast("Proxy YouTube tidak terjangkau."));
            } else {
                playYouTubeVideo(DEMO_YT_VIDEOS[0].id, DEMO_YT_VIDEOS[0].title);
            }
        });

        // Camera filters & gestures (2-finger pinch zoom 1x..5x + drag look + tap focus)
        const filBar = document.getElementById("xy-cam-filters");
        filBar.innerHTML = Object.keys(CAM_FILTERS).map((k, i) => `<button class="xy-chip${i === 0 ? " active" : ""}" data-fil="${k}" type="button">${k}</button>`).join("");
        filBar.querySelectorAll("[data-fil]").forEach((b) => b.addEventListener("click", () => {
            state.camFilter = b.dataset.fil;
            filBar.querySelectorAll("[data-fil]").forEach((x) => x.classList.toggle("active", x === b));
            document.getElementById("xy-cam-tint").style.backdropFilter = CAM_FILTERS[state.camFilter];
        }));
        document.getElementById("xy-cam-grid-btn").addEventListener("click", () => {
            state.camGrid = !state.camGrid;
            document.getElementById("xy-cam-grid").classList.toggle("show", state.camGrid);
        });
        document.getElementById("xy-cam-gal-btn").addEventListener("click", () => {
            setCameraLens(0);
            openSheet("xy-gal-sheet");
            refreshGallery();
        });
        document.getElementById("xy-cam-flip").addEventListener("click", () => setCameraLens(state.camMode === 2 ? 1 : 2));
        document.getElementById("xy-cam-zoom-btn").addEventListener("click", () => {
            state.camZoom = state.camZoom >= 4.5 ? 1.0 : Number((state.camZoom + 1.0).toFixed(1));
            setCameraLens(state.camMode || 1);
        });
        document.getElementById("xy-cam-shutter").addEventListener("click", () => {
            playShutterSound();
            const fl = document.getElementById("xy-cam-flash");
            fl.style.opacity = "0.9";
            setTimeout(() => { fl.style.opacity = "0"; }, 110);
            if (bridge && typeof bridge.captureGamePhotoWithMeta === "function") {
                callBridge("captureGamePhotoWithMeta", state.camFilter, "Los Santos");
            } else {
                callBridge("captureGamePhoto");
            }
        });

        const camView = document.getElementById("xy-cam-view");
        const cPtrs = new Map();
        let cPinch = 0;
        camView.addEventListener("pointerdown", (e) => {
            cPtrs.set(e.pointerId, { x: e.clientX, y: e.clientY });
            const fx = document.getElementById("xy-cam-focus");
            const r = camView.getBoundingClientRect();
            fx.style.left = `${e.clientX - r.left}px`;
            fx.style.top = `${e.clientY - r.top}px`;
            fx.style.display = "block";
            setTimeout(() => { fx.style.display = "none"; }, 450);
            if (cPtrs.size === 2) {
                const [a, b] = Array.from(cPtrs.values());
                cPinch = Math.hypot(a.x - b.x, a.y - b.y);
            }
        });
        camView.addEventListener("pointermove", (e) => {
            if (!cPtrs.has(e.pointerId)) return;
            const prev = cPtrs.get(e.pointerId);
            const cur = { x: e.clientX, y: e.clientY };
            cPtrs.set(e.pointerId, cur);
            if (cPtrs.size === 1) {
                state.camYaw -= (cur.x - prev.x) * 0.005;
                state.camPitch = Math.max(-0.7, Math.min(0.7, state.camPitch - (cur.y - prev.y) * 0.004));
                setCameraLens(state.camMode || 1);
            } else if (cPtrs.size >= 2) {
                const [a, b] = Array.from(cPtrs.values());
                const d = Math.hypot(a.x - b.x, a.y - b.y);
                if (cPinch > 10 && d > 10) {
                    state.camZoom = Math.max(1.0, Math.min(5.0, state.camZoom * (d / cPinch)));
                    setCameraLens(state.camMode || 1);
                }
                cPinch = d;
            }
        });
        camView.addEventListener("pointerup", (e) => { cPtrs.delete(e.pointerId); if (cPtrs.size < 2) cPinch = 0; });
        camView.addEventListener("pointercancel", (e) => { cPtrs.delete(e.pointerId); if (cPtrs.size < 2) cPinch = 0; });

        // Pause YT / restore camera when phone hidden or backgrounded
        document.addEventListener("visibilitychange", () => { if (document.hidden) closeAllSheets(); });

        // Wrap existing server packet listener
        const prevPkt = window.XyronOnServerPacket;
        window.XyronOnServerPacket = function (raw) {
            if (prevPkt) { try { prevPkt(raw); } catch (_) {} }
            let pkt = raw;
            if (typeof raw === "string") { try { pkt = JSON.parse(raw); } catch (_) { return; } }
            if (!pkt || typeof pkt !== "object") return;
            const d = pkt.data || {};
            if (pkt.eventId === EV.DATA_SYNC) {
                state.dataKb = Number(d.dataKb ?? state.dataKb);
                state.maxKb = Math.max(1, Number(d.maxKb ?? state.maxKb));
                state.wifi = !!d.wifi;
                state.wifiToggle = !!d.wifiToggle;
                state.usedToday = Number(d.usedToday || 0);
                if (d.usage) state.usage = Object.assign(state.usage, d.usage);
                const pct = state.dataKb / state.maxKb;
                if (!state.wifi && state.dataKb <= 0 && !state.warned0) {
                    state.warned0 = true; toast("Kuota habis! Video/Telepon dihentikan."); stopAllMeteredMedia();
                } else if (!state.wifi && pct <= 0.10 && state.dataKb > 0 && !state.warned10) {
                    state.warned10 = true; toast("Sisa kuota tinggal di bawah 10%!");
                } else if (pct > 0.12) { state.warned10 = false; state.warned0 = false; }
                updateStatusBar();
            } else if (pkt.eventId === EV.DATA_DENIED) {
                toast("Kuota habis! Beli paket data di Tech Zone.");
                stopAllMeteredMedia();
                openSheet("xy-offline-sheet");
            } else if (pkt.eventId === EV.FACTION_SYNC) {
                state.faction = d;
                const fl = document.getElementById("xy-fac-label");
                if (fl) fl.textContent = `${d.factionName || "Warga"}${d.duty ? " (ON-DUTY)" : ""}`;
            } else if (pkt.eventId === EV.CALL_ACTION && d.action === "ended") {
                endCall();
                toast(d.reason === "kuota_habis" ? "Panggilan terputus: kuota habis." : "Panggilan berakhir.");
            }
        };

        const prevCamCb = window.XyronOnCameraCapture;
        window.XyronOnCameraCapture = function (dataUrl, savedPath, metaJson) {
            if (prevCamCb && !metaJson) { try { prevCamCb(dataUrl); } catch (_) {} }
            if (!dataUrl) { toast("Gagal mengambil foto dari layar game."); return; }
            bakeFilterAndSave(dataUrl, state.camFilter, () => toast("Foto asli tersimpan ke Galeri!"));
        };

        updateStatusBar();
    }

    if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", buildUi);
    else buildUi();
})();

/* === Xyron RP Phone Extensions: WIB Clock, Push, Weather, Groups, Emergency, Accessibility === */
(() => {
  const EV_PHONE_SYNC = 3;
  const EV_PUSH_NOTIFY = 39;
  const EV_WORLD_SYNC = 40;
  const EV_GROUP_CHAT = 41;

  const ext = {
    wibOffsetSec: 0,
    hasWibSync: false,
    weather: "Cerah",
    nextWeather: "Berawan",
    zoneType: "normal",
    zoneName: "Los Santos",
    groupMessages: [],
    hudSize: localStorage.getItem("xy_hud_size") || "normal",
    lang: localStorage.getItem("xy_lang") || "id",
    lowPerf: localStorage.getItem("xy_low_perf") === "1"
  };

  function bridge() { return window.samp || window.Android || window.XyronBridge || null; }
  function sendEv(evId, obj) {
    try {
      const b = bridge();
      if (b && typeof b.sendCustomPacketJson === "function") b.sendCustomPacketJson(evId, JSON.stringify(obj));
    } catch (_) {}
  }

  function applyPerfMode() {
    document.body.classList.toggle("xy-low-perf", ext.lowPerf);
    if (ext.lowPerf) {
      let st = document.getElementById("xy-low-perf-style");
      if (!st) {
        st = document.createElement("style");
        st.id = "xy-low-perf-style";
        st.textContent = "*,*::before,*::after{backdrop-filter:none!important;-webkit-backdrop-filter:none!important;transition:none!important;animation:none!important;}";
        document.head.appendChild(st);
      }
    } else {
      const st = document.getElementById("xy-low-perf-style");
      if (st) st.remove();
    }
  }

  // Real-time WIB clock derived ONCE from serverTs offset (no per-second polling!)
  function getWibClockStr() {
    const nowSec = Math.floor(Date.now() / 1000);
    const wibTs = ext.hasWibSync ? (nowSec + ext.wibOffsetSec) : (nowSec + 7 * 3600);
    const h = Math.floor(wibTs / 3600) % 24;
    const m = Math.floor(wibTs / 60) % 60;
    return `${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")} WIB`;
  }

  const style = document.createElement("style");
  style.textContent = `
    #xy-push-toast {
      position: fixed; top: 14px; left: 50%; transform: translateX(-50%);
      z-index: 99999; min-width: 240px; max-width: 90vw;
      background: rgba(15,23,42,0.95); border: 1px solid rgba(56,189,248,0.45);
      color: #f8fafc; border-radius: 14px; padding: 10px 14px;
      box-shadow: 0 12px 30px rgba(0,0,0,0.45); display: none;
      font-family: -apple-system, BlinkMacSystemFont, sans-serif;
    }
    #xy-push-toast .pt-title { font-size: 11px; font-weight: 800; color: #38bdf8; }
    #xy-push-toast .pt-body { font-size: 12px; color: #e2e8f0; margin-top: 2px; }
    #xy-ext-badge {
      position: fixed; top: 10px; right: 12px; z-index: 9990;
      background: rgba(2,6,23,0.72); border: 1px solid rgba(148,163,184,0.28);
      color: #e2e8f0; font-size: 10.5px; font-weight: 700; padding: 4px 10px;
      border-radius: 999px; display: flex; gap: 8px; align-items: center;
      font-family: -apple-system, BlinkMacSystemFont, sans-serif;
      cursor: pointer;
    }
    #xy-ext-sheet {
      position: fixed; inset: 0; z-index: 99980; background: rgba(2,6,23,0.75);
      display: none; align-items: center; justify-content: center;
      font-family: -apple-system, BlinkMacSystemFont, sans-serif;
    }
    #xy-ext-card {
      width: min(420px, 92vw); max-height: 86vh; overflow-y: auto;
      background: #0f172a; border: 1px solid rgba(148,163,184,0.28);
      border-radius: 18px; padding: 16px; color: #f8fafc;
    }
    .xy-ext-row { display: flex; gap: 8px; flex-wrap: wrap; margin: 8px 0; }
    .xy-ext-btn {
      flex: 1; min-width: 96px; padding: 8px 10px; border-radius: 10px;
      border: 1px solid rgba(148,163,184,0.25); background: #1e293b;
      color: #f8fafc; font-size: 11.5px; font-weight: 700; cursor: pointer;
    }
    .xy-ext-btn.active { background: #0284c7; border-color: #38bdf8; }
    .xy-grp-box { background: #020617; border-radius: 10px; padding: 8px; max-height: 150px; overflow-y: auto; margin: 8px 0; font-size: 11.5px; }
    .xy-grp-msg { padding: 4px 0; border-bottom: 1px solid rgba(148,163,184,0.12); }
  `;
  document.head.appendChild(style);

  const toast = document.createElement("div");
  toast.id = "xy-push-toast";
  toast.innerHTML = `<div class="pt-title" id="xyPtTitle"></div><div class="pt-body" id="xyPtBody"></div>`;
  document.body.appendChild(toast);

  const badge = document.createElement("div");
  badge.id = "xy-ext-badge";
  badge.innerHTML = `<span id="xyWibClock">00:00 WIB</span><span>•</span><span id="xyWeatherChip">Cerah</span>`;
  document.body.appendChild(badge);

  const sheet = document.createElement("div");
  sheet.id = "xy-ext-sheet";
  sheet.innerHTML = `
    <div id="xy-ext-card">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px">
        <strong style="font-size:14px">Layanan Cepat, Grup & Aksesibilitas</strong>
        <button id="xyExtClose" style="background:#334155;color:#fff;border:none;border-radius:8px;padding:4px 10px;cursor:pointer">Tutup</button>
      </div>
      <div style="font-size:11px;color:#94a3b8">Cuaca: <b id="xyExWeather">Cerah</b> → <span id="xyExNext">Berawan</span> | Zona: <b id="xyExZone">Normal</b></div>
      <div style="font-size:11.5px;font-weight:700;margin-top:10px;color:#38bdf8">Kontak Darurat</div>
      <div class="xy-ext-row">
        <button class="xy-ext-btn" data-cmd="/polisi Butuh bantuan">🚓 Polisi 110</button>
        <button class="xy-ext-btn" data-cmd="/ems">🚑 EMS 119</button>
        <button class="xy-ext-btn" data-cmd="/bengkel">🔧 Bengkel 120</button>
      </div>
      <div style="font-size:11.5px;font-weight:700;margin-top:10px;color:#22c55e">Grup WA Faksi / Keluarga</div>
      <div class="xy-grp-box" id="xyGrpBox">Belum ada pesan grup.</div>
      <div class="xy-ext-row">
        <input id="xyGrpInput" placeholder="Ketik pesan grup..." style="flex:1;background:#020617;border:1px solid #334155;color:#fff;border-radius:9px;padding:7px 10px;font-size:12px" />
        <button class="xy-ext-btn" id="xyGrpSend" style="flex:0 0 auto;background:#16a34a">Kirim</button>
        <button class="xy-ext-btn" id="xyGrpVoice" style="flex:0 0 auto;background:#0284c7">🎤 5d</button>
      </div>
      <div style="font-size:11.5px;font-weight:700;margin-top:10px;color:#facc15">Pengaturan & Aksesibilitas</div>
      <div class="xy-ext-row">
        <button class="xy-ext-btn" data-hud="small">HUD Kecil</button>
        <button class="xy-ext-btn" data-hud="normal">HUD Normal</button>
        <button class="xy-ext-btn" data-hud="large">HUD Besar</button>
      </div>
      <div class="xy-ext-row">
        <button class="xy-ext-btn" id="xyLangToggle">Bahasa: ID</button>
        <button class="xy-ext-btn" id="xyPerfToggle">Mode Hemat: OFF</button>
      </div>
    </div>`;
  document.body.appendChild(sheet);

  let toastTimer = null;
  function showPush(title, body) {
    document.getElementById("xyPtTitle").textContent = title || "Notifikasi";
    document.getElementById("xyPtBody").textContent = body || "";
    toast.style.display = "block";
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { toast.style.display = "none"; }, 4200);
  }

  function renderGrp() {
    const box = document.getElementById("xyGrpBox");
    if (!ext.groupMessages.length) { box.textContent = "Belum ada pesan grup."; return; }
    box.innerHTML = ext.groupMessages.map(m =>
      `<div class="xy-grp-msg"><b style="color:#38bdf8">${m.sender}</b>: ${m.voice ? "🎤 " : ""}${m.text}</div>`
    ).join("");
  }

  function refreshSettingsUi() {
    sheet.querySelectorAll("[data-hud]").forEach(b => b.classList.toggle("active", b.dataset.hud === ext.hudSize));
    document.getElementById("xyLangToggle").textContent = `Bahasa: ${ext.lang.toUpperCase()}`;
    document.getElementById("xyPerfToggle").textContent = `Mode Hemat: ${ext.lowPerf ? "ON" : "OFF"}`;
    document.getElementById("xyPerfToggle").classList.toggle("active", ext.lowPerf);
    applyPerfMode();
  }

  badge.onclick = () => {
    sheet.style.display = "flex";
    sendEv(EV_GROUP_CHAT, { action: "list" });
    refreshSettingsUi();
  };
  document.getElementById("xyExtClose").onclick = () => { sheet.style.display = "none"; };
  sheet.querySelectorAll("[data-cmd]").forEach(b => {
    b.onclick = () => {
      try {
        const br = bridge();
        if (br && typeof br.sendCommand === "function") br.sendCommand(b.dataset.cmd);
      } catch (_) {}
      showPush("Panggilan Terkirim", b.dataset.cmd);
    };
  });
  document.getElementById("xyGrpSend").onclick = () => {
    const inp = document.getElementById("xyGrpInput");
    const txt = inp.value.trim();
    if (!txt) return;
    sendEv(EV_GROUP_CHAT, { action: "send", text: txt, voice: 0 });
    inp.value = "";
  };
  document.getElementById("xyGrpVoice").onclick = () => {
    sendEv(EV_GROUP_CHAT, { action: "send", voice: 1, sec: 5, text: "" });
    showPush("Pesan Suara", "Mengirim voice note grup (5 detik, berkuota).");
  };
  sheet.querySelectorAll("[data-hud]").forEach(b => {
    b.onclick = () => {
      ext.hudSize = b.dataset.hud;
      localStorage.setItem("xy_hud_size", ext.hudSize);
      refreshSettingsUi();
    };
  });
  document.getElementById("xyLangToggle").onclick = () => {
    ext.lang = ext.lang === "id" ? "en" : "id";
    localStorage.setItem("xy_lang", ext.lang);
    refreshSettingsUi();
  };
  document.getElementById("xyPerfToggle").onclick = () => {
    ext.lowPerf = !ext.lowPerf;
    localStorage.setItem("xy_low_perf", ext.lowPerf ? "1" : "0");
    refreshSettingsUi();
  };

  setInterval(() => {
    document.getElementById("xyWibClock").textContent = getWibClockStr();
  }, 1000);

  // Hook existing packet listener safely
  const prevHandler = window.XyronOnServerPacket;
  window.XyronOnServerPacket = function(raw) {
    if (typeof prevHandler === "function") prevHandler(raw);
    try {
      const p = typeof raw === "string" ? JSON.parse(raw) : raw;
      if (!p || !p.data) return;
      if (p.eventId === EV_PHONE_SYNC && typeof p.data.serverTs === "number") {
        ext.wibOffsetSec = p.data.serverTs - Math.floor(Date.now() / 1000);
        ext.hasWibSync = true;
      } else if (p.eventId === EV_PUSH_NOTIFY) {
        showPush(p.data.title, p.data.body);
      } else if (p.eventId === EV_WORLD_SYNC) {
        ext.weather = p.data.weather || ext.weather;
        ext.nextWeather = p.data.nextWeather || ext.nextWeather;
        ext.zoneType = p.data.zoneType || "normal";
        ext.zoneName = p.data.zoneName || "Los Santos";
        if (typeof p.data.wibTs === "number") {
          ext.wibOffsetSec = p.data.wibTs - Math.floor(Date.now() / 1000);
          ext.hasWibSync = true;
        }
        document.getElementById("xyWeatherChip").textContent = ext.weather;
        document.getElementById("xyExWeather").textContent = ext.weather;
        document.getElementById("xyExNext").textContent = ext.nextWeather;
        document.getElementById("xyExZone").textContent =
          ext.zoneType === "safe" ? `SAFE (${ext.zoneName})` :
          ext.zoneType === "red" ? `RED (${ext.zoneName})` : ext.zoneName;
      } else if (p.eventId === EV_GROUP_CHAT) {
        if (Array.isArray(p.data.messages)) {
          ext.groupMessages = p.data.messages;
          renderGrp();
        } else if (p.data.new) {
          ext.groupMessages.unshift(p.data.new);
          if (ext.groupMessages.length > 20) ext.groupMessages.length = 20;
          renderGrp();
        }
      }
    } catch (_) {}
  };

  applyPerfMode();
})();
