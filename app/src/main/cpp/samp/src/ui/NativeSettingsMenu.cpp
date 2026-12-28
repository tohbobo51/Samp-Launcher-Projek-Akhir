#include "NativeSettingsMenu.h"

#include <algorithm>
#include <cstdio>

#include "NativeChatBox.h"
#include "NativeRadarCrosshair.h"
#include "NativeScoreboard.h"
#include "audiostream.h"
#include "game/game.h"
#include "java/jniutil.h"
#include "main.h"
#include "net/netgame.h"
#include "settings.h"
#include "vendor/bass/bass.h"

extern CGame* pGame;
extern CNetGame* pNetGame;
extern CSettings* pSettings;
extern CJavaWrapper* pJavaWrapper;
extern CAudioStream* pAudioStream;
extern bool g_bHudMapEnabled;
extern "C" void XyronApplyNativeRenderRuntimeSettings(int renderDistance, bool shadowsEnabled, bool effectsEnabled);

namespace {
constexpr int kTouchPop = 1;
constexpr int kTouchPush = 2;
constexpr int kTouchMove = 3;

constexpr ImU32 kBackdropDim = IM_COL32(0, 0, 0, 88);
constexpr ImU32 kPanelBg = IM_COL32(10, 14, 20, 218);
constexpr ImU32 kPanelBorder = IM_COL32(255, 255, 255, 38);
constexpr ImU32 kTabBarBg = IM_COL32(16, 20, 28, 238);
constexpr ImU32 kTabActiveBg = IM_COL32(246, 248, 252, 250);
constexpr ImU32 kTabActiveText = IM_COL32(14, 18, 26, 255);
constexpr ImU32 kTabText = IM_COL32(205, 212, 224, 220);
constexpr ImU32 kRowDivider = IM_COL32(255, 255, 255, 18);
constexpr ImU32 kRowHighlight = IM_COL32(255, 255, 255, 14);
constexpr ImU32 kTextPrimary = IM_COL32(245, 247, 250, 255);
constexpr ImU32 kTextMuted = IM_COL32(175, 185, 202, 220);
constexpr ImU32 kAccentBlue = IM_COL32(45, 165, 255, 255);
constexpr ImU32 kAccentBlueSoft = IM_COL32(45, 165, 255, 45);
constexpr ImU32 kDangerRed = IM_COL32(235, 76, 76, 235);
constexpr ImU32 kDangerRedBg = IM_COL32(235, 76, 76, 48);
constexpr ImU32 kSliderTrack = IM_COL32(255, 255, 255, 55);

const char* TabLabel(NativeSettingsMenu::Tab tab) {
    switch (tab) {
        case NativeSettingsMenu::TabMap: return "PETA";
        case NativeSettingsMenu::TabControls: return "KONTROL";
        case NativeSettingsMenu::TabGame: return "GAME";
        case NativeSettingsMenu::TabAudio: return "AUDIO";
        case NativeSettingsMenu::TabSettings: return "PENGATURAN";
        case NativeSettingsMenu::TabExit: return "KELUAR";
        default: return "";
    }
}

const char* SectionTitle(NativeSettingsMenu::Tab tab) {
    switch (tab) {
        case NativeSettingsMenu::TabMap: return "Peta";
        case NativeSettingsMenu::TabControls: return "Kontrol";
        case NativeSettingsMenu::TabGame: return "Game";
        case NativeSettingsMenu::TabAudio: return "Audio";
        case NativeSettingsMenu::TabSettings: return "Grafis";
        case NativeSettingsMenu::TabExit: return "Keluar";
        default: return "";
    }
}

const char* OnOffLabel(bool enabled) {
    return enabled ? "Aktif" : "Nonaktif";
}

const char* ZoomLabel(int zoomMode) {
    switch (zoomMode) {
        case 0: return "Dekat";
        case 2: return "Jauh";
        default: return "Normal";
    }
}

const char* ChatSizeLabel(int scaleMode) {
    switch (scaleMode) {
        case 0: return "Kecil";
        case 2: return "Besar";
        default: return "Normal";
    }
}

bool PointInRect(float x, float y, const ImVec2& min, const ImVec2& max) {
    return x >= min.x && x <= max.x && y >= min.y && y <= max.y;
}

void DrawSliderControl(ImDrawList* draw, float left, float right, float centerY,
                       float fraction, float scale) {
    fraction = std::clamp(fraction, 0.0f, 1.0f);
    const float trackH = 4.0f * scale;
    const float fillX = left + (right - left) * fraction;
    draw->AddRectFilled(
            ImVec2(left, centerY - trackH * 0.5f),
            ImVec2(right, centerY + trackH * 0.5f),
            kSliderTrack,
            trackH * 0.5f);
    draw->AddRectFilled(
            ImVec2(left, centerY - trackH * 0.5f),
            ImVec2(fillX, centerY + trackH * 0.5f),
            kAccentBlue,
            trackH * 0.5f);
    const float thumbW = 9.0f * scale;
    const float thumbH = 18.0f * scale;
    draw->AddRectFilled(
            ImVec2(fillX - thumbW * 0.5f, centerY - thumbH * 0.5f),
            ImVec2(fillX + thumbW * 0.5f, centerY + thumbH * 0.5f),
            kAccentBlue,
            2.5f * scale);
}

int CycleFpsLimit(int current) {
    if (current < 45) return 60;
    if (current < 75) return 90;
    if (current < 105) return 120;
    return 30;
}
}  // namespace

