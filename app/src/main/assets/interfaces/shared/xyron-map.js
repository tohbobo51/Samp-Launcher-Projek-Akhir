/* Xyron Interactive Pinch-Zoom GTA5 Map + PNG POI Badges + Admin Teleport */
(function (global) {
    "use strict";

    const DEFAULT_CATEGORIES = [
        { id: "player",    label: "Posisi Saya",     icon: "player",    color: "#22c55e" },
        { id: "police",    label: "Polisi (SAPD)",   icon: "police",    color: "#60a5fa" },
        { id: "hospital",  label: "Rumah Sakit",     icon: "hospital",  color: "#ef4444" },
        { id: "gov",       label: "Balai Kota",      icon: "gov",       color: "#a855f7" },
        { id: "pedagang",  label: "Pedagang",        icon: "food",      color: "#fb923c" },
        { id: "mekanik",   label: "Mekanik/Bengkel", icon: "elec",      color: "#a3e635" },
        { id: "gojek",     label: "Gojek / Ojek",    icon: "gojek",     color: "#00aa13" },
        { id: "bank",      label: "Bank Asia Afrika",icon: "bank",      color: "#3b82f6" },
        { id: "insurance", label: "Kantor Asuransi", icon: "bank",      color: "#10b981" },
        { id: "garkot",    label: "Garasi Kota",     icon: "pin",       color: "#06b6d4" },
        { id: "shop",      label: "Toko 24/7",       icon: "shop",      color: "#f59e0b" },
        { id: "elec",      label: "Toko Gadget",     icon: "elec",      color: "#38bdf8" },
        { id: "airport",   label: "Bandara",         icon: "airport",   color: "#14b8a6" }
    ];

    const FALLBACK_PLACES = [
        { id: "pol_sapd",      nama: "Markas Polisi (SAPD)",     kategori: "police",    x: 956.1,  y: 2468.8,  photo: "../shared/poi/police.png" },
        { id: "rs_ems",        nama: "Rumah Sakit (EMS)",        kategori: "hospital",  x: 1919.5, y: 602.4,   photo: "../shared/poi/hospital.png" },
        { id: "gov_balkot",    nama: "Balai Kota",               kategori: "gov",       x: 1122.8, y: -2037.0, photo: "../shared/poi/gov.png" },
        { id: "ped_pantai",    nama: "Pedagang Pantai",          kategori: "pedagang",  x: 494.0,  y: -1816.7, photo: "../shared/poi/food.png" },
        { id: "mek_bengkel",   nama: "Mekanik / Bengkel",        kategori: "mekanik",   x: 990.1,  y: 501.7,   photo: "../shared/poi/elec.png" },
        { id: "gojek_base",    nama: "Basecamp Gojek/Grab",      kategori: "gojek",     x: 1778.1, y: -1701.2, photo: "../shared/poi/gojek.png" },
        { id: "bank_baa",      nama: "Bank Asia Afrika Pusat",   kategori: "bank",      x: 1461.2, y: -1012.0, photo: "../shared/poi/bank.png" },
        { id: "insu_pusat",    nama: "Kantor Asuransi Pusat",    kategori: "insurance", x: 1449.5, y: -1011.2, photo: "../shared/poi/bank.png" },
        { id: "gk_pershing",   nama: "Garkot Pershing Square",   kategori: "garkot",    x: 1528.8, y: -1678.0, photo: "../shared/poi/shop.png" },
        { id: "gk_lsia",       nama: "Garkot Bandara LSIA",      kategori: "garkot",    x: 1696.0, y: -2251.5, photo: "../shared/poi/shop.png" },
        { id: "gk_smb",        nama: "Garkot Santa Maria",       kategori: "garkot",    x: 367.5,  y: -2038.5, photo: "../shared/poi/shop.png" },
        { id: "toko_vinewood", nama: "Toko 24/7 Vinewood",       kategori: "shop",      x: 1315.4, y: -898.6,  photo: "../shared/poi/shop.png" },
        { id: "toko_eastls",   nama: "Toko 24/7 East LS",        kategori: "shop",      x: 2520.0, y: -1526.8, photo: "../shared/poi/shop.png" },
        { id: "elec_eastls",   nama: "Toko Gadget East LS",      kategori: "elec",      x: 2407.1, y: -1386.4, photo: "../shared/poi/elec.png" },
        { id: "air_ls",        nama: "Bandara LSIA",             kategori: "airport",   x: 1642.6, y: -2241.2, photo: "../shared/poi/airport.png" }
    ];

    function worldToNorm(wx, wy) {
        return {
            nx: Math.min(1, Math.max(0, (wx + 3000) / 6000)),
            ny: Math.min(1, Math.max(0, (3000 - wy) / 6000))
        };
    }

    function normToWorld(nx, ny) {
        return {
            x: Math.round((nx * 6000 - 3000) * 10) / 10,
            y: Math.round((3000 - ny * 6000) * 10) / 10
        };
    }

    function distMeters(x1, y1, x2, y2) {
        return Math.round(Math.hypot(x1 - x2, y1 - y2));
    }

    function formatDist(m) {
        return m >= 1000 ? `${(m / 1000).toFixed(1)} km` : `${m} m`;
    }

    function estimateEta(m) {
        return `${Math.max(1, Math.round(m / 550))} mnt`;
    }

    const stylesInjected = { done: false };
    function injectStyles() {
        if (stylesInjected.done) return;
        stylesInjected.done = true;
        const st = document.createElement("style");
        st.textContent = `
          .xmap-root{position:relative;width:100%;height:100%;overflow:hidden;background:#0a111a;font-family:-apple-system,BlinkMacSystemFont,Roboto,sans-serif;color:#f8fafc;touch-action:none;user-select:none;-webkit-user-select:none}
          .xmap-canvas{position:absolute;inset:0;width:100%;height:100%;display:block;touch-action:none}
          .xmap-topbar{position:absolute;top:10px;left:10px;right:10px;display:flex;gap:8px;align-items:center;pointer-events:none;z-index:8}
          .xmap-search{pointer-events:auto;flex:1;max-width:250px;height:40px;border-radius:11px;border:1px solid rgba(255,255,255,.22);background:rgba(10,16,26,.90);color:#fff;padding:0 12px;font-size:12.5px;outline:none}
          .xmap-ctrl-col{position:absolute;left:10px;bottom:16px;display:flex;flex-direction:column;gap:7px;z-index:8}
          .xmap-root.xmap-compact .xmap-ctrl-col{bottom:106px;left:8px}
          .xmap-btn{pointer-events:auto;width:40px;height:40px;border-radius:11px;border:1px solid rgba(255,255,255,.24);background:rgba(12,18,28,.92);color:#fff;font-size:18px;font-weight:800;display:flex;align-items:center;justify-content:center;cursor:pointer;box-shadow:0 4px 12px rgba(0,0,0,.45)}
          .xmap-btn:active{transform:scale(.94);background:#2563eb}
          .xmap-close-btn{pointer-events:auto;height:40px;padding:0 14px;border-radius:11px;border:1px solid rgba(239,68,68,.55);background:rgba(185,28,28,.92);color:#fff;font-size:12.5px;font-weight:800;cursor:pointer}

          /* Right-side catalog panel (Fullscreen) */
          .xmap-sidebar{position:absolute;top:60px;right:10px;bottom:10px;width:248px;background:rgba(8,13,22,.93);border:1px solid rgba(255,255,255,.16);border-radius:15px;padding:10px;z-index:7;display:flex;flex-direction:column;gap:8px;backdrop-filter:blur(10px);box-shadow:0 12px 30px rgba(0,0,0,.55)}
          .xmap-side-head{display:flex;align-items:center;justify-content:space-between;font-size:12px;font-weight:800;color:#94a3b8;text-transform:uppercase;letter-spacing:.4px}
          .xmap-cat-pills{display:flex;gap:5px;overflow-x:auto;padding-bottom:2px;flex-shrink:0}
          .xmap-cat-pills::-webkit-scrollbar{display:none}
          .xmap-pill{flex-shrink:0;display:flex;align-items:center;gap:5px;padding:5px 9px;border-radius:9px;border:1px solid rgba(255,255,255,.14);background:rgba(255,255,255,.06);color:#e2e8f0;font-size:11px;font-weight:700;cursor:pointer}
          .xmap-pill.active{background:rgba(56,189,248,.22);border-color:#38bdf8;color:#fff}
          .xmap-pill img{width:16px;height:16px;object-fit:contain}
          .xmap-poi-list{flex:1;min-height:0;overflow-y:auto;display:flex;flex-direction:column;gap:6px}
          .xmap-poi-item{display:flex;align-items:center;gap:9px;padding:8px;border-radius:11px;border:1px solid rgba(255,255,255,.10);background:rgba(255,255,255,.04);cursor:pointer;text-align:left;color:#f8fafc}
          .xmap-poi-item.selected{border-color:#38bdf8;background:rgba(56,189,248,.16)}
          .xmap-poi-item img{width:30px;height:30px;border-radius:8px;object-fit:contain;flex-shrink:0;background:rgba(0,0,0,.35);padding:2px}
          .xmap-poi-nm{font-size:12px;font-weight:800;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
          .xmap-poi-dt{font-size:10.5px;color:#94a3b8;margin-top:1px}
          .xmap-side-actions{display:flex;flex-direction:column;gap:6px;flex-shrink:0}
          .xmap-act-btn{width:100%;height:38px;border:none;border-radius:10px;font-size:12px;font-weight:800;cursor:pointer}
          .xmap-act-gps{background:#22c55e;color:#052e16}
          .xmap-act-gps.cancel{background:#ef4444;color:#fff}
          .xmap-act-tp{background:linear-gradient(135deg,#f59e0b,#d97706);color:#1c1917}

          /* Compact Portrait Mode (Inside Phone) */
          .xmap-root.xmap-compact .xmap-topbar{top:6px;left:6px;right:6px}
          .xmap-root.xmap-compact .xmap-search{max-width:none;height:34px;font-size:11.5px;border-radius:9px}
          .xmap-root.xmap-compact .xmap-sidebar{left:6px;right:6px;top:auto;bottom:6px;width:auto;height:auto;max-height:none;padding:7px 8px;border-radius:13px;gap:6px}
          .xmap-root.xmap-compact .xmap-side-head{display:none}
          .xmap-root.xmap-compact .xmap-poi-list{display:none}
          .xmap-root.xmap-compact .xmap-compact-card{display:flex;align-items:center;gap:8px}
          .xmap-root.xmap-compact .xmap-compact-card img{width:32px;height:32px;border-radius:8px;flex-shrink:0}
          .xmap-root.xmap-compact .xmap-side-actions{flex-direction:row}
          .xmap-root.xmap-compact .xmap-act-btn{height:34px;font-size:11.5px}

          .xmap-badge-active{position:absolute;top:56px;left:10px;background:rgba(22,163,74,.92);color:#fff;padding:5px 11px;border-radius:99px;font-size:11px;font-weight:700;z-index:8;display:none}
          .xmap-badge-active.show{display:block}
          .xmap-root.xmap-compact .xmap-badge-active{top:44px;left:6px;font-size:10px;padding:4px 9px}
        `;
        document.head.appendChild(st);
    }

    function createXyronMap(container, opts) {
        injectStyles();
        const options = Object.assign({
            mapImage: "../shared/map_gta5.jpg",
            manifestUrl: "../shared/poi/poi_manifest.json",
            compact: false,
            isAdmin: false,
            playerPos: { x: 1480.8, y: -1749.2 },
            activeGps: null,
            initialCategory: "all",
            onSetGps: null,
            onCancelGps: null,
            onTeleportWaypoint: null,
            onClose: null
        }, opts || {});

        container.innerHTML = "";
        const root = document.createElement("div");
        root.className = "xmap-root" + (options.compact ? " xmap-compact" : "");
        root.innerHTML = `
          <canvas class="xmap-canvas"></canvas>
          <div class="xmap-topbar">
            <input class="xmap-search" type="search" placeholder="Cari lokasi...">
            ${options.onClose ? `<button class="xmap-close-btn" data-act="close" type="button">Tutup ✕</button>` : ""}
          </div>
          <div class="xmap-badge-active"></div>
          <div class="xmap-ctrl-col">
            <button class="xmap-btn" data-act="zin" type="button" title="Perbesar">+</button>
            <button class="xmap-btn" data-act="zout" type="button" title="Perkecil">−</button>
            <button class="xmap-btn" data-act="center" type="button" title="Posisi Saya">⌖</button>
          </div>
          <aside class="xmap-sidebar">
            <div class="xmap-side-head">
              <span>Katalog Lokasi</span>
              <span class="xmap-zoom-lbl">2.0x</span>
            </div>
            <div class="xmap-cat-pills"></div>
            <div class="xmap-poi-list"></div>
            <div class="xmap-compact-host"></div>
            <div class="xmap-side-actions"></div>
          </aside>
        `;
        container.appendChild(root);

        const canvas = root.querySelector(".xmap-canvas");
        const ctx = canvas.getContext("2d");
        const searchEl = root.querySelector(".xmap-search");
        const badgeEl = root.querySelector(".xmap-badge-active");
        const zoomLbl = root.querySelector(".xmap-zoom-lbl");
        const catPills = root.querySelector(".xmap-cat-pills");
        const poiListEl = root.querySelector(".xmap-poi-list");
        const compactHost = root.querySelector(".xmap-compact-host");
        const actionsEl = root.querySelector(".xmap-side-actions");

        let categories = DEFAULT_CATEGORIES.slice();
        let places = FALLBACK_PLACES.slice();
        let playerPos = Object.assign({ x: 1480.8, y: -1749.2 }, options.playerPos || {});
        let activeGps = options.activeGps || null;
        let isAdmin = !!options.isAdmin;
        let selectedCat = options.initialCategory || "all";
        let selectedPlaceId = null;
        let customPin = null; // { x, y, label }
        let query = "";

        const pn0 = worldToNorm(playerPos.x, playerPos.y);
        let camX = pn0.nx, camY = pn0.ny;
        let zoom = options.compact ? 2.4 : 2.1;
        const MIN_ZOOM = 1.0, MAX_ZOOM = 6.5;
        let velX = 0, velY = 0;
        let rafId = 0, disposed = false;

        const mapImg = new Image();
        let mapReady = false;
        mapImg.onload = () => { mapReady = true; requestDraw(); };
        mapImg.src = options.mapImage;

        // Preload PNG icons for every category + pin
        const iconImgs = {};
        ["player","hospital","shop","elec","bank","police","gov","gojek","food","airport","pin"].forEach(k => {
            const im = new Image();
            im.onload = () => requestDraw();
            im.src = `../shared/poi/${k}.png`;
            iconImgs[k] = im;
        });

        fetch(options.manifestUrl).then(r => r.ok ? r.json() : null).then(m => {
            if (!m || disposed) return;
            if (Array.isArray(m.categories) && m.categories.length) categories = m.categories;
            if (Array.isArray(m.places) && m.places.length) {
                places = m.places.map(pl => Object.assign({}, pl, {
                    photo: `../shared/poi/${pl.kategori === "player" ? "player" : (iconImgs[pl.kategori] ? pl.kategori : "pin")}.png`
                }));
            }
            renderSidebar();
            requestDraw();
        }).catch(() => {});

        function clampCamera() {
            const w = root.clientWidth || 320, h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            const halfW = Math.min(0.5, (w * 0.5) / mapPx);
            const halfH = Math.min(0.5, (h * 0.5) / mapPx);
            camX = Math.min(1 - halfW, Math.max(halfW, camX));
            camY = Math.min(1 - halfH, Math.max(halfH, camY));
            if (zoomLbl) zoomLbl.textContent = zoom.toFixed(1) + "x";
        }

        function mapToScreen(nx, ny) {
            const w = root.clientWidth || 320, h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            return { x: w * 0.5 + (nx - camX) * mapPx, y: h * 0.5 + (ny - camY) * mapPx };
        }

        function screenToNorm(sx, sy) {
            const w = root.clientWidth || 320, h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            return { nx: camX + (sx - w * 0.5) / mapPx, ny: camY + (sy - h * 0.5) / mapPx };
        }

        function getCat(id) {
            return categories.find(c => c.id === id) || categories[0];
        }

        function getFilteredPlaces() {
            const q = query.trim().toLowerCase();
            return places.filter(p => {
                if (q) return p.nama.toLowerCase().includes(q) || p.kategori.toLowerCase().includes(q);
                return selectedCat === "all" || selectedCat === "player" || p.kategori === selectedCat;
            }).map(p => Object.assign({}, p, {
                dist: distMeters(playerPos.x, playerPos.y, p.x, p.y)
            })).sort((a, b) => a.dist - b.dist);
        }

        function getActiveTarget() {
            if (customPin) return customPin;
            const found = places.find(p => p.id === selectedPlaceId);
            if (found) return { x: found.x, y: found.y, label: found.nama, kategori: found.kategori };
            const list = getFilteredPlaces();
            if (list.length) return { x: list[0].x, y: list[0].y, label: list[0].nama, kategori: list[0].kategori };
            return null;
        }

        function drawFrame() {
            rafId = 0;
            if (disposed) return;
            const w = root.clientWidth || 320, h = root.clientHeight || 320;
            const dpr = Math.min(2.2, window.devicePixelRatio || 1);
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
            if (mapReady) ctx.drawImage(mapImg, drawX, drawY, mapPx, mapPx);

            const pn = worldToNorm(playerPos.x, playerPos.y);
            const ps = mapToScreen(pn.nx, pn.ny);

            if (activeGps && (activeGps.x || activeGps.y)) {
                const gn = worldToNorm(activeGps.x, activeGps.y);
                const gs = mapToScreen(gn.nx, gn.ny);
                ctx.save();
                ctx.strokeStyle = "#facc15";
                ctx.lineWidth = 3.5;
                ctx.setLineDash([8, 5]);
                ctx.beginPath();
                ctx.moveTo(ps.x, ps.y);
                ctx.lineTo(gs.x, gs.y);
                ctx.stroke();
                ctx.restore();
            }

            // Draw PNG POI icons
            const list = getFilteredPlaces();
            for (const p of list) {
                const n = worldToNorm(p.x, p.y);
                const s = mapToScreen(n.nx, n.ny);
                if (s.x < -36 || s.y < -36 || s.x > w + 36 || s.y > h + 36) continue;
                const isSel = p.id === selectedPlaceId && !customPin;
                const sz = isSel ? 34 : (zoom >= 2.8 ? 28 : 24);
                const im = iconImgs[p.kategori] || iconImgs.pin;
                ctx.save();
                if (isSel) {
                    ctx.beginPath();
                    ctx.arc(s.x, s.y, sz * 0.62, 0, Math.PI * 2);
                    ctx.fillStyle = "rgba(56,189,248,0.35)";
                    ctx.fill();
                    ctx.lineWidth = 2.5;
                    ctx.strokeStyle = "#fff";
                    ctx.stroke();
                }
                if (im && im.complete && im.naturalWidth > 0) {
                    ctx.drawImage(im, s.x - sz * 0.5, s.y - sz * 0.5, sz, sz);
                }
                if (isSel || zoom >= 3.2) {
                    ctx.font = "bold 11px sans-serif";
                    const tw = ctx.measureText(p.nama).width + 10;
                    ctx.fillStyle = "rgba(8,13,22,0.88)";
                    ctx.fillRect(s.x - tw * 0.5, s.y + sz * 0.55, tw, 16);
                    ctx.fillStyle = "#f8fafc";
                    ctx.textAlign = "center";
                    ctx.textBaseline = "middle";
                    ctx.fillText(p.nama, s.x, s.y + sz * 0.55 + 8);
                }
                ctx.restore();
            }

            // Custom Waypoint Pin
            if (customPin) {
                const cn = worldToNorm(customPin.x, customPin.y);
                const cs = mapToScreen(cn.nx, cn.ny);
                const pinIm = iconImgs.pin;
                ctx.save();
                ctx.beginPath();
                ctx.arc(cs.x, cs.y, 17, 0, Math.PI * 2);
                ctx.fillStyle = "rgba(250,204,21,0.3)";
                ctx.fill();
                ctx.lineWidth = 2;
                ctx.strokeStyle = "#facc15";
                ctx.stroke();
                if (pinIm && pinIm.complete && pinIm.naturalWidth > 0) {
                    ctx.drawImage(pinIm, cs.x - 15, cs.y - 24, 30, 30);
                }
                ctx.restore();
            }

            // Player Marker (PNG or arrow)
            const pIm = iconImgs.player;
            if (pIm && pIm.complete && pIm.naturalWidth > 0) {
                ctx.drawImage(pIm, ps.x - 14, ps.y - 14, 28, 28);
            } else {
                ctx.beginPath();
                ctx.arc(ps.x, ps.y, 8, 0, Math.PI * 2);
                ctx.fillStyle = "#22c55e";
                ctx.fill();
            }

            if (Math.abs(velX) > 0.00008 || Math.abs(velY) > 0.00008) {
                camX += velX; camY += velY; velX *= 0.88; velY *= 0.88;
                requestDraw();
            }
        }

        function requestDraw() {
            if (!rafId && !disposed) rafId = requestAnimationFrame(drawFrame);
        }

        function renderSidebar() {
            // Category pills
            const catList = [{ id: "all", label: "Semua", icon: "pin" }].concat(categories);
            catPills.innerHTML = catList.map(c => `
              <button class="xmap-pill${selectedCat === c.id ? " active" : ""}" data-cat="${c.id}" type="button">
                <img src="../shared/poi/${iconImgs[c.icon] ? c.icon : "pin"}.png" alt="">
                <span>${c.label}</span>
              </button>`).join("");
            catPills.querySelectorAll("[data-cat]").forEach(b => b.onclick = () => {
                selectedCat = b.dataset.cat;
                customPin = null;
                if (selectedCat === "player") {
                    const pn = worldToNorm(playerPos.x, playerPos.y);
                    camX = pn.nx; camY = pn.ny; zoom = Math.max(zoom, 2.8);
                } else {
                    const list = getFilteredPlaces();
                    if (list.length) {
                        selectedPlaceId = list[0].id;
                        const n = worldToNorm(list[0].x, list[0].y);
                        camX = n.nx; camY = n.ny; zoom = Math.max(zoom, 2.2);
                    }
                }
                renderSidebar();
                requestDraw();
            });

            const list = getFilteredPlaces();
            if (!options.compact) {
                poiListEl.innerHTML = list.map(p => `
                  <button class="xmap-poi-item${p.id === selectedPlaceId && !customPin ? " selected" : ""}" data-pid="${p.id}" type="button">
                    <img src="../shared/poi/${iconImgs[p.kategori] ? p.kategori : "pin"}.png" alt="">
                    <div style="min-width:0;flex:1;">
                      <div class="xmap-poi-nm">${p.nama}</div>
                      <div class="xmap-poi-dt">${formatDist(p.dist)} • ±${estimateEta(p.dist)}</div>
                    </div>
                  </button>`).join("");
                poiListEl.querySelectorAll("[data-pid]").forEach(b => b.onclick = () => {
                    customPin = null;
                    selectedPlaceId = b.dataset.pid;
                    const p = places.find(x => x.id === selectedPlaceId);
                    if (p) {
                        const n = worldToNorm(p.x, p.y);
                        camX = n.nx; camY = n.ny; zoom = Math.max(zoom, 2.8);
                    }
                    renderSidebar();
                    requestDraw();
                });
            }

            const target = getActiveTarget();
            if (options.compact) {
                if (target) {
                    const dist = distMeters(playerPos.x, playerPos.y, target.x, target.y);
                    const iconKey = iconImgs[target.kategori] ? target.kategori : "pin";
                    compactHost.innerHTML = `
                      <div class="xmap-compact-card">
                        <img src="../shared/poi/${iconKey}.png" alt="">
                        <div style="min-width:0;flex:1;">
                          <div class="xmap-poi-nm">${target.label}</div>
                          <div class="xmap-poi-dt">${formatDist(dist)} • ±${estimateEta(dist)}</div>
                        </div>
                      </div>`;
                } else {
                    compactHost.innerHTML = "";
                }
            }

            if (activeGps && activeGps.label) {
                badgeEl.textContent = `GPS: ${activeGps.label} (${formatDist(distMeters(playerPos.x, playerPos.y, activeGps.x, activeGps.y))})`;
                badgeEl.classList.add("show");
            } else {
                badgeEl.classList.remove("show");
            }

            const gpsActiveSame = activeGps && target && activeGps.label === target.label;
            actionsEl.innerHTML = `
              <button class="xmap-act-btn xmap-act-gps${gpsActiveSame ? " cancel" : ""}" id="xmapGpsBtn" type="button">
                ${gpsActiveSame ? "Batal GPS" : (target ? `Pasang GPS: ${target.label}` : "Tap Peta / Pilih Lokasi")}
              </button>
              ${isAdmin && target ? `<button class="xmap-act-btn xmap-act-tp" id="xmapTpBtn" type="button">Teleport ke Waypoint (Admin)</button>` : ""}
            `;
            const gBtn = document.getElementById("xmapGpsBtn");
            if (gBtn) gBtn.onclick = () => {
                if (gpsActiveSame) {
                    activeGps = null;
                    if (options.onCancelGps) options.onCancelGps();
                } else if (target) {
                    activeGps = { x: target.x, y: target.y, z: 13.5, label: target.label };
                    if (options.onSetGps) options.onSetGps(activeGps);
                }
                renderSidebar();
                requestDraw();
            };
            const tBtn = document.getElementById("xmapTpBtn");
            if (tBtn && target) tBtn.onclick = () => {
                if (options.onTeleportWaypoint) options.onTeleportWaypoint(target.x, target.y, target.label);
            };
        }

        // Touch pan + 2-finger pinch zoom + tap to drop pin or pick POI
        const pointers = new Map();
        let lastPinchDist = 0, dragMoved = false, downX = 0, downY = 0, lastMoveTime = 0;
        canvas.addEventListener("pointerdown", e => {
            e.preventDefault();
            canvas.setPointerCapture(e.pointerId);
            pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
            velX = 0; velY = 0; dragMoved = false;
            downX = e.clientX; downY = e.clientY;
            if (pointers.size === 2) {
                const [a, b] = Array.from(pointers.values());
                lastPinchDist = Math.hypot(a.x - b.x, a.y - b.y);
            }
        });
        canvas.addEventListener("pointermove", e => {
            if (!pointers.has(e.pointerId)) return;
            e.preventDefault();
            const prev = pointers.get(e.pointerId);
            const cur = { x: e.clientX, y: e.clientY };
            pointers.set(e.pointerId, cur);
            if (Math.hypot(cur.x - downX, cur.y - downY) > 7) dragMoved = true;
            const w = root.clientWidth || 320, h = root.clientHeight || 320;
            const mapPx = Math.max(w, h) * zoom;
            if (pointers.size === 1) {
                const dx = (cur.x - prev.x) / mapPx, dy = (cur.y - prev.y) / mapPx;
                camX -= dx; camY -= dy;
                const now = performance.now();
                if (now - lastMoveTime < 80) { velX = -dx * 0.5; velY = -dy * 0.5; }
                lastMoveTime = now;
                requestDraw();
            } else if (pointers.size === 2) {
                dragMoved = true;
                const [a, b] = Array.from(pointers.values());
                const d = Math.hypot(a.x - b.x, a.y - b.y);
                if (lastPinchDist > 8 && d > 8) {
                    const rect = canvas.getBoundingClientRect();
                    const midX = (a.x + b.x) * 0.5 - rect.left;
                    const midY = (a.y + b.y) * 0.5 - rect.top;
                    const before = screenToNorm(midX, midY);
                    zoom = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, zoom * (d / lastPinchDist)));
                    const after = screenToNorm(midX, midY);
                    camX += before.nx - after.nx;
                    camY += before.ny - after.ny;
                    requestDraw();
                }
                lastPinchDist = d;
            }
        });
        function endPointer(e) {
            const wasSingleTap = pointers.size === 1 && !dragMoved && e.type === "pointerup";
            pointers.delete(e.pointerId);
            if (pointers.size < 2) lastPinchDist = 0;
            if (wasSingleTap) {
                const rect = canvas.getBoundingClientRect();
                const sx = e.clientX - rect.left, sy = e.clientY - rect.top;
                // Check hit against visible POIs first
                let hitPoi = null, bestD = 26;
                for (const p of getFilteredPlaces()) {
                    const n = worldToNorm(p.x, p.y);
                    const s = mapToScreen(n.nx, n.ny);
                    const dd = Math.hypot(s.x - sx, s.y - sy);
                    if (dd < bestD) { bestD = dd; hitPoi = p; }
                }
                if (hitPoi) {
                    customPin = null;
                    selectedPlaceId = hitPoi.id;
                } else {
                    const n = screenToNorm(sx, sy);
                    const wPos = normToWorld(Math.min(1, Math.max(0, n.nx)), Math.min(1, Math.max(0, n.ny)));
                    customPin = { x: wPos.x, y: wPos.y, label: `Titik (${Math.round(wPos.x)}, ${Math.round(wPos.y)})`, kategori: "pin" };
                }
                renderSidebar();
                requestDraw();
            }
        }
        canvas.addEventListener("pointerup", endPointer);
        canvas.addEventListener("pointercancel", endPointer);
        canvas.addEventListener("wheel", e => {
            e.preventDefault();
            zoom = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, zoom * (e.deltaY < 0 ? 1.18 : 0.85)));
            requestDraw();
        }, { passive: false });

        searchEl.addEventListener("input", () => {
            query = searchEl.value || "";
            renderSidebar();
            requestDraw();
        });
        root.querySelectorAll("[data-act]").forEach(btn => btn.onclick = () => {
            const act = btn.dataset.act;
            if (act === "zin") { zoom = Math.min(MAX_ZOOM, zoom * 1.35); requestDraw(); renderSidebar(); }
            else if (act === "zout") { zoom = Math.max(MIN_ZOOM, zoom / 1.35); requestDraw(); renderSidebar(); }
            else if (act === "center") {
                const pn = worldToNorm(playerPos.x, playerPos.y);
                camX = pn.nx; camY = pn.ny; zoom = Math.max(zoom, 2.5);
                requestDraw(); renderSidebar();
            } else if (act === "close" && options.onClose) {
                options.onClose();
            }
        });

        renderSidebar();
        requestDraw();

        return {
            setPlayerPos(x, y) { playerPos = { x: Number(x || 0), y: Number(y || 0) }; requestDraw(); },
            setAdmin(flag) { isAdmin = !!flag; renderSidebar(); },
            setActiveGps(gps) { activeGps = gps; renderSidebar(); requestDraw(); },
            resize() { requestDraw(); },
            destroy() { disposed = true; if (rafId) cancelAnimationFrame(rafId); }
        };
    }

    global.XyronMapEngine = { create: createXyronMap };
})(window);
