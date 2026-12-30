/* Xyron Shared Map & GPS Engine (Full Map + Phone GPS)
 * - Pointer Events: 2-finger pinch zoom around exact finger midpoint, 1-finger pan with light inertia, double-tap zoom
 * - HiDPI canvas + requestAnimationFrame rendering, touch-action: none (no gesture leak)
 * - Single POI source: shared/poi/poi_manifest.json with lazy image cache & fallback vector icons
 * - Clustering when zoomed out so 40+ markers stay smooth at 60 fps
 * - Collapsible right-side category legend + compact bottom card carousel (1-3 cards + arrows + swipe)
 */
(function (global) {
    "use strict";

    const DEFAULT_CATEGORIES = [
        { id: "player",   label: "Player",        color: "#22c55e", icon: "player" },
        { id: "hospital", label: "Rumah Sakit",   color: "#ef4444", icon: "hospital" },
        { id: "shop",     label: "Toko 24/7",     color: "#10b981", icon: "shop" },
        { id: "elec",     "label": "Tech Zone",   color: "#38bdf8", icon: "elec" },
        { id: "bank",     label: "Bank & ATM",    color: "#f59e0b", icon: "bank" },
        { id: "police",   label: "Polisi (SAPD)", color: "#3b82f6", icon: "police" },
        { id: "gov",      label: "Balai Kota",    color: "#a855f7", icon: "gov" },
        { id: "gojek",    label: "Gojek / Grab",  color: "#16a34a", icon: "gojek" },
        { id: "pedagang", label: "Pedagang",      color: "#f97316", icon: "food" },
        { id: "airport",  label: "Bandara",       color: "#06b6d4", icon: "airport" },
        { id: "landmark", label: "Landmark",      color: "#ec4899", icon: "pin" }
    ];

    const FALLBACK_PLACES = [
        { id: "hosp_as",    nama: "RS All Saints",        kategori: "hospital", x: 1178.9,  y: -1323.5, icon: "hospital", photo: "" },
        { id: "hosp_jeff",  nama: "RS Jefferson",         kategori: "hospital", x: 2034.0,  y: -1403.5, icon: "hospital", photo: "" },
        { id: "hosp_sf",    nama: "RS San Fierro",        kategori: "hospital", x: -2655.1, y: 639.0,   icon: "hospital", photo: "" },
        { id: "hosp_lv",    nama: "RS Las Venturas",      kategori: "hospital", x: 1607.4,  y: 1817.6,  icon: "hospital", photo: "" },
        { id: "shop_idle",  nama: "24/7 Idlewood",        kategori: "shop",     x: 1929.5,  y: -1776.2, icon: "shop",     photo: "" },
        { id: "shop_vw",    nama: "24/7 Vinewood",        kategori: "shop",     x: 1315.4,  y: -898.6,  icon: "shop",     photo: "" },
        { id: "shop_mul",   nama: "24/7 Mulholland",      kategori: "shop",     x: 1352.3,  y: -1759.2, icon: "shop",     photo: "" },
        { id: "shop_com",   nama: "24/7 Commerce",        kategori: "shop",     x: 1000.3,  y: -919.9,  icon: "shop",     photo: "" },
        { id: "shop_mar",   nama: "24/7 Marina",          kategori: "shop",     x: 811.4,   y: -1616.0, icon: "shop",     photo: "" },
        { id: "shop_eb",    nama: "24/7 East Beach",      kategori: "shop",     x: 2884.9,  y: -1521.1, icon: "shop",     photo: "" },
        { id: "shop_bb",    nama: "24/7 Blueberry",       kategori: "shop",     x: 254.9,   y: -55.0,   icon: "shop",     photo: "" },
        { id: "shop_pal",   nama: "24/7 Palomino",        kategori: "shop",     x: 2244.4,  y: -5.0,    icon: "shop",     photo: "" },
        { id: "shop_dil",   nama: "24/7 Dillimore",       kategori: "shop",     x: 662.2,   y: -573.3,  icon: "shop",     photo: "" },
        { id: "shop_ap",    nama: "24/7 Angel Pine",      kategori: "shop",     x: -2162.8, y: -2385.6, icon: "shop",     photo: "" },
        { id: "shop_sfj",   nama: "24/7 SF Juniper",      kategori: "shop",     x: -2442.7, y: 754.8,   icon: "shop",     photo: "" },
        { id: "shop_sfg",   nama: "24/7 SF Garcia",       kategori: "shop",     x: -2225.4, y: -80.2,   icon: "shop",     photo: "" },
        { id: "shop_lvs",   nama: "24/7 LV Strip",        kategori: "shop",     x: 2194.6,  y: 1991.0,  icon: "shop",     photo: "" },
        { id: "shop_lvc",   nama: "24/7 LV Creek",        kategori: "shop",     x: 2884.8,  y: 2453.2,  icon: "shop",     photo: "" },
        { id: "elec_ls",    nama: "Tech Zone LS",         kategori: "elec",     x: 1466.2,  y: -1742.5, icon: "elec",     photo: "" },
        { id: "elec_mkt",   nama: "Tech Zone Market",     kategori: "elec",     x: 1124.2,  y: -1489.0, icon: "elec",     photo: "" },
        { id: "elec_east",  nama: "Tech Zone East LS",    kategori: "elec",     x: 2407.1,  y: -1386.4, icon: "elec",     photo: "" },
        { id: "elec_sf",    nama: "Tech Zone SF",         kategori: "elec",     x: -1980.8, y: 138.0,   icon: "elec",     photo: "" },
        { id: "elec_lv",    nama: "Tech Zone LV",         kategori: "elec",     x: 2104.5,  y: 2257.6,  icon: "elec",     photo: "" },
        { id: "bank_ls",    nama: "Bank Los Santos",      kategori: "bank",     x: 1456.6,  y: -1010.8, icon: "bank",     photo: "" },
        { id: "bank_lsia",  nama: "ATM Bandara LSIA",     kategori: "bank",     x: 1638.0,  y: -2238.5, icon: "bank",     photo: "" },
        { id: "pol_lspd",   nama: "Markas Polisi (SAPD)", kategori: "police",   x: 1554.9,  y: -1675.6, icon: "police",   photo: "" },
        { id: "gov_ls",     nama: "Balai Kota LS",        kategori: "gov",      x: 1481.0,  y: -1772.3, icon: "gov",      photo: "" },
        { id: "gov_sf",     nama: "Balai Kota SF",        kategori: "gov",      x: -2765.6, y: 375.5,   icon: "gov",      photo: "" },
        { id: "goj_base",   nama: "Basecamp Gojek/Grab",  kategori: "gojek",    x: 1778.1,  y: -1701.2, icon: "gojek",    photo: "" },
        { id: "ped_ls",     nama: "Lounge Pedagang LS",   kategori: "pedagang", x: 2000.3,  y: -1445.0, icon: "food",     photo: "" },
        { id: "air_ls",     nama: "Bandara Los Santos",   kategori: "airport",  x: 1642.6,  y: -2241.2, icon: "airport",  photo: "" },
        { id: "air_sf",     nama: "Bandara San Fierro",   kategori: "airport",  x: -1421.7, y: -290.9,  icon: "airport",  photo: "" },
        { id: "lm_grove",   nama: "Grove Street",         kategori: "landmark", x: 2495.3,  y: -1687.4, icon: "pin",      photo: "" },
        { id: "lm_lv",      nama: "Kasino Caligula (LV)", kategori: "landmark", x: 2194.2,  y: 1677.1,  icon: "pin",      photo: "" },
        { id: "lm_chiliad", nama: "Mount Chiliad",        kategori: "landmark", x: -2315.9, y: -1635.7, icon: "pin",      photo: "" }
    ];

    const ICON_SVGS = {
        player:   '<path fill="currentColor" d="M12 3l7 17-7-3.5L5 20z"/>',
        hospital: '<path fill="currentColor" d="M10 3h4v7h7v4h-7v7h-4v-7H3v-4h7z"/>',
        shop:     '<path fill="currentColor" d="M4 4h16l-1 6H5L4 4zm1 8h14v8H5v-8zm4 2v4h6v-4H9z"/>',
        elec:     '<path fill="currentColor" d="M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zm5 16a1.3 1.3 0 1 0 0 2.6 1.3 1.3 0 0 0 0-2.6zM8 5v11h8V5H8z"/>',
        bank:     '<path fill="currentColor" d="M12 3L2 8v2h20V8L12 3zM4 12v6H2v2h20v-2h-2v-6h-3v6h-3v-6h-4v6H7v-6H4z"/>',
        police:   '<path fill="currentColor" d="M12 2l7 3v6c0 5-3.4 9.7-7 11-3.6-1.3-7-6-7-11V5l7-3zm0 5l-1.5 3.1-3.4.5 2.4 2.4-.6 3.4 3.1-1.6 3.1 1.6-.6-3.4 2.4-2.4-3.4-.5L12 7z"/>',
        gov:      '<path fill="currentColor" d="M12 2L3 7v2h18V7l-9-5zM5 11v7H3v2h18v-2h-2v-7h-2v7h-3v-7h-4v7H7v-7H5z"/>',
        gojek:    '<path fill="currentColor" d="M12 3a9 9 0 1 0 6.36 15.36l-2.12-2.12A6 6 0 1 1 18 12h-5v3h8V12A9 9 0 0 0 12 3z"/>',
        food:     '<path fill="currentColor" d="M7 2v9H5V2H3v9a3 3 0 0 0 2 2.83V22h2v-8.17A3 3 0 0 0 9 11V2H7zm9 0c-1.7 0-3 1.8-3 4v7h2v9h2V2h-1z"/>',
        airport:  '<path fill="currentColor" d="M21 16v-2l-8-5V3.5a1.5 1.5 0 0 0-3 0V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5l8 2.5z"/>',
        pin:      '<path fill="currentColor" d="M12 2a7 7 0 0 0-7 7c0 5.25 7 13 7 13s7-7.75 7-13a7 7 0 0 0-7-7zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5z"/>'
    };

    const ICON_CHAR = {
        player: "▲", hospital: "+", shop: "S", elec: "E", bank: "$",
        police: "★", gov: "G", gojek: "O", food: "F", airport: "✈", pin: "●"
    };

    function worldToNorm(wx, wy) {
        return {
            nx: Math.min(1, Math.max(0, (wx + 3000) / 6000)),
            ny: Math.min(1, Math.max(0, (3000 - wy) / 6000))
        };
    }

    function distMeters(x1, y1, x2, y2) {
        return Math.round(Math.hypot(x1 - x2, y1 - y2));
    }

    function formatDist(m) {
        return m >= 1000 ? `${(m / 1000).toFixed(1)} km` : `${m} m`;
    }

    function estimateEta(m) {
        const mins = Math.max(1, Math.round(m / 550)); // ~33 km/h kota RP
        return `${mins} mnt`;
    }

    function svgIcon(name, size) {
        const s = size || 18;
        return `<svg viewBox="0 0 24 24" width="${s}" height="${s}" aria-hidden="true">${ICON_SVGS[name] || ICON_SVGS.pin}</svg>`;
    }

    const stylesInjected = { done: false };
    function injectStyles() {
        if (stylesInjected.done) return;
        stylesInjected.done = true;
        const st = document.createElement("style");
        st.textContent = `
.xmap-root{position:relative;width:100%;height:100%;overflow:hidden;background:#0a111a;font-family:Inter,Roboto,system-ui,sans-serif;color:#f8fafc;touch-action:none;user-select:none;-webkit-user-select:none}
.xmap-canvas{position:absolute;inset:0;width:100%;height:100%;display:block;touch-action:none}
.xmap-topbar{position:absolute;top:8px;left:8px;right:8px;display:flex;gap:6px;align-items:center;pointer-events:none;z-index:5}
.xmap-search{pointer-events:auto;flex:1;max-width:240px;height:44px;border-radius:12px;border:1px solid rgba(255,255,255,.22);background:rgba(10,16,26,.86);color:#fff;padding:0 12px;font-size:13px;outline:none;backdrop-filter:blur(8px)}
.xmap-ctrl-col{position:absolute;left:10px;bottom:118px;display:flex;flex-direction:column;gap:8px;z-index:6}
.xmap-root.xmap-compact .xmap-ctrl-col{bottom:124px;left:8px}
.xmap-btn{width:44px;height:44px;border-radius:12px;border:1px solid rgba(255,255,255,.24);background:rgba(12,18,28,.9);color:#fff;font-size:19px;font-weight:800;display:flex;align-items:center;justify-content:center;cursor:pointer;box-shadow:0 4px 12px rgba(0,0,0,.45)}
.xmap-btn:active{transform:scale(.94);background:#2563eb}
.xmap-legend{position:absolute;top:60px;right:8px;max-height:calc(100% - 178px);width:154px;overflow-y:auto;background:rgba(8,12,18,.88);border:1px solid rgba(255,255,255,.16);border-radius:12px;padding:6px;z-index:6;backdrop-filter:blur(8px);transition:width .18s ease}
.xmap-legend.collapsed{width:48px;padding:4px}
.xmap-legend-toggle{width:100%;min-height:36px;border:none;border-radius:8px;background:rgba(255,255,255,.1);color:#e2e8f0;font-size:12px;font-weight:700;cursor:pointer;margin-bottom:4px;display:flex;align-items:center;justify-content:center;gap:6px}
.xmap-cat-row{width:100%;min-height:36px;border:1px solid transparent;border-radius:8px;background:transparent;color:#e2e8f0;display:flex;align-items:center;justify-content:space-between;gap:6px;padding:4px 8px;font-size:12px;font-weight:600;cursor:pointer;text-align:left}
.xmap-cat-row.active{background:rgba(56,189,248,.22);border-color:rgba(56,189,248,.75);color:#fff}
.xmap-cat-row .xmap-cat-dot{width:24px;height:24px;border-radius:7px;display:flex;align-items:center;justify-content:center;color:#fff;flex-shrink:0}
.xmap-cat-row .xmap-cat-lbl{flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.xmap-legend.collapsed .xmap-cat-lbl,.xmap-legend.collapsed .xmap-cat-cnt{display:none}
.xmap-legend.collapsed .xmap-cat-row{justify-content:center;padding:4px}
.xmap-carousel{position:absolute;left:8px;right:8px;bottom:8px;display:flex;align-items:center;gap:6px;z-index:7}
.xmap-cards{flex:1;display:grid;grid-auto-flow:column;gap:8px;overflow:hidden}
.xmap-card{min-height:92px;border-radius:14px;background:rgba(10,16,26,.94);border:1px solid rgba(255,255,255,.18);padding:8px;display:flex;gap:10px;align-items:center;box-shadow:0 8px 20px rgba(0,0,0,.5)}
.xmap-card.selected{border-color:#38bdf8;box-shadow:0 0 0 2px rgba(56,189,248,.4)}
.xmap-card-thumb{width:54px;height:54px;border-radius:11px;display:flex;align-items:center;justify-content:center;color:#fff;flex-shrink:0;overflow:hidden;background:#1e293b}
.xmap-card-thumb img{width:100%;height:100%;object-fit:cover}
.xmap-card-body{flex:1;min-width:0}
.xmap-card-title{font-size:13.5px;font-weight:800;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;color:#fff}
.xmap-card-meta{font-size:12px;color:#94a3b8;margin-top:2px}
.xmap-gps-btn{min-height:44px;padding:0 12px;border:none;border-radius:11px;background:#22c55e;color:#052e16;font-size:13px;font-weight:800;cursor:pointer;white-space:nowrap}
.xmap-gps-btn.cancel{background:#ef4444;color:#fff}
.xmap-arrow{width:44px;height:68px;border-radius:12px;border:1px solid rgba(255,255,255,.22);background:rgba(12,18,28,.9);color:#fff;font-size:22px;font-weight:800;cursor:pointer;flex-shrink:0}
.xmap-arrow:disabled{opacity:.35}
.xmap-badge-active{position:absolute;top:58px;left:10px;background:rgba(22,163,74,.92);color:#fff;padding:6px 12px;border-radius:99px;font-size:12px;font-weight:700;z-index:6;display:none}
.xmap-badge-active.show{display:block}
`;
        document.head.appendChild(st);
    }

    function createXyronMap(container, opts) {
        injectStyles();
        const options = Object.assign({
            mapImage: "../shared/map_gta5.jpg",
            manifestUrl: "../shared/poi/poi_manifest.json",
            compact: false,
            playerPos: { x: 1642.6, y: -2241.2 },
            activeGps: null,
            initialCategory: "elec",
            onSetGps: null,
            onCancelGps: null,
            onSearch: null,
            onClose: null
        }, opts || {});

        container.innerHTML = "";
        const root = document.createElement("div");
        root.className = "xmap-root" + (options.compact ? " xmap-compact" : "");
        root.innerHTML = `
            <canvas class="xmap-canvas"></canvas>
            <div class="xmap-topbar">
                <input class="xmap-search" type="search" placeholder="Cari lokasi...">
                ${options.onClose ? `<button class="xmap-btn" data-act="close" type="button" aria-label="Tutup">✕</button>` : ""}
            </div>
            <div class="xmap-badge-active"></div>
            <div class="xmap-ctrl-col">
                <button class="xmap-btn" data-act="zin" type="button" aria-label="Perbesar">+</button>
                <button class="xmap-btn" data-act="zout" type="button" aria-label="Perkecil">−</button>
                <button class="xmap-btn" data-act="center" type="button" aria-label="Lokasi Saya">⌖</button>
            </div>
            <aside class="xmap-legend${options.compact ? " collapsed" : ""}">
                <button class="xmap-legend-toggle" type="button">${options.compact ? "☰" : "Kategori ▸"}</button>
                <div class="xmap-legend-list"></div>
            </aside>
            <div class="xmap-carousel">
                <button class="xmap-arrow" data-act="prev" type="button" aria-label="Sebelumnya">‹</button>
                <div class="xmap-cards"></div>
                <button class="xmap-arrow" data-act="next" type="button" aria-label="Berikutnya">›</button>
            </div>
        `;
        container.appendChild(root);

        const canvas = root.querySelector(".xmap-canvas");
        const ctx = canvas.getContext("2d");
        const searchEl = root.querySelector(".xmap-search");
        const badgeEl = root.querySelector(".xmap-badge-active");
        const legendEl = root.querySelector(".xmap-legend");
        const legendToggle = root.querySelector(".xmap-legend-toggle");
        const legendList = root.querySelector(".xmap-legend-list");
        const cardsEl = root.querySelector(".xmap-cards");
        const prevBtn = root.querySelector('[data-act="prev"]');
        const nextBtn = root.querySelector('[data-act="next"]');

        let categories = DEFAULT_CATEGORIES.slice();
        let places = FALLBACK_PLACES.slice();
        let selectedCat = options.initialCategory || "elec";
        let selectedPlaceId = null;
        let cardOffset = 0;
        let query = "";
        let activeGps = options.activeGps ? Object.assign({}, options.activeGps) : null;
        let playerPos = Object.assign({}, options.playerPos);

        const photoCache = new Map();
        const mapImg = new Image();
        let mapReady = false;
        mapImg.onload = () => { mapReady = true; requestDraw(); };
        mapImg.src = options.mapImage;

        // Camera state in normalized map coords [0..1]
        const pNorm = worldToNorm(playerPos.x, playerPos.y);
        let camX = pNorm.nx;
        let camY = pNorm.ny;
        let zoom = options.compact ? 2.2 : 1.5;
        const MIN_ZOOM = 1.0;
        const MAX_ZOOM = 8.0;
        let velX = 0, velY = 0;
        let rafId = 0;
        let disposed = false;

        function clampCamera() {
            const w = root.clientWidth || 320;
            const h = root.clientHeight || 320;
            const base = Math.max(w, h);
            const mapPx = base * zoom;
            const halfW = Math.min(0.5, (w * 0.5) / mapPx);
            const halfH = Math.min(0.5, (h * 0.5) / mapPx);
            camX = Math.min(1 - halfW, Math.max(halfW, camX));
            camY = Math.min(1 - halfH, Math.max(halfH, camY));
        }

        function mapToScreen(nx, ny) {
            const w = root.clientWidth || 320;
            const h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            return {
                x: w * 0.5 + (nx - camX) * mapPx,
                y: h * 0.5 + (ny - camY) * mapPx
            };
        }

        function screenToNorm(sx, sy) {
            const w = root.clientWidth || 320;
            const h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            return {
                nx: camX + (sx - w * 0.5) / mapPx,
                ny: camY + (sy - h * 0.5) / mapPx
            };
        }

        function getCat(id) {
            return categories.find((c) => c.id === id) || categories[categories.length - 1];
        }

        function getFilteredPlaces() {
            const q = query.trim().toLowerCase();
            return places.filter((p) => {
                if (q) return p.nama.toLowerCase().includes(q) || p.kategori.toLowerCase().includes(q);
                return selectedCat === "all" || selectedCat === "player" || p.kategori === selectedCat;
            }).map((p) => Object.assign({}, p, {
                dist: distMeters(playerPos.x, playerPos.y, p.x, p.y)
            })).sort((a, b) => a.dist - b.dist);
        }

        function lazyPhoto(place) {
            if (!place.photo) return null;
            if (photoCache.has(place.photo)) return photoCache.get(place.photo);
            const im = new Image();
            im.onload = () => requestDraw();
            im.onerror = () => photoCache.set(place.photo, null);
            photoCache.set(place.photo, im);
            im.src = place.photo;
            return im;
        }

        function drawFrame() {
            rafId = 0;
            if (disposed) return;
            const w = root.clientWidth || 320;
            const h = root.clientHeight || 320;
            const dpr = Math.min(2.5, window.devicePixelRatio || 1);
            if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
                canvas.width = Math.round(w * dpr);
                canvas.height = Math.round(h * dpr);
            }
            ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
            ctx.fillStyle = "#0a111a";
            ctx.fillRect(0, 0, w, h);

            clampCamera();
            const mapPx = Math.max(w, h) * zoom;
            const drawX = w * 0.5 - camX * mapPx;
            const drawY = h * 0.5 - camY * mapPx;

            if (mapReady) {
                ctx.drawImage(mapImg, drawX, drawY, mapPx, mapPx);
            } else {
                ctx.fillStyle = "#162030";
                ctx.fillRect(drawX, drawY, mapPx, mapPx);
            }

            // Route line if active GPS
            const ps = mapToScreen(worldToNorm(playerPos.x, playerPos.y).nx, worldToNorm(playerPos.x, playerPos.y).ny);
            if (activeGps && (activeGps.x || activeGps.y)) {
                const gn = worldToNorm(activeGps.x, activeGps.y);
                const gs = mapToScreen(gn.nx, gn.ny);
                ctx.save();
                ctx.strokeStyle = "#facc15";
                ctx.lineWidth = 4;
                ctx.setLineDash([10, 6]);
                ctx.beginPath();
                ctx.moveTo(ps.x, ps.y);
                ctx.lineTo(gs.x, gs.y);
                ctx.stroke();
                ctx.restore();
            }

            // Clustering for smooth 60 fps with 40+ markers
            const list = getFilteredPlaces();
            const cell = zoom < 2.1 ? 36 : (zoom < 3.6 ? 24 : 0);
            const buckets = [];
            for (const p of list) {
                const n = worldToNorm(p.x, p.y);
                const s = mapToScreen(n.nx, n.ny);
                if (s.x < -40 || s.y < -40 || s.x > w + 40 || s.y > h + 40) continue;
                if (cell > 0 && p.id !== selectedPlaceId) {
                    const hit = buckets.find((b) => Math.hypot(b.x - s.x, b.y - s.y) < cell);
                    if (hit) { hit.items.push(p); continue; }
                }
                buckets.push({ x: s.x, y: s.y, items: [p] });
            }

            for (const b of buckets) {
                if (b.items.length > 1) {
                    ctx.beginPath();
                    ctx.arc(b.x, b.y, 16, 0, Math.PI * 2);
                    ctx.fillStyle = "rgba(15,23,42,.92)";
                    ctx.fill();
                    ctx.lineWidth = 2.5;
                    ctx.strokeStyle = "#38bdf8";
                    ctx.stroke();
                    ctx.fillStyle = "#fff";
                    ctx.font = "bold 12px Inter,sans-serif";
                    ctx.textAlign = "center";
                    ctx.textBaseline = "middle";
                    ctx.fillText(String(b.items.length), b.x, b.y);
                    continue;
                }
                const p = b.items[0];
                const cat = getCat(p.kategori);
                const isSel = p.id === selectedPlaceId;
                const r = isSel ? 20 : (zoom >= 3.0 ? 16 : 12);
                ctx.save();
                ctx.beginPath();
                ctx.arc(b.x, b.y, r, 0, Math.PI * 2);
                ctx.fillStyle = cat.color;
                ctx.fill();
                ctx.lineWidth = isSel ? 3 : 2;
                ctx.strokeStyle = isSel ? "#fff" : "#0f172a";
                ctx.stroke();

                const ph = lazyPhoto(p);
                if (ph && ph.complete && ph.naturalWidth > 0 && zoom >= 2.2) {
                    ctx.beginPath();
                    ctx.arc(b.x, b.y, r - 2.5, 0, Math.PI * 2);
                    ctx.clip();
                    ctx.drawImage(ph, b.x - r + 2.5, b.y - r + 2.5, (r - 2.5) * 2, (r - 2.5) * 2);
                } else {
                    ctx.fillStyle = "#fff";
                    ctx.font = `bold ${Math.round(r * 0.95)}px Inter,sans-serif`;
                    ctx.textAlign = "center";
                    ctx.textBaseline = "middle";
                    ctx.fillText(ICON_CHAR[cat.icon] || "●", b.x, b.y + 0.5);
                }
                ctx.restore();

                if (zoom >= 2.8 || isSel) {
                    ctx.font = "bold 11.5px Inter,sans-serif";
                    const tw = ctx.measureText(p.nama).width + 12;
                    ctx.fillStyle = "rgba(8,12,18,.88)";
                    ctx.fillRect(b.x - tw * 0.5, b.y + r + 4, tw, 18);
                    ctx.fillStyle = "#f8fafc";
                    ctx.textAlign = "center";
                    ctx.textBaseline = "middle";
                    ctx.fillText(p.nama, b.x, b.y + r + 13);
                }
            }

            // Player arrow
            ctx.save();
            ctx.translate(ps.x, ps.y);
            ctx.beginPath();
            ctx.moveTo(0, -11);
            ctx.lineTo(8, 8);
            ctx.lineTo(0, 4);
            ctx.lineTo(-8, 8);
            ctx.closePath();
            ctx.fillStyle = "#22c55e";
            ctx.fill();
            ctx.lineWidth = 2;
            ctx.strokeStyle = "#fff";
            ctx.stroke();
            ctx.restore();

            // Inertia glide
            if (Math.abs(velX) > 0.00008 || Math.abs(velY) > 0.00008) {
                camX += velX;
                camY += velY;
                velX *= 0.88;
                velY *= 0.88;
                requestDraw();
            }
        }

        function requestDraw() {
            if (!rafId && !disposed) rafId = requestAnimationFrame(drawFrame);
        }

        function renderLegend() {
            legendList.innerHTML = categories.map((c) => {
                const cnt = c.id === "player" ? 1 : places.filter((p) => p.kategori === c.id).length;
                const active = selectedCat === c.id;
                return `<button class="xmap-cat-row${active ? " active" : ""}" data-cat="${c.id}" type="button" title="${c.label}">
                    <span class="xmap-cat-dot" style="background:${c.color}">${svgIcon(c.icon, 14)}</span>
                    <span class="xmap-cat-lbl">${c.label}</span>
                    <span class="xmap-cat-cnt">${cnt}</span>
                </button>`;
            }).join("");
            legendList.querySelectorAll("[data-cat]").forEach((btn) => {
                btn.addEventListener("click", () => {
                    selectedCat = btn.dataset.cat;
                    cardOffset = 0;
                    const list = getFilteredPlaces();
                    if (selectedCat === "player") {
                        const pn = worldToNorm(playerPos.x, playerPos.y);
                        camX = pn.nx; camY = pn.ny; zoom = Math.max(zoom, 2.8);
                    } else if (list.length > 0) {
                        const n = worldToNorm(list[0].x, list[0].y);
                        camX = n.nx; camY = n.ny; selectedPlaceId = list[0].id;
                        zoom = Math.max(zoom, 2.0);
                    }
                    renderLegend();
                    renderCards();
                    requestDraw();
                });
            });
        }

        function visibleCardCount() {
            const w = root.clientWidth || 320;
            if (options.compact || w < 480) return 1;
            if (w < 780) return 2;
            return 3;
        }

        function renderCards() {
            const list = getFilteredPlaces();
            const perPage = visibleCardCount();
            if (cardOffset > Math.max(0, list.length - perPage)) cardOffset = Math.max(0, list.length - perPage);
            const slice = list.slice(cardOffset, cardOffset + perPage);
            cardsEl.style.gridTemplateColumns = `repeat(${Math.max(1, slice.length)}, minmax(0, 1fr))`;

            if (activeGps && activeGps.label) {
                badgeEl.textContent = `GPS: ${activeGps.label} (${formatDist(distMeters(playerPos.x, playerPos.y, activeGps.x, activeGps.y))})`;
                badgeEl.classList.add("show");
            } else {
                badgeEl.classList.remove("show");
            }

            if (slice.length === 0) {
                cardsEl.innerHTML = `<div class="xmap-card"><div class="xmap-card-body"><div class="xmap-card-title">Tidak ada lokasi ditemukan</div></div></div>`;
            } else {
                cardsEl.innerHTML = slice.map((p) => {
                    const cat = getCat(p.kategori);
                    const isActive = activeGps && activeGps.label === p.nama;
                    const thumb = p.photo ? `<img src="${p.photo}" alt="${p.nama}" loading="lazy" onerror="this.remove()">` : svgIcon(cat.icon, 24);
                    return `<div class="xmap-card${selectedPlaceId === p.id ? " selected" : ""}" data-pid="${p.id}">
                        <div class="xmap-card-thumb" style="background:${cat.color}">${thumb}</div>
                        <div class="xmap-card-body">
                            <div class="xmap-card-title">${p.nama}</div>
                            <div class="xmap-card-meta">${formatDist(p.dist)} • ±${estimateEta(p.dist)}</div>
                        </div>
                        <button class="xmap-gps-btn${isActive ? " cancel" : ""}" data-gps="${p.id}" type="button">${isActive ? "Batal" : "Mulai GPS"}</button>
                    </div>`;
                }).join("");
            }
            prevBtn.disabled = cardOffset <= 0;
            nextBtn.disabled = cardOffset + perPage >= list.length;

            cardsEl.querySelectorAll("[data-pid]").forEach((el) => {
                el.addEventListener("click", (ev) => {
                    if (ev.target.closest("[data-gps]")) return;
                    const p = places.find((x) => x.id === el.dataset.pid);
                    if (!p) return;
                    selectedPlaceId = p.id;
                    const n = worldToNorm(p.x, p.y);
                    camX = n.nx; camY = n.ny; zoom = Math.max(zoom, 2.8);
                    renderCards();
                    requestDraw();
                });
            });
            cardsEl.querySelectorAll("[data-gps]").forEach((btn) => {
                btn.addEventListener("click", () => {
                    const p = places.find((x) => x.id === btn.dataset.gps);
                    if (!p) return;
                    if (activeGps && activeGps.label === p.nama) {
                        activeGps = null;
                        if (options.onCancelGps) options.onCancelGps();
                    } else {
                        activeGps = { x: p.x, y: p.y, z: 0, label: p.nama };
                        if (options.onSetGps) options.onSetGps(activeGps);
                    }
                    renderCards();
                    requestDraw();
                });
            });
        }

        // Pointer Events: Pan + 2-finger pinch zoom anchored at finger midpoint + double-tap
        const pointers = new Map();
        let lastPinchDist = 0;
        let lastTapTime = 0;
        let lastMoveTime = 0;
        let dragMoved = false;

        canvas.addEventListener("pointerdown", (e) => {
            e.preventDefault();
            e.stopPropagation();
            canvas.setPointerCapture(e.pointerId);
            pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
            velX = 0; velY = 0; dragMoved = false;
            if (pointers.size === 2) {
                const [a, b] = Array.from(pointers.values());
                lastPinchDist = Math.hypot(a.x - b.x, a.y - b.y);
            } else if (pointers.size === 1) {
                const now = performance.now();
                if (now - lastTapTime < 280) {
                    const rect = canvas.getBoundingClientRect();
                    const focus = screenToNorm(e.clientX - rect.left, e.clientY - rect.top);
                    zoom = Math.min(MAX_ZOOM, zoom * 1.5);
                    camX = focus.nx; camY = focus.ny;
                    requestDraw();
                }
                lastTapTime = now;
            }
        });

        canvas.addEventListener("pointermove", (e) => {
            if (!pointers.has(e.pointerId)) return;
            e.preventDefault();
            e.stopPropagation();
            const prev = pointers.get(e.pointerId);
            const cur = { x: e.clientX, y: e.clientY };
            pointers.set(e.pointerId, cur);
            const rect = canvas.getBoundingClientRect();
            const mapPx = Math.max(rect.width, rect.height) * zoom;

            if (pointers.size === 1) {
                const dx = cur.x - prev.x;
                const dy = cur.y - prev.y;
                if (Math.abs(dx) + Math.abs(dy) > 3) dragMoved = true;
                camX -= dx / mapPx;
                camY -= dy / mapPx;
                velX = (-dx / mapPx) * 0.45;
                velY = (-dy / mapPx) * 0.45;
                lastMoveTime = performance.now();
                requestDraw();
            } else if (pointers.size >= 2) {
                const [a, b] = Array.from(pointers.values());
                const dist = Math.hypot(a.x - b.x, a.y - b.y);
                const midX = (a.x + b.x) * 0.5 - rect.left;
                const midY = (a.y + b.y) * 0.5 - rect.top;
                if (lastPinchDist > 10 && dist > 10) {
                    const anchor = screenToNorm(midX, midY);
                    zoom = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, zoom * (dist / lastPinchDist)));
                    const newMapPx = Math.max(rect.width, rect.height) * zoom;
                    camX = anchor.nx - (midX - rect.width * 0.5) / newMapPx;
                    camY = anchor.ny - (midY - rect.height * 0.5) / newMapPx;
                    requestDraw();
                }
                lastPinchDist = dist;
                dragMoved = true;
            }
        });

        function endPointer(e) {
            pointers.delete(e.pointerId);
            if (pointers.size < 2) lastPinchDist = 0;
            if (!dragMoved && pointers.size === 0 && performance.now() - lastMoveTime > 40) {
                const rect = canvas.getBoundingClientRect();
                const sx = e.clientX - rect.left;
                const sy = e.clientY - rect.top;
                const list = getFilteredPlaces();
                let best = null, bestD = 26;
                for (const p of list) {
                    const s = mapToScreen(worldToNorm(p.x, p.y).nx, worldToNorm(p.x, p.y).ny);
                    const d = Math.hypot(s.x - sx, s.y - sy);
                    if (d < bestD) { bestD = d; best = p; }
                }
                if (best) {
                    selectedPlaceId = best.id;
                    const idx = list.findIndex((x) => x.id === best.id);
                    if (idx >= 0) cardOffset = Math.max(0, Math.min(idx, list.length - visibleCardCount()));
                    renderCards();
                    requestDraw();
                }
            }
        }
        canvas.addEventListener("pointerup", endPointer);
        canvas.addEventListener("pointercancel", endPointer);

        // Controls
        root.querySelector('[data-act="zin"]').addEventListener("click", () => { zoom = Math.min(MAX_ZOOM, zoom * 1.35); requestDraw(); });
        root.querySelector('[data-act="zout"]').addEventListener("click", () => { zoom = Math.max(MIN_ZOOM, zoom / 1.35); requestDraw(); });
        root.querySelector('[data-act="center"]').addEventListener("click", () => {
            const pn = worldToNorm(playerPos.x, playerPos.y);
            camX = pn.nx; camY = pn.ny; zoom = 2.6; requestDraw();
        });
        const closeBtn = root.querySelector('[data-act="close"]');
        if (closeBtn) closeBtn.addEventListener("click", () => options.onClose && options.onClose());
        legendToggle.addEventListener("click", () => {
            const col = legendEl.classList.toggle("collapsed");
            legendToggle.textContent = col ? "☰" : "Kategori ▸";
        });
        prevBtn.addEventListener("click", () => { cardOffset = Math.max(0, cardOffset - visibleCardCount()); renderCards(); });
        nextBtn.addEventListener("click", () => { cardOffset += visibleCardCount(); renderCards(); });
        searchEl.addEventListener("input", () => {
            query = searchEl.value;
            cardOffset = 0;
            renderCards();
            requestDraw();
            if (options.onSearch && query.trim().length >= 3) options.onSearch(query.trim());
        });

        // Swipe carousel left/right
        let swipeX = 0;
        cardsEl.addEventListener("touchstart", (e) => { if (e.touches[0]) swipeX = e.touches[0].clientX; }, { passive: true });
        cardsEl.addEventListener("touchend", (e) => {
            if (!e.changedTouches[0]) return;
            const dx = e.changedTouches[0].clientX - swipeX;
            if (Math.abs(dx) > 40) {
                cardOffset = dx < 0 ? cardOffset + visibleCardCount() : Math.max(0, cardOffset - visibleCardCount());
                renderCards();
            }
        }, { passive: true });

        // Load manifest lazily
        fetch(options.manifestUrl).then((r) => r.ok ? r.json() : null).then((data) => {
            if (!data || disposed) return;
            if (Array.isArray(data.categories) && data.categories.length) categories = data.categories;
            if (Array.isArray(data.places) && data.places.length) places = data.places;
            renderLegend();
            renderCards();
            requestDraw();
        }).catch(() => {});

        renderLegend();
        renderCards();
        requestDraw();

        return {
            setPlayerPos(x, y) { playerPos = { x, y }; requestDraw(); },
            setActiveGps(gps) { activeGps = gps; renderCards(); requestDraw(); },
            selectCategory(catId) {
                selectedCat = catId; cardOffset = 0;
                const list = getFilteredPlaces();
                if (list.length > 0) {
                    const n = worldToNorm(list[0].x, list[0].y);
                    camX = n.nx; camY = n.ny; selectedPlaceId = list[0].id;
                }
                renderLegend(); renderCards(); requestDraw();
            },
            resize() { requestDraw(); renderCards(); },
            destroy() { disposed = true; if (rafId) cancelAnimationFrame(rafId); }
        };
    }

    global.XyronMapEngine = { create: createXyronMap, worldToNorm, distMeters, formatDist };
})(window);