void NativeSettingsMenu::SetOpen(bool open) {
    m_open = open;
    m_draggingSliderRow = -1;
    if (open && pNetGame && pNetGame->m_pNetSet) {
        m_showNameTags = pNetGame->m_pNetSet->bShowNameTags;
    }
}

void NativeSettingsMenu::Toggle() {
    SetOpen(!m_open);
}

void NativeSettingsMenu::OpenToTab(Tab tab) {
    m_activeTab = tab;
    SetOpen(true);
}

NativeSettingsMenu::Layout NativeSettingsMenu::ComputeLayout(const ImVec2& displaySize) const {
    Layout layout{};
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    layout.scale = scale;

    const float panelWidth = std::clamp(displaySize.x * 0.78f, 680.0f * scale, 1340.0f * scale);
    const float left = (displaySize.x - panelWidth) * 0.5f;
    const float titleTop = 26.0f * scale;
    const float tabTop = titleTop + 46.0f * scale;
    const float tabH = 50.0f * scale;
    const float rowH = 56.0f * scale;
    const float bodyTop = tabTop + tabH + 14.0f * scale;
    const int rowCount = std::max(1, GetRowCount(m_activeTab));
    const float bodyH = (m_activeTab == TabExit)
            ? (180.0f * scale)
            : (static_cast<float>(rowCount) * rowH + 16.0f * scale);

    layout.panelMin = ImVec2(left, titleTop);
    layout.panelMax = ImVec2(left + panelWidth, bodyTop + bodyH);

    const float closeSize = 36.0f * scale;
    layout.closeMin = ImVec2(layout.panelMax.x - closeSize, titleTop + 2.0f * scale);
    layout.closeMax = ImVec2(layout.panelMax.x, titleTop + 2.0f * scale + closeSize);

    layout.tabTop = tabTop;
    layout.tabBottom = tabTop + tabH;
    layout.tabWidth = panelWidth / static_cast<float>(TabCount);

    layout.bodyTop = bodyTop;
    layout.rowHeight = rowH;
    layout.rowLeft = left + panelWidth * 0.24f;
    layout.rowRight = layout.panelMax.x;
    layout.sliderRight = layout.rowRight - 28.0f * scale;
    layout.sliderLeft = layout.sliderRight - std::min(220.0f * scale, (layout.rowRight - layout.rowLeft) * 0.32f);
    return layout;
}

int NativeSettingsMenu::GetRowCount(Tab tab) const {
    switch (tab) {
        case TabMap: return 5;
        case TabControls: return 4;
        case TabGame: return 5;
        case TabAudio: return 2;
        case TabSettings: return 7;
        case TabExit: return 2;
        default: return 0;
    }
}

