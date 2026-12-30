/* === Xyron RP Phone Addons (Pure In-Phone State & Service Engine) === */
(() => {
    'use strict';

    const EV = {
        PHONE_SYNC: 3,
        GPS_SET: 6,
        NEARBY_PLAYERS: 13,
        BANK_DATA: 15,
        BANK_ACTION: 16,
        TAXI_ORDER: 17,
        TAXI_LIST: 18,
        TAXI_ACTION: 19,
        TAXI_DUTY: 20,
        TWT_FEED: 21,
        TWT_POST: 22,
        AIRDROP: 23,
        DATA_SYNC: 26,
        DATA_TICK: 27,
        DATA_DENIED: 28,
        FACTION_SYNC: 29,
        ATM_OPEN: 30,
        GOJEK_ACTION: 31,
        DATA_WIFI: 32,
        CALL_ACTION: 33,
        CHAT_SEND: 34,
        PUSH_NOTIFY: 39,
        WORLD_SYNC: 40,
        GROUP_CHAT: 41
    };

    const state = {
        dataKb: 512000,
        maxKb: 512000,
        wifi: false,
        wifiToggle: false,
        usedToday: 0,
        usage: { wa: 0, x: 0, yt: 0, gojek: 0, bank: 0, gps: 0, call: 0, vc: 0 },
        wibOffsetSec: 7 * 3600,
        hasWibSync: false,
        weather: 'Cerah',
        nextWeather: 'Berawan',
        zoneType: 'normal',
        zoneName: 'Los Santos',
        groupMessages: [],
        faction: { factionName: 'Warga', duty: false },
        callActive: false,
        callIsVideo: false,
        callSec: 0,
        callTimer: null,
        ytPlaying: false,
        ytTickTimer: null,
        ytPlayer: null
    };

    function bridge() {
        return window.Android || window.samp || window.XyronBridge || null;
    }

    function sendPkt(evId, obj) {
        try {
            const b = bridge();
            if (b && typeof b.sendCustomPacketJson === 'function') {
                b.sendCustomPacketJson(evId, JSON.stringify(obj || {}));
            }
        } catch (_) {}
    }

    function callBridge(method, ...args) {
        try {
            const b = bridge();
            if (b && typeof b[method] === 'function') {
                return b[method](...args);
            }
        } catch (_) {}
        return null;
    }

    function fmtQuota(kb) {
        const n = Math.max(0, Number(kb) || 0);
        if (n >= 1048576) return (n / 1048576).toFixed(1) + ' GB';
        if (n >= 1024) return (n / 1024).toFixed(1) + ' MB';
        return n + ' KB';
    }

    function getWibClockStr() {
        const nowSec = Math.floor(Date.now() / 1000);
        const wibTs = state.hasWibSync ? (nowSec + state.wibOffsetSec) : (nowSec + 7 * 3600);
        const h = Math.floor(wibTs / 3600) % 24;
        const m = Math.floor(wibTs / 60) % 60;
        return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0') + ' WIB';
    }

    function playShutterSound() {
        try {
            const AudioCtx = window.AudioContext || window.webkitAudioContext;
            if (!AudioCtx) return;
            const ac = new AudioCtx();
            const osc = ac.createOscillator();
            const g = ac.createGain();
            osc.type = 'triangle';
            osc.frequency.setValueAtTime(920, ac.currentTime);
            osc.frequency.exponentialRampToValueAtTime(140, ac.currentTime + 0.08);
            g.gain.setValueAtTime(0.18, ac.currentTime);
            g.gain.exponentialRampToValueAtTime(0.001, ac.currentTime + 0.09);
            osc.connect(g);
            g.connect(ac.destination);
            osc.start();
            osc.stop(ac.currentTime + 0.1);
        } catch (_) {}
    }

    function ensureYouTubeApi(cb) {
        if (window.YT && window.YT.Player) {
            cb();
            return;
        }
        const prev = window.onYouTubeIframeAPIReady;
        window.onYouTubeIframeAPIReady = () => {
            if (typeof prev === 'function') prev();
            cb();
        };
        if (!document.getElementById('xy-yt-api-script')) {
            const sc = document.createElement('script');
            sc.id = 'xy-yt-api-script';
            sc.src = 'https://www.youtube.com/iframe_api';
            document.head.appendChild(sc);
        }
    }

    function requireInternet(appKey) {
        if (appKey === 'camera' || appKey === 'airdrop') return true;
        if (state.wifi || state.dataKb > 0) return true;
        if (typeof window.showPhoneToast === 'function') {
            window.showPhoneToast('Kuota internet habis! Aktifkan WiFi atau beli data di Tech Zone.');
        }
        return false;
    }

    function startCall(isVideo, targetNum) {
        if (!requireInternet(isVideo ? 'vc' : 'call')) return;
        state.callActive = true;
        state.callIsVideo = !!isVideo;
        state.callSec = 0;
        sendPkt(EV.CALL_ACTION, { action: isVideo ? 'video' : 'start', target: targetNum || -1 });
        if (state.callTimer) clearInterval(state.callTimer);
        state.callTimer = setInterval(() => {
            state.callSec++;
            if (typeof window.updatePhoneCallTimer === 'function') {
                window.updatePhoneCallTimer(state.callSec);
            }
        }, 1000);
    }

    function endCall() {
        state.callActive = false;
        if (state.callTimer) {
            clearInterval(state.callTimer);
            state.callTimer = null;
        }
        sendPkt(EV.CALL_ACTION, { action: 'end' });
        if (typeof window.onPhoneCallEnded === 'function') {
            window.onPhoneCallEnded();
        }
    }

    // Cooperative Server Packet Handler hook
    const prevHandler = window.XyronOnServerPacket;
    window.XyronOnServerPacket = function(raw) {
        if (typeof prevHandler === 'function') {
            try { prevHandler(raw); } catch (_) {}
        }
        try {
            const p = typeof raw === 'string' ? JSON.parse(raw) : raw;
            if (!p || typeof p !== 'object') return;
            const evId = Number(p.eventId);
            const d = p.data || {};

            if (evId === EV.DATA_SYNC) {
                state.dataKb = Number(d.dataKb ?? state.dataKb);
                state.maxKb = Math.max(1, Number(d.maxKb ?? state.maxKb));
                state.wifi = !!d.wifi;
                state.wifiToggle = !!d.wifiToggle;
                state.usedToday = Number(d.usedToday || 0);
                if (d.usage) Object.assign(state.usage, d.usage);
                if (typeof window.onPhoneDataSync === 'function') {
                    window.onPhoneDataSync(state);
                }
            } else if (evId === EV.DATA_DENIED) {
                if (typeof window.showPhoneToast === 'function') {
                    window.showPhoneToast('Sisa kuota internet Anda habis! Beli di Tech Zone.');
                }
            } else if (evId === EV.WORLD_SYNC) {
                state.weather = d.weather || state.weather;
                state.nextWeather = d.nextWeather || state.nextWeather;
                state.zoneType = d.zoneType || 'normal';
                state.zoneName = d.zoneName || 'Los Santos';
                if (typeof d.wibTs === 'number') {
                    state.wibOffsetSec = d.wibTs - Math.floor(Date.now() / 1000);
                    state.hasWibSync = true;
                }
                if (typeof window.onPhoneWorldSync === 'function') {
                    window.onPhoneWorldSync(state);
                }
            } else if (evId === EV.PHONE_SYNC && typeof d.serverTs === 'number') {
                state.wibOffsetSec = d.serverTs - Math.floor(Date.now() / 1000);
                state.hasWibSync = true;
            } else if (evId === EV.PUSH_NOTIFY) {
                if (typeof window.showPhoneToast === 'function') {
                    window.showPhoneToast((d.title ? d.title + ': ' : '') + (d.body || ''));
                }
            } else if (evId === EV.GROUP_CHAT) {
                if (Array.isArray(d.messages)) {
                    state.groupMessages = d.messages;
                } else if (d.new) {
                    state.groupMessages.unshift(d.new);
                    if (state.groupMessages.length > 30) state.groupMessages.length = 30;
                }
                if (typeof window.onPhoneGroupChatSync === 'function') {
                    window.onPhoneGroupChatSync(state.groupMessages);
                }
            } else if (evId === EV.CALL_ACTION && d.action === 'ended') {
                endCall();
                if (typeof window.showPhoneToast === 'function') {
                    window.showPhoneToast(d.reason === 'kuota_habis' ? 'Panggilan berakhir: Kuota habis.' : 'Panggilan berakhir.');
                }
            }
        } catch (_) {}
    };

    // Export cleanly to window without polluting document.body
    window.XyronPhone = {
        EV,
        state,
        fmtQuota,
        getWibClockStr,
        playShutterSound,
        ensureYouTubeApi,
        requireInternet,
        startCall,
        endCall,
        sendPkt,
        callBridge
    };
})();
