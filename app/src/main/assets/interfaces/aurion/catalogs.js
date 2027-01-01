(function (w) {
  "use strict";

  var RIM_IDS = [
    1200,1201,1202,1203,1204,1205,1206,1207,1208,1209,1210,1211,1212,1213,1214,
    1215,1216,1217,1218,1219,1220,1221,1222,1223,1224,1225,1226,1227,1228,1229,
    1230,1231,1232,1233,1234,1235,1236,1237,1238,1239,1240,1241,1242,1243,1244,
    1245,1246,1247,1248,1249,1250,1251,1252,1253,1254,1255,1256,1257,1258,1259,
    1260,1261,1262,1263,1264,1265,1266,1267,1268,1269,1270,1271,1272,1273,1274,
    1275,1276,1277,1278,1279,1280,1281,1282,1283,1284,1285,1286,1287,1288,1289,
    1290,1291,1292,1293,1294,1295,1296,1297,1298,1299,1300,1301,1302,1303,1304,
    1305,1306,1307,1308,1309,1310,1311,1312,1313,1314,1315,1316,1317,1318,1319,
    1320,1400,1401,1402,1403,1404,1405,1406,1407,1408,1409,1410,1411,1412,1413,1414
  ];

  // Map 136 Aurion rim icon IDs onto SA-MP native wheel component IDs (1025,1073..1098)
  var SAMP_WHEEL_POOL = [1025,1073,1074,1075,1076,1077,1078,1079,1080,1081,1082,1083,1084,1085,1096,1097,1098];

  var PAINT_SWATCHES = [
    { rgb: 0x0d1116, name: "Hitam Jet", tone: "gelap" },
    { rgb: 0xf4f4f6, name: "Putih Mutiara", tone: "terang" },
    { rgb: 0x9ca3af, name: "Silver Metalik", tone: "terang" },
    { rgb: 0x374151, name: "Abu Grafit", tone: "gelap" },
    { rgb: 0x991b1b, name: "Merah Darah", tone: "hangat" },
    { rgb: 0xdc2626, name: "Merah Balap", tone: "hangat" },
    { rgb: 0xea580c, name: "Oranye Matahari", tone: "hangat" },
    { rgb: 0xf59e0b, name: "Kuning Emas", tone: "hangat" },
    { rgb: 0x16a34a, name: "Hijau Emerald", tone: "sejuk" },
    { rgb: 0x065f46, name: "Hijau British", tone: "gelap" },
    { rgb: 0x0284c7, name: "Biru Samudra", tone: "sejuk" },
    { rgb: 0x1d4ed8, name: "Biru Cobalt", tone: "sejuk" },
    { rgb: 0x312e81, name: "Biru Malam", tone: "gelap" },
    { rgb: 0x6d28d9, name: "Ungu Midnight", tone: "sejuk" },
    { rgb: 0xdb2777, name: "Pink Sakura", tone: "hangat" },
    { rgb: 0x78350f, name: "Cokelat Espresso", tone: "gelap" },
    { rgb: 0x22d3ee, name: "Cyan Neon", tone: "sejuk" },
    { rgb: 0x84cc16, name: "Hijau Lime", tone: "sejuk" }
  ];

  var DEALER_CARS = [
    { model: 411, name: "Infernus", cat: "Super", price_cents: 850000000, fuel: 65, seats: 2, trunk: 30 },
    { model: 415, name: "Cheetah", cat: "Super", price_cents: 650000000, fuel: 60, seats: 2, trunk: 30 },
    { model: 451, name: "Turismo", cat: "Super", price_cents: 790000000, fuel: 65, seats: 2, trunk: 30 },
    { model: 541, name: "Bullet", cat: "Super", price_cents: 740000000, fuel: 60, seats: 2, trunk: 25 },
    { model: 562, name: "Elegy", cat: "Sport", price_cents: 280000000, fuel: 55, seats: 2, trunk: 45 },
    { model: 560, name: "Sultan", cat: "Sport", price_cents: 320000000, fuel: 60, seats: 4, trunk: 60 },
    { model: 559, name: "Jester", cat: "Sport", price_cents: 260000000, fuel: 55, seats: 2, trunk: 40 },
    { model: 558, name: "Uranus", cat: "Sport", price_cents: 210000000, fuel: 50, seats: 2, trunk: 40 },
    { model: 565, name: "Flash", cat: "Hatch", price_cents: 175000000, fuel: 48, seats: 2, trunk: 45 },
    { model: 402, name: "Buffalo", cat: "Muscle", price_cents: 310000000, fuel: 60, seats: 2, trunk: 50 },
    { model: 579, name: "Huntley", cat: "SUV", price_cents: 240000000, fuel: 70, seats: 4, trunk: 95 },
    { model: 495, name: "Sandking", cat: "Offroad", price_cents: 295000000, fuel: 75, seats: 2, trunk: 85 },
    { model: 400, name: "Landstalker", cat: "SUV", price_cents: 165000000, fuel: 65, seats: 4, trunk: 85 },
    { model: 405, name: "Sentinel", cat: "Sedan", price_cents: 135000000, fuel: 55, seats: 4, trunk: 65 },
    { model: 426, name: "Premier", cat: "Sedan", price_cents: 95000000, fuel: 55, seats: 4, trunk: 65 },
    { model: 421, name: "Washington", cat: "Sedan", price_cents: 115000000, fuel: 55, seats: 4, trunk: 65 },
    { model: 522, name: "NRG-500", cat: "Motor", price_cents: 185000000, fuel: 25, seats: 2, trunk: 10 },
    { model: 461, name: "PCJ-600", cat: "Motor", price_cents: 78000000, fuel: 22, seats: 2, trunk: 10 },
    { model: 468, name: "Sanchez", cat: "Motor", price_cents: 65000000, fuel: 22, seats: 2, trunk: 10 },
    { model: 462, name: "Faggio", cat: "Motor", price_cents: 22000000, fuel: 15, seats: 2, trunk: 8 }
  ];

  var CLOTHES_SKINS = [
    { id: 2, name: "Kemeja Jalanan", cat: "kasual", price_cents: 150000 },
    { id: 7, name: "Jaket Hoodie Hitam", cat: "kasual", price_cents: 180000 },
    { id: 19, name: "DJ Streetwear", cat: "pesta", price_cents: 240000 },
    { id: 21, name: "Gaya Urban", cat: "kasual", price_cents: 175000 },
    { id: 23, name: "Skater Santai", cat: "olahraga", price_cents: 165000 },
    { id: 29, name: "Kaos Street LS", cat: "kasual", price_cents: 150000 },
    { id: 46, name: "Jas Bisnis Rapi", cat: "formal", price_cents: 450000 },
    { id: 59, name: "Kemeja Kantor", cat: "formal", price_cents: 320000 },
    { id: 60, name: "Denim Klasik", cat: "kasual", price_cents: 210000 },
    { id: 98, name: "Tuxedo Eksekutif", cat: "formal", price_cents: 650000 },
    { id: 101, name: "Jaket Balap", cat: "olahraga", price_cents: 380000 },
    { id: 170, name: "Minimalis Putih", cat: "kasual", price_cents: 190000 },
    { id: 186, name: "Setelan Mafia", cat: "formal", price_cents: 550000 },
    { id: 223, name: "Gaya Pantai", cat: "kasual", price_cents: 160000 },
    { id: 299, name: "Street Rider", cat: "olahraga", price_cents: 420000 },
    { id: 12, name: "Gaun Santai Wanita", cat: "wanita", price_cents: 280000 },
    { id: 55, name: "Blazer Wanita", cat: "wanita", price_cents: 350000 },
    { id: 93, name: "Sporty Wanita", cat: "wanita", price_cents: 250000 },
    { id: 193, name: "Kasual Modis", cat: "wanita", price_cents: 270000 },
    { id: 216, name: "Eksekutif Wanita", cat: "wanita", price_cents: 480000 }
  ];

  var FURNITURE_ROWS = [
    { id: "sofa_modern", name: "Sofa Modern L-Shape", cat: "ruang_tamu", price_cents: 1250000, model: 1702 },
    { id: "meja_kaca", name: "Meja Tamu Minimalis", cat: "ruang_tamu", price_cents: 450000, model: 2029 },
    { id: "tv_oled", name: "TV LED 65 Inch", cat: "elektronik", price_cents: 1850000, model: 1781 },
    { id: "kasur_king", name: "Ranjang King Size", cat: "kamar", price_cents: 1650000, model: 1700 },
    { id: "lemari_jti", name: "Lemari Pakaian Jati", cat: "kamar", price_cents: 950000, model: 2025 },
    { id: "kulkas_2p", name: "Kulkas 2 Pintu", cat: "dapur", price_cents: 1450000, model: 2141 },
    { id: "kitchen_set", name: "Meja Dapur Lengkap", cat: "dapur", price_cents: 1100000, model: 2135 },
    { id: "brankas_besi", name: "Brankas Baja Aman", cat: "keamanan", price_cents: 2500000, model: 2332 },
    { id: "meja_kerja", name: "Meja Komputer Pro", cat: "kantor", price_cents: 850000, model: 2165 },
    { id: "lampu_lantai", name: "Lampu Berdiri Hangat", cat: "dekorasi", price_cents: 320000, model: 2071 }
  ];

  var ARMORY_WEAPONS = [
    { id: "deagle", name: "Desert Eagle Tactical", wpn: 24, slot: "sidearm", min_rank: 1, ammo: 56, img: "rp-items/client/images/weapon/deagle.png" },
    { id: "tazer", name: "Tazer / Silenced 9mm", wpn: 23, slot: "sidearm", min_rank: 1, ammo: 34, img: "rp-items/client/images/weapon/9mm.png" },
    { id: "nitestick", name: "Tongkat Polisi", wpn: 3, slot: "melee", min_rank: 1, ammo: 1, img: "rp-items/client/images/weapon/bat.png" },
    { id: "mp5", name: "MP5 Submachine Gun", wpn: 29, slot: "long", min_rank: 2, ammo: 150, img: "rp-items/client/images/weapon/mp5.png" },
    { id: "shotgun", name: "Pump Shotgun 12G", wpn: 25, slot: "long", min_rank: 2, ammo: 40, img: "rp-items/client/images/weapon/shotgun.png" },
    { id: "m4", name: "Carbine M4A1", wpn: 31, slot: "long", min_rank: 3, ammo: 200, img: "rp-items/client/images/weapon/m4.png" },
    { id: "sniper", name: "Rifle Presisi", wpn: 34, slot: "long", min_rank: 5, ammo: 25, img: "rp-items/client/images/weapon/sniper.png" }
  ];

  var ARMORY_AMMOS = [
    { id: "9mm", name: "Peluru 9mm / Tazer", amount: 60 },
    { id: "556", name: "Peluru 5.56mm Rifle", amount: 120 },
    { id: "12g", name: "Peluru Shotgun 12G", amount: 24 },
    { id: "kevlar", name: "Rompi Kevlar (Armor 100)", amount: 1 }
  ];

  var PHARMACY_GOODS = [
    { id: "bandage", name: "Perban Medis (Bandage)", price_cents: 500000, max_qty: 20, desc: "Menghentikan pendarahan aktif di tubuh.", ems_only: false },
    { id: "firstaid", name: "Kotak P3K (Medkit)", price_cents: 1500000, max_qty: 10, desc: "Memulihkan HP & menstabilkan luka ringan/sedang.", ems_only: false },
    { id: "painkiller", name: "Obat Pereda Nyeri", price_cents: 750000, max_qty: 15, desc: "Mengurangi efek pusing & sakit sementara.", ems_only: false },
    { id: "splint", name: "Penyangga Tulang (Splint)", price_cents: 1200000, max_qty: 10, desc: "Menstabilkan patah tulang kaki/lengan.", ems_only: false },
    { id: "defib", name: "Kit Resusitasi EMS", price_cents: 2500000, max_qty: 5, desc: "Khusus Paramedis: memulihkan warga kritis/pingsan.", ems_only: true }
  ];

  var MECHANIC_RECIPES = [
    { id: "repair_engine", name: "Perbaikan Mesin Total", cat: "service", price_cents: 2500000, sec: 4, desc: "Mengembalikan kesehatan mesin kendaraan ke 100%." },
    { id: "repair_body", name: "Ketok Magic & Bodi", cat: "service", price_cents: 1800000, sec: 3, desc: "Memperbaiki penyok, pintu, dan lampu kendaraan." },
    { id: "tire_patch", name: "Tambal & Ganti Ban", cat: "service", price_cents: 1000000, sec: 2, desc: "Memperbaiki keempat ban kendaraan yang bocor." },
    { id: "oil_lube", name: "Ganti Oli & Tune Ringan", cat: "service", price_cents: 1200000, sec: 3, desc: "Meningkatkan efisiensi BBM dan kehalusan mesin." },
    { id: "refill_fuel", name: "Isi Bensin Darurat (40L)", cat: "service", price_cents: 800000, sec: 2, desc: "Mengisi tangki BBM kendaraan hingga penuh." }
  ];

  var TUNE_ENGINE_DATA = {
    cars: [
      { id: "stock", name: "Mesin Standar Pabrik", desc: "Konfigurasi asli pabrikan.", mult: 1.0 },
      { id: "street", name: "Street Performance", desc: "Akselerasi responsif untuk harian.", mult: 1.15 },
      { id: "sport", name: "Track Sport Spec", desc: "Top speed dan torsi tinggi.", mult: 1.3 },
      { id: "pro", name: "Pro Racing Twin-Turbo", desc: "Performa maksimal + respons boost.", mult: 1.5 }
    ],
    tiers: [
      { tier: 1, name: "Tahap C (Harian)", price_cents: 15000000 },
      { tier: 2, name: "Tahap B (Sport)", price_cents: 35000000 },
      { tier: 3, name: "Tahap A (Balap Pro)", price_cents: 75000000 }
    ]
  };

  var cachedParts = null;
  function loadTuneSlots(cb) {
    if (cachedParts) { cb(cachedParts); return; }
    fetch("rp-cars/parts/parts.json")
      .then(function (r) { return r.json(); })
      .then(function (data) {
        var raw = Array.isArray(data && data.parts) ? data.parts : [];
        var bySlot = {};
        var slotOrder = ["front_bumper", "rear_bumper", "splitter", "fenders", "sideskirt", "diffuser", "spoiler", "grille"];
        slotOrder.forEach(function (s) { bySlot[s] = []; });
        raw.forEach(function (p) {
          var s = String(p.slot || "splitter");
          if (!bySlot[s]) bySlot[s] = [];
          var mat = (p.material && p.material.finish) ? " · " + p.material.finish : "";
          bySlot[s].push({
            i: Number(p.id),
            n: (p.stem || s).replace(/_/g, " ") + " #" + p.id + mat,
            k: 1,
            b: 0,
            v: Array.isArray(p.models) && p.models.length ? p.models[0] : 0
          });
        });
        var slots = [];
        slotOrder.forEach(function (s) {
          if (bySlot[s] && bySlot[s].length) {
            slots.push({ s: s, p: bySlot[s] });
          }
        });
        // Add all 136 Aurion rims mapped cleanly to SA-MP wheel IDs
        var wheelParts = RIM_IDS.map(function (rid, idx) {
          var sampWheel = SAMP_WHEEL_POOL[idx % SAMP_WHEEL_POOL.length];
          return { i: rid, n: "Velg Aurion #" + rid, k: 1, b: (idx % 4) + 1, v: sampWheel };
        });
        slots.push({ s: "wheels", p: wheelParts });
        cachedParts = { brands: ["Aurion", "RocketBunny", "LibertyWalk", "Voltex"], slots: slots };
        cb(cachedParts);
      })
      .catch(function () {
        var wheelParts = RIM_IDS.map(function (rid, idx) {
          return { i: rid, n: "Velg Aurion #" + rid, k: 1, b: (idx % 4) + 1, v: SAMP_WHEEL_POOL[idx % SAMP_WHEEL_POOL.length] };
        });
        cachedParts = { brands: ["Aurion", "RocketBunny", "LibertyWalk", "Voltex"], slots: [{ s: "wheels", p: wheelParts }] };
        cb(cachedParts);
      });
  }

  var JOB_DEFAULTS = {
    fisherman: {
      rank: 1, rn: "Pemancing Pemula", jxp: 20, nx: 100, nn: "Nelayan Terampil", pct: 20, max: false,
      bc: 0, boat: true, hired: true, cash: 0,
      detail_title: "Dermaga Nelayan Santa Maria",
      detail_body: "Sewa atau gunakan perahu nelayan, lempar kail di laut dalam, dan jual hasil tangkapan segar di pasar ikan.",
      blist: [
        { id: "tuna", name: "Tuna Sirip Biru", price_cents: 4500000, weight: 8 },
        { id: "snapper", name: "Kakap Merah", price_cents: 2200000, weight: 4 },
        { id: "lobster", name: "Lobster Mutiara", price_cents: 5800000, weight: 3 },
        { id: "mackerel", name: "Tenggiri Segar", price_cents: 1500000, weight: 2 }
      ]
    },
    miner: {
      rank: 1, rn: "Penambang Pemula", jxp: 15, nx: 100, nn: "Penambang Senior", pct: 15, max: false,
      bc: 0, hired: true, cash: 0,
      detail_title: "Tambang Batu & Mineral Hunter Quarry",
      detail_body: "Gali bijih besi, batu bara, dan kristal di area tambang, lalu olah di stasiun peleburan.",
      out: [{ id: "iron", name: "Bijih Besi", price_cents: 1800000 }, { id: "coal", name: "Batu Bara", price_cents: 1200000 }, { id: "gold", name: "Bongkahan Emas", price_cents: 6500000 }]
    },
    lumber: {
      rank: 1, rn: "Penebang Pemula", jxp: 10, nx: 100, nn: "Mandor Hutan", pct: 10, max: false,
      bc: 0, hired: true, cash: 0,
      detail_title: "Kamp Penebangan Kayu Shady Creeks",
      detail_body: "Tebang pohon pinus dewasa menggunakan gergaji mesin lalu kirim balok kayu ke Sawmill untuk diolah."
    },
    mill: {
      op: "open", phase: "cut", planks: 0, pass: 1, passes: 3, amp: 0.4, dust: 0, prog: 0, q: 95
    },
    farm: {
      rank: 1, rn: "Petani Pemula", jxp: 25, nx: 100, nn: "Agronomis", pct: 25, max: false,
      bc: 0, fert: 5, hired: true, cash: 0,
      detail_title: "Ladang Pertanian Blueberry Acres",
      detail_body: "Tanam benih gandum, jagung, dan kubis. Siram & beri pupuk lalu panen saat matang."
    },
    ranch: {
      rank: 1, rn: "Peternak Pemula", jxp: 20, nx: 100, nn: "Kepala Peternakan", pct: 20, max: false,
      bc: 0, hay_n: 4, hired: true, cash: 0,
      detail_title: "Peternakan Sapi & Domba Red County",
      detail_body: "Beri pakan jerami ke ternak, perah susu sapi segar, dan antar produk ternak ke kota."
    },
    courier: {
      rank: "Level 1", rating: "4.9", note: "Ambil kontrak pengiriman paket kota dengan bayaran cepat.",
      offers: [
        { id: "c1", title: "Paket Ekspres Pusat Kota", dist: "1.4 km", pay_cents: 3500000, exp: 25, from: "Gudang LS", to: "Market" },
        { id: "c2", title: "Dokumen Kilat Balai Kota", dist: "2.1 km", pay_cents: 4800000, exp: 35, from: "Gudang LS", to: "Balai Kota" },
        { id: "c3", title: "Barang Elektronik Vinewood", dist: "3.5 km", pay_cents: 7200000, exp: 55, from: "Tech Zone", to: "Vinewood" }
      ]
    },
    harbour: {
      bay: 1, port: "Pelabuhan Ocean Docks", shift: "Siang", mine: false,
      row: { id: "kontainer_1", title: "Bongkar Muat Kontainer A1", weight: "18 Ton", pay_cents: 8500000 },
      msg: "Pilih crane/forklift dan mulai shift pelabuhan."
    },
    bus: {
      op: "tick", cur: 0, can_respawn: true,
      buses: [
        { id: "r1", name: "Rute 1 · Terminal - Bandara LSIA - RS Pusat", stops: 8, pay_cents: 6500000 },
        { id: "r2", name: "Rute 2 · Terminal - Pershing - Dermaga Santa Maria", stops: 10, pay_cents: 8200000 },
        { id: "r3", name: "Rute 3 · Rute Lingkar Vinewood - Market", stops: 12, pay_cents: 9800000 }
      ]
    },
    trucker: {
      rate: "Rp 32.000/km", cab: true, active: null,
      tasks: [
        { id: "t1", title: "Angkut Logistik Pelabuhan -> Gudang Utama", dist: "2.8 km", cargo: "Elektronik", pay_cents: 9500000 },
        { id: "t2", title: "Pasokan BBM SPBU Idlewood", dist: "3.4 km", cargo: "Tangki Bahan Bakar", pay_cents: 12500000 },
        { id: "t3", title: "Kontainer Ekspor Bandara LSIA", dist: "4.6 km", cargo: "Sparepart Mesin", pay_cents: 15500000 }
      ]
    },
    sweeper: {
      idx: 0, loading: false, in_vehicle: true, refresh_left: 3,
      id: "sw1", name: "Rute Kebersihan Pershing & Market", length_m: 1450, pay_cents: 4500000, exp: 30, est_min: 4,
      points: [{ x: 1480, y: -1740 }, { x: 1320, y: -1680 }, { x: 1180, y: -1580 }, { x: 1420, y: -1620 }]
    },
    shipper: {
      slots_max: 4, slots_used: 0, count_max: 4, active: false, can_add: true,
      offers: [
        { id: "s1", title: "Ekspedisi Kargo Laut Selatan", crates: 3, pay_cents: 11000000 },
        { id: "s2", title: "Distribusi Bahan Pangan", crates: 2, pay_cents: 7500000 }
      ],
      claimed: []
    }
  };

  var ID_LOC = {
    lang: "id",
    close: "Tutup",
    aria_close: "Tutup",
    hold_hint: "Tahan untuk konfirmasi",
    meter_cash: "Tunai",
    doc_title: "Panel Xyron",
    backfire_badge: "Knalpot Bumerang",
    slot_front_bumper: "Bumper Depan",
    slot_rear_bumper: "Bumper Belakang",
    slot_splitter: "Splitter",
    slot_fenders: "Fender",
    slot_sideskirt: "Side Skirt",
    slot_diffuser: "Diffuser",
    slot_spoiler: "Spoiler",
    slot_grille: "Grille",
    pane_rims: "Velg (136 Desain)",
    pane_backfire: "Knalpot Bumerang"
  };

  w.XyronAurionCatalogs = {
    RIM_IDS: RIM_IDS,
    SAMP_WHEEL_POOL: SAMP_WHEEL_POOL,
    PAINT_SWATCHES: PAINT_SWATCHES,
    DEALER_CARS: DEALER_CARS,
    CLOTHES_SKINS: CLOTHES_SKINS,
    FURNITURE_ROWS: FURNITURE_ROWS,
    ARMORY_WEAPONS: ARMORY_WEAPONS,
    ARMORY_AMMOS: ARMORY_AMMOS,
    PHARMACY_GOODS: PHARMACY_GOODS,
    MECHANIC_RECIPES: MECHANIC_RECIPES,
    TUNE_ENGINE_DATA: TUNE_ENGINE_DATA,
    JOB_DEFAULTS: JOB_DEFAULTS,
    ID_LOC: ID_LOC,
    loadTuneSlots: loadTuneSlots
  };
})(window);