void NativeSettingsMenu::ApplySliderValue(Tab tab, int rowIndex, float fraction,
                                          NativeRadarCrosshair&, NativeChatBox&) {
    fraction = std::clamp(fraction, 0.0f, 1.0f);
    if (tab == TabAudio && rowIndex == 1) {
        m_audioVolume = static_cast<int>(fraction * 100.0f + 0.5f);
        m_audioStreamEnabled = m_audioVolume > 0;
        BASS_SetConfig(5, static_cast<DWORD>(m_audioVolume * 100));
        return;
    }
    if (tab == TabSettings && rowIndex == 0) {
        m_renderDistance = 30 + static_cast<int>(fraction * 130.0f + 0.5f);
        XyronApplyNativeRenderRuntimeSettings(m_renderDistance, true, m_effectsEnabled);
    }
}

void NativeSettingsMenu::ActivateRow(Tab tab, int rowIndex,
                                     NativeRadarCrosshair& radar,
                                     NativeChatBox& chat,
                                     NativeScoreboard& scoreboard) {
    switch (tab) {
        case TabMap:
            if (rowIndex == 0) {
                g_bHudMapEnabled = !g_bHudMapEnabled;
            } else if (rowIndex == 1) {
                SetOpen(false);
                radar.SetLargeMapOpen(true);
            } else if (rowIndex == 2) {
                radar.SetNorthUp(!radar.IsNorthUp());
            } else if (rowIndex == 3) {
                radar.SetZoomMode((radar.GetZoomMode() + 1) % 3);
            } else if (rowIndex == 4) {
                radar.ClearWaypoint();
            }
            break;

        case TabControls:
            if (rowIndex == 0 && pSettings) {
                pSettings->Get().bAutoAim = !pSettings->Get().bAutoAim;
            } else if (rowIndex == 1) {
                chat.ToggleVisible();
            } else if (rowIndex == 2) {
                chat.SetFontScaleMode((chat.GetFontScaleMode() + 1) % 3);
            } else if (rowIndex == 3) {
                SetOpen(false);
                chat.SetVisible(true);
                chat.RequestOpenKeyboard();
            }
            break;

        case TabGame:
            if (rowIndex == 0) {
                chat.ToggleVisible();
            } else if (rowIndex == 1 && pSettings) {
                pSettings->Get().iFirstPerson = !pSettings->Get().iFirstPerson;
            } else if (rowIndex == 2) {
                m_hudVisible = !m_hudVisible;
                if (pGame) pGame->DisplayHUD(m_hudVisible);
            } else if (rowIndex == 3) {
                m_showNameTags = !m_showNameTags;
                if (pNetGame && pNetGame->m_pNetSet) {
                    pNetGame->m_pNetSet->bShowNameTags = m_showNameTags;
                }
            } else if (rowIndex == 4) {
                SetOpen(false);
                scoreboard.Toggle();
            }
            break;

        case TabAudio:
            if (rowIndex == 0) {
                m_audioStreamEnabled = !m_audioStreamEnabled;
                BASS_SetConfig(5, m_audioStreamEnabled ? static_cast<DWORD>(std::max(10, m_audioVolume) * 100) : 0);
                if (!m_audioStreamEnabled && pAudioStream) {
                    pAudioStream->Stop(false);
                }
            }
            break;

        case TabSettings:
            if (rowIndex == 1 && pSettings) {
                pSettings->Get().iFPSCount = CycleFpsLimit(pSettings->Get().iFPSCount);
            } else if (rowIndex == 2 && pSettings) {
                pSettings->Get().iFPSCounter = !pSettings->Get().iFPSCounter;
            } else if (rowIndex == 3) {
                m_effectsEnabled = !m_effectsEnabled;
                XyronApplyNativeRenderRuntimeSettings(m_renderDistance, true, m_effectsEnabled);
            } else if (rowIndex == 4 && pSettings) {
                pSettings->Get().iSkyBox = !pSettings->Get().iSkyBox;
            } else if (rowIndex == 5 && pSettings) {
                pSettings->Get().iSnow = !pSettings->Get().iSnow;
            } else if (rowIndex == 6) {
                m_renderDistance = 80;
                m_effectsEnabled = true;
                m_audioStreamEnabled = true;
                m_audioVolume = 50;
                g_bHudMapEnabled = true;
                radar.SetNorthUp(false);
                radar.SetZoomMode(1);
                chat.SetVisible(true);
                chat.SetFontScaleMode(1);
                if (pSettings) {
                    pSettings->Get().iFPSCount = 60;
                    pSettings->Get().iFPSCounter = true;
                    pSettings->Get().iSkyBox = false;
                    pSettings->Get().iSnow = false;
                }
                BASS_SetConfig(5, 5000);
                XyronApplyNativeRenderRuntimeSettings(m_renderDistance, true, m_effectsEnabled);
            }
            break;

        case TabExit:
            if (rowIndex == 0) {
                SetOpen(false);
            } else if (rowIndex == 1) {
                if (pGame) pGame->bIsGameExiting = true;
                if (pJavaWrapper) {
                    pJavaWrapper->exitGame();
                }
            }
            break;

        default:
            break;
    }
}

void NativeSettingsMenu::Render(ImDrawList* draw, const ImVec2& displaySize,
                                NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard&) {
    if (!m_open || !draw) return;
    ImFont* font = ImGui::GetFont();
    if (!font) return;

    m_lastDisplaySize = displaySize;
    m_hasLayout = true;
    const Layout layout = ComputeLayout(displaySize);
    const float s = layout.scale;

    // Latar redup tipis di belakang panel agar tampilan tetap terlihat jelas seperti contoh
    draw->AddRectFilled(ImVec2(0.0f, 0.0f), displaySize, kBackdropDim);

    // Judul kiri atas
    const float titleFontSize = 26.0f * s;
    draw->AddText(font, titleFontSize, ImVec2(layout.panelMin.x + 2.0f * s, layout.panelMin.y + 8.0f * s),
                  kTextPrimary, "Xyron Roleplay");

    // Tombol tutup (X) kanan atas
    draw->AddRectFilled(layout.closeMin, layout.closeMax, IM_COL32(18, 24, 34, 210), 8.0f * s);
    draw->AddRect(layout.closeMin, layout.closeMax, IM_COL32(255, 255, 255, 70), 8.0f * s, 0, 1.2f * s);
    const float padX = 11.0f * s;
    draw->AddLine(ImVec2(layout.closeMin.x + padX, layout.closeMin.y + padX),
                  ImVec2(layout.closeMax.x - padX, layout.closeMax.y - padX),
                  kTextPrimary, 2.0f * s);
    draw->AddLine(ImVec2(layout.closeMax.x - padX, layout.closeMin.y + padX),
                  ImVec2(layout.closeMin.x + padX, layout.closeMax.y - padX),
                  kTextPrimary, 2.0f * s);

    // Tab bar horizontal (aktif = putih solid seperti screenshot referensi)
    draw->AddRectFilled(ImVec2(layout.panelMin.x, layout.tabTop),
                        ImVec2(layout.panelMax.x, layout.tabBottom),
                        kTabBarBg, 4.0f * s);
    const float tabFontSize = 15.0f * s;
    for (int i = 0; i < TabCount; ++i) {
        const float tx1 = layout.panelMin.x + layout.tabWidth * static_cast<float>(i);
        const float tx2 = tx1 + layout.tabWidth;
        const bool isActive = (i == static_cast<int>(m_activeTab));
        if (isActive) {
            draw->AddRectFilled(ImVec2(tx1, layout.tabTop), ImVec2(tx2, layout.tabBottom), kTabActiveBg, 3.0f * s);
        }
        const char* label = TabLabel(static_cast<Tab>(i));
        const ImVec2 sz = font->CalcTextSizeA(tabFontSize, 500.0f, 0.0f, label);
        draw->AddText(font, tabFontSize,
                      ImVec2((tx1 + tx2 - sz.x) * 0.5f, (layout.tabTop + layout.tabBottom - sz.y) * 0.5f),
                      isActive ? kTabActiveText : kTabText, label);
    }

    // Panel isi pengaturan
    const ImVec2 bodyMin(layout.panelMin.x, layout.bodyTop);
    const ImVec2 bodyMax(layout.panelMax.x, layout.panelMax.y);
    draw->AddRectFilled(bodyMin, bodyMax, kPanelBg, 4.0f * s);
    draw->AddRect(bodyMin, bodyMax, kPanelBorder, 4.0f * s, 0, 1.0f * s);

    // Kolom kategori kiri (kotak putih bersih seperti screenshot referensi)
    const float sectionH = 44.0f * s;
    draw->AddRectFilled(bodyMin, ImVec2(layout.rowLeft, bodyMin.y + sectionH), IM_COL32(246, 248, 252, 235));
    const float sectionFontSize = 17.0f * s;
    const char* secLabel = SectionTitle(m_activeTab);
    const ImVec2 secSz = font->CalcTextSizeA(sectionFontSize, 400.0f, 0.0f, secLabel);
    draw->AddText(font, sectionFontSize,
                  ImVec2(bodyMin.x + 18.0f * s, bodyMin.y + (sectionH - secSz.y) * 0.5f),
                  kTabActiveText, secLabel);

    const float labelFontSize = 16.5f * s;
    const float valueFontSize = 16.0f * s;

    if (m_activeTab == TabExit) {
        const char* prompt = "Keluar dari Xyron Roleplay sekarang?";
        const ImVec2 psz = font->CalcTextSizeA(20.0f * s, 1000.0f, 0.0f, prompt);
        const float cx = (layout.rowLeft + layout.rowRight) * 0.5f;
        draw->AddText(font, 20.0f * s, ImVec2(cx - psz.x * 0.5f, layout.bodyTop + 34.0f * s), kTextPrimary, prompt);

        const float btnW = 190.0f * s;
        const float btnH = 46.0f * s;
        const float btnY = layout.bodyTop + 98.0f * s;
        const ImVec2 cancelMin(cx - btnW - 14.0f * s, btnY);
        const ImVec2 cancelMax(cx - 14.0f * s, btnY + btnH);
        const ImVec2 exitMin(cx + 14.0f * s, btnY);
        const ImVec2 exitMax(cx + btnW + 14.0f * s, btnY + btnH);

        draw->AddRectFilled(cancelMin, cancelMax, IM_COL32(255, 255, 255, 26), 6.0f * s);
        draw->AddRect(cancelMin, cancelMax, IM_COL32(255, 255, 255, 85), 6.0f * s, 0, 1.2f * s);
        const ImVec2 cSz = font->CalcTextSizeA(labelFontSize, 300.0f, 0.0f, "Batal");
        draw->AddText(font, labelFontSize,
                      ImVec2((cancelMin.x + cancelMax.x - cSz.x) * 0.5f, (cancelMin.y + cancelMax.y - cSz.y) * 0.5f),
                      kTextPrimary, "Batal");

        draw->AddRectFilled(exitMin, exitMax, kDangerRedBg, 6.0f * s);
        draw->AddRect(exitMin, exitMax, kDangerRed, 6.0f * s, 0, 1.4f * s);
        const ImVec2 eSz = font->CalcTextSizeA(labelFontSize, 300.0f, 0.0f, "Keluar Game");
        draw->AddText(font, labelFontSize,
                      ImVec2((exitMin.x + exitMax.x - eSz.x) * 0.5f, (exitMin.y + exitMax.y - eSz.y) * 0.5f),
                      kTextPrimary, "Keluar Game");
        return;
    }

    auto drawRow = [&](int rowIdx, const char* label, const char* value, bool isAction = false,
                       bool hasSlider = false, float sliderFrac = 0.0f) {
        const float y1 = layout.bodyTop + 8.0f * s + static_cast<float>(rowIdx) * layout.rowHeight;
        const float y2 = y1 + layout.rowHeight;
        const float midY = (y1 + y2) * 0.5f;
        if (m_draggingSliderRow == rowIdx) {
            draw->AddRectFilled(ImVec2(layout.rowLeft, y1), ImVec2(layout.rowRight, y2), kAccentBlueSoft);
        } else if (rowIdx % 2 == 1) {
            draw->AddRectFilled(ImVec2(layout.rowLeft, y1), ImVec2(layout.rowRight, y2), kRowHighlight);
        }
        if (rowIdx > 0) {
            draw->AddLine(ImVec2(layout.rowLeft + 16.0f * s, y1), ImVec2(layout.rowRight - 16.0f * s, y1), kRowDivider, 1.0f);
        }
        draw->AddText(font, labelFontSize, ImVec2(layout.rowLeft + 24.0f * s, midY - labelFontSize * 0.5f),
                      kTextPrimary, label);
        if (hasSlider) {
            DrawSliderControl(draw, layout.sliderLeft, layout.sliderRight, midY, sliderFrac, s);
            if (value && value[0] != '\0') {
                const ImVec2 vsz = font->CalcTextSizeA(valueFontSize, 300.0f, 0.0f, value);
                draw->AddText(font, valueFontSize,
                              ImVec2(layout.sliderLeft - vsz.x - 18.0f * s, midY - vsz.y * 0.5f),
                              kTextMuted, value);
            }
        } else if (value && value[0] != '\0') {
            const ImVec2 vsz = font->CalcTextSizeA(valueFontSize, 400.0f, 0.0f, value);
            draw->AddText(font, valueFontSize,
                          ImVec2(layout.rowRight - 28.0f * s - vsz.x, midY - vsz.y * 0.5f),
                          isAction ? kAccentBlue : kTextPrimary, value);
        }
    };

    char buf[64]{};
    switch (m_activeTab) {
        case TabMap:
            drawRow(0, "Tampilkan Minimap", OnOffLabel(g_bHudMapEnabled));
            drawRow(1, "Buka Peta Penuh", "Buka Peta", true);
            drawRow(2, "Rotasi Peta", radar.IsNorthUp() ? "Utara Tetap" : "Ikuti Kamera");
            drawRow(3, "Zoom Minimap", ZoomLabel(radar.GetZoomMode()));
            drawRow(4, "Tanda Waypoint", radar.HasWaypoint() ? "Hapus Tanda" : "Belum Ada", radar.HasWaypoint());
            break;

        case TabControls:
            drawRow(0, "Auto Aim", OnOffLabel(pSettings ? pSettings->Get().bAutoAim : false));
            drawRow(1, "Tampilkan Kotak Chat", OnOffLabel(chat.IsVisible()));
            drawRow(2, "Ukuran Teks Chat", ChatSizeLabel(chat.GetFontScaleMode()));
            drawRow(3, "Ketik Pesan Chat", "Buka Keyboard", true);
            break;

        case TabGame:
            drawRow(0, "Tampilkan Chat", OnOffLabel(chat.IsVisible()));
            drawRow(1, "Kamera First-Person", OnOffLabel(pSettings ? pSettings->Get().iFirstPerson : false));
            drawRow(2, "Tampilkan HUD Utama", OnOffLabel(m_hudVisible));
            drawRow(3, "Papan Nama Pemain", OnOffLabel(m_showNameTags));
            drawRow(4, "Daftar Pemain (Scoreboard)", "Lihat", true);
            break;

        case TabAudio:
            drawRow(0, "Audio Streaming / Radio", OnOffLabel(m_audioStreamEnabled));
            std::snprintf(buf, sizeof(buf), "%d%%", m_audioVolume);
            drawRow(1, "Volume Audio", buf, false, true, static_cast<float>(m_audioVolume) / 100.0f);
            break;

        case TabSettings:
            std::snprintf(buf, sizeof(buf), "%dm", m_renderDistance);
            drawRow(0, "Jarak Render", buf, false, true, static_cast<float>(m_renderDistance - 30) / 130.0f);
            std::snprintf(buf, sizeof(buf), "%d FPS", pSettings ? pSettings->Get().iFPSCount : 60);
            drawRow(1, "Batas FPS", buf);
            drawRow(2, "Tampilkan FPS", OnOffLabel(pSettings ? pSettings->Get().iFPSCounter : true));
            drawRow(3, "Efek Visual", OnOffLabel(m_effectsEnabled));
            drawRow(4, "SkyBox", OnOffLabel(pSettings ? pSettings->Get().iSkyBox : false));
            drawRow(5, "Efek Salju", OnOffLabel(pSettings ? pSettings->Get().iSnow : false));
            drawRow(6, "Kembalikan Default", "Reset", true);
            break;

        default:
            break;
    }
}

bool NativeSettingsMenu::OnTouchEvent(int type, int posX, int posY,
                                      NativeRadarCrosshair& radar,
                                      NativeChatBox& chat,
                                      NativeScoreboard& scoreboard) {
    if (!m_open || !m_hasLayout) return false;

    const float fx = static_cast<float>(posX);
    const float fy = static_cast<float>(posY);
    const Layout layout = ComputeLayout(m_lastDisplaySize);
    const float s = layout.scale;

    if (m_draggingSliderRow >= 0) {
        const float frac = (fx - layout.sliderLeft) / std::max(1.0f, layout.sliderRight - layout.sliderLeft);
        if (type == kTouchMove || type == kTouchPush) {
            ApplySliderValue(m_activeTab, m_draggingSliderRow, frac, radar, chat);
            return true;
        }
        if (type == kTouchPop) {
            ApplySliderValue(m_activeTab, m_draggingSliderRow, frac, radar, chat);
            m_draggingSliderRow = -1;
            return true;
        }
    }

    if (type != kTouchPush) {
        return true;
    }

    // Close button (X)
    if (PointInRect(fx, fy, ImVec2(layout.closeMin.x - 8.0f * s, layout.closeMin.y - 8.0f * s),
                    ImVec2(layout.closeMax.x + 8.0f * s, layout.closeMax.y + 8.0f * s))) {
        SetOpen(false);
        return true;
    }

    // Tab strip
    if (fy >= layout.tabTop && fy <= layout.tabBottom &&
        fx >= layout.panelMin.x && fx <= layout.panelMax.x) {
        const int tabIdx = std::clamp(static_cast<int>((fx - layout.panelMin.x) / layout.tabWidth), 0, TabCount - 1);
        m_activeTab = static_cast<Tab>(tabIdx);
        m_draggingSliderRow = -1;
        return true;
    }

    // Tap outside panel closes menu
    if (!PointInRect(fx, fy, layout.panelMin, layout.panelMax)) {
        SetOpen(false);
        return true;
    }

    // Exit confirmation buttons
    if (m_activeTab == TabExit) {
        const float cx = (layout.rowLeft + layout.rowRight) * 0.5f;
        const float btnW = 190.0f * s;
        const float btnH = 46.0f * s;
        const float btnY = layout.bodyTop + 98.0f * s;
        if (PointInRect(fx, fy, ImVec2(cx - btnW - 14.0f * s, btnY), ImVec2(cx - 14.0f * s, btnY + btnH))) {
            ActivateRow(TabExit, 0, radar, chat, scoreboard);
        } else if (PointInRect(fx, fy, ImVec2(cx + 14.0f * s, btnY), ImVec2(cx + btnW + 14.0f * s, btnY + btnH))) {
            ActivateRow(TabExit, 1, radar, chat, scoreboard);
        }
        return true;
    }

    // Rows in right column
    const int rowCount = GetRowCount(m_activeTab);
    if (fx >= layout.rowLeft && fx <= layout.rowRight) {
        const float relY = fy - (layout.bodyTop + 8.0f * s);
        if (relY >= 0.0f) {
            const int rowIdx = static_cast<int>(relY / layout.rowHeight);
            if (rowIdx >= 0 && rowIdx < rowCount) {
                const bool isSliderRow =
                        (m_activeTab == TabAudio && rowIdx == 1) ||
                        (m_activeTab == TabSettings && rowIdx == 0);
                if (isSliderRow && fx >= layout.sliderLeft - 24.0f * s && fx <= layout.sliderRight + 24.0f * s) {
                    m_draggingSliderRow = rowIdx;
                    const float frac = (fx - layout.sliderLeft) / std::max(1.0f, layout.sliderRight - layout.sliderLeft);
                    ApplySliderValue(m_activeTab, rowIdx, frac, radar, chat);
                    return true;
                }
                ActivateRow(m_activeTab, rowIdx, radar, chat, scoreboard);
                return true;
            }
        }
    }

    return true;
}
