#include "NativeSettingsMenu.h"

#include <algorithm>
#include <cstdio>
#include <cstring>

#include "NativeChatBox.h"
#include "NativeRadarCrosshair.h"
#include "NativeScoreboard.h"
#include "audiostream.h"
#include "game/game.h"
#include "game/Widgets/TouchInterface.h"
#include "game/Widgets/WidgetGta.h"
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

constexpr ImU32 kBackdropDim = IM_COL32(0, 0, 0, 96);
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

void NativeSettingsMenu::RefreshLiveWidgetRects(EditorPage page) {
    auto refreshItem = [](HudControlItem& item) {
        float lx = 0.0f, ly = 0.0f, lw = 0.0f, lh = 0.0f;
        if (GetLiveHudWidgetDefaultNormRect(item.widgetId, lx, ly, lw, lh)) {
            item.defaultNormW = lw;
            item.defaultNormH = lh;
            if (!item.customized) {
                item.normX = lx;
                item.normY = ly;
            }
        }
    };
    if (page == EditorOnFoot) {
        for (auto& item : m_onFootItems) refreshItem(item);
    } else if (page == EditorVehicle) {
        for (auto& item : m_vehicleItems) refreshItem(item);
    }
}

void NativeSettingsMenu::PushExtraHudLayoutToJava() const {
    if (!pJavaWrapper) return;
    char json[512]{};
    int pos = 0;
    pos += std::snprintf(json + pos, sizeof(json) - pos, "{");
    bool first = true;
    auto appendArr = [&](const auto& arr) {
        for (const auto& it : arr) {
            if (it.widgetId >= 0) continue;
            if (!first) pos += std::snprintf(json + pos, sizeof(json) - pos, ",");
            first = false;
            pos += std::snprintf(json + pos, sizeof(json) - pos,
                "\"%s\":{\"x\":%.4f,\"y\":%.4f,\"s\":%.3f,\"o\":%.3f,\"c\":%d}",
                it.id, it.normX, it.normY, it.sizeScale, it.opacity, it.customized ? 1 : 0);
        }
    };
    appendArr(m_onFootItems);
    appendArr(m_vehicleItems);
    std::snprintf(json + pos, sizeof(json) - pos, "}");
    pJavaWrapper->OnServerEvent("extraHudLayout", json);
}

void NativeSettingsMenu::SyncHudOverridesToWidgetGta(EditorPage page) const {
    if (page == EditorOnFoot) {
        std::array<HudWidgetOverride, 7> ov{};
        size_t n = 0;
        for (const auto& it : m_onFootItems) {
            if (it.widgetId < 0 || n >= ov.size()) continue;
            ov[n++] = {it.widgetId, false, it.customized, it.normX, it.normY, it.sizeScale, it.opacity};
        }
        SetHudWidgetOverrides(ov.data(), static_cast<int>(n), false);
    } else if (page == EditorVehicle) {
        std::array<HudWidgetOverride, 8> ov{};
        size_t n = 0;
        for (const auto& it : m_vehicleItems) {
            if (it.widgetId < 0 || n >= ov.size()) continue;
            ov[n++] = {it.widgetId, true, it.customized, it.normX, it.normY, it.sizeScale, it.opacity};
        }
        SetHudWidgetOverrides(ov.data(), static_cast<int>(n), true);
    }
    PushExtraHudLayoutToJava();
}

void NativeSettingsMenu::EnsureHudEditorDefaultsLoaded() {
    if (m_hudDefaultsLoaded) return;
    m_hudDefaultsLoaded = true;
    ResetHudEditorPage(EditorOnFoot);
    ResetHudEditorPage(EditorVehicle);

    if (!g_pszStorage || !g_pszStorage[0]) return;
    char path[512]{};
    std::snprintf(path, sizeof(path), "%sSAMP/hud_layout.ini", g_pszStorage);
    std::FILE* fp = std::fopen(path, "r");
    if (!fp) return;

    char line[160]{};
    bool isV2 = false;
    while (std::fgets(line, sizeof(line), fp)) {
        if (std::strncmp(line, "# xyron_hud_v2", 14) == 0) {
            isV2 = true;
            continue;
        }
        if (!isV2) continue;
        char id[32]{};
        float x = 0.0f, y = 0.0f, sz = 1.0f, op = 1.0f;
        int custom = 0;
        if (std::sscanf(line, "%31[^=]=%f,%f,%f,%f,%d", id, &x, &y, &sz, &op, &custom) == 6) {
            auto applyLoaded = [&](auto& arr) {
                for (auto& item : arr) {
                    if (std::strcmp(item.id, id) == 0) {
                        item.normX = std::clamp(x, 0.04f, 0.96f);
                        item.normY = std::clamp(y, 0.08f, 0.92f);
                        item.sizeScale = std::clamp(sz, 0.5f, 1.5f);
                        item.opacity = std::clamp(op, 0.25f, 1.0f);
                        item.customized = (custom != 0);
                    }
                }
            };
            applyLoaded(m_onFootItems);
            applyLoaded(m_vehicleItems);
        }
    }
    std::fclose(fp);
    SyncHudOverridesToWidgetGta(EditorOnFoot);
    SyncHudOverridesToWidgetGta(EditorVehicle);
}

void NativeSettingsMenu::ResetHudEditorPage(EditorPage page) {
    if (page == EditorOnFoot) {
        m_onFootItems = {{
                {WidgetIDs::WIDGET_ATTACK, "foot_attack", "Serang", 0.87f, 0.64f, 0.085f, 0.15f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_SPRINT, "foot_sprint", "Lari", 0.92f, 0.82f, 0.080f, 0.14f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_BUTTON_SPRINT, "foot_jump", "Lompat", 0.92f, 0.48f, 0.075f, 0.13f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_ENTER_TARGETING, "foot_aim", "Bidik", 0.77f, 0.50f, 0.075f, 0.13f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_BUTTON_CROUCH, "foot_crouch", "Jongkok", 0.78f, 0.78f, 0.072f, 0.13f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_SWAP_WEAPONS, "foot_weapon", "Senjata", 0.88f, 0.22f, 0.090f, 0.15f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_ENTER_CAR, "foot_enter", "Masuk", 0.72f, 0.64f, 0.075f, 0.13f, 1.0f, 1.0f, false},
                {-1, "extra_passenger", "Penumpang", 0.64f, 0.64f, 0.068f, 0.12f, 1.0f, 1.0f, false},
        }};
        RefreshLiveWidgetRects(EditorOnFoot);
        ClearHudWidgetOverrides(false);
    } else if (page == EditorVehicle) {
        m_vehicleItems = {{
                {WidgetIDs::WIDGET_ACCELERATE, "veh_gas", "Gas", 0.91f, 0.76f, 0.085f, 0.17f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_BRAKE, "veh_brake", "Rem", 0.80f, 0.78f, 0.080f, 0.16f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_VEHICLE_STEER_LEFT, "veh_left", "Kiri", 0.10f, 0.76f, 0.085f, 0.16f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_VEHICLE_STEER_RIGHT, "veh_right", "Kanan", 0.22f, 0.76f, 0.085f, 0.16f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_HANDBRAKE, "veh_handbrake", "Rem Tgn", 0.90f, 0.54f, 0.075f, 0.14f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_ENTER_CAR, "veh_exit", "Keluar", 0.78f, 0.52f, 0.075f, 0.14f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_HORN, "veh_horn", "Klakson", 0.15f, 0.56f, 0.072f, 0.13f, 1.0f, 1.0f, false},
                {WidgetIDs::WIDGET_CAM_TOGGLE, "veh_cam", "Kamera", 0.88f, 0.34f, 0.070f, 0.13f, 1.0f, 1.0f, false},
                {-2, "extra_veh_lock", "Kunci", 0.68f, 0.52f, 0.064f, 0.11f, 1.0f, 1.0f, false},
        }};
        RefreshLiveWidgetRects(EditorVehicle);
        ClearHudWidgetOverrides(true);
    }
}

void NativeSettingsMenu::SaveHudEditorLayout() const {
    SyncHudOverridesToWidgetGta(EditorOnFoot);
    SyncHudOverridesToWidgetGta(EditorVehicle);
    if (!g_pszStorage || !g_pszStorage[0]) return;
    char path[512]{};
    std::snprintf(path, sizeof(path), "%sSAMP/hud_layout.ini", g_pszStorage);
    std::FILE* fp = std::fopen(path, "w");
    if (!fp) return;
    std::fprintf(fp, "# xyron_hud_v2\n");
    for (const auto& item : m_onFootItems) {
        std::fprintf(fp, "%s=%.4f,%.4f,%.3f,%.3f,%d\n",
                     item.id, item.normX, item.normY, item.sizeScale, item.opacity, item.customized ? 1 : 0);
    }
    for (const auto& item : m_vehicleItems) {
        std::fprintf(fp, "%s=%.4f,%.4f,%.3f,%.3f,%d\n",
                     item.id, item.normX, item.normY, item.sizeScale, item.opacity, item.customized ? 1 : 0);
    }
    std::fclose(fp);
}

void NativeSettingsMenu::SetOpen(bool open) {
    m_open = open;
    m_draggingSliderRow = -1;
    m_draggingItem = false;
    m_editorSliderDrag = -1;
    if (!open) {
        m_editorPage = EditorNone;
    } else {
        EnsureHudEditorDefaultsLoaded();
        if (pNetGame && pNetGame->m_pNetSet) {
            m_showNameTags = pNetGame->m_pNetSet->bShowNameTags;
        }
    }
}

void NativeSettingsMenu::Toggle() {
    SetOpen(!m_open);
}

void NativeSettingsMenu::OpenToTab(Tab tab) {
    m_activeTab = tab;
    m_editorPage = EditorNone;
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
        case TabControls: return 6;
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
                radar.SetLargeMapOpen(false);
                if (pJavaWrapper) {
                    float px = 0.0f, py = 0.0f;
                    if (pGame) {
                        CPlayerPed* ped = pGame->FindPlayerPed();
                        if (ped && ped->m_pPed) {
                            CVector pos = ped->m_pPed->GetPosition();
                            px = pos.x; py = pos.y;
                        }
                    }
                    pJavaWrapper->ShowFullMapOverlay(px, py);
                }
            } else if (rowIndex == 2) {
                radar.SetNorthUp(!radar.IsNorthUp());
            } else if (rowIndex == 3) {
                radar.SetZoomMode((radar.GetZoomMode() + 1) % 3);
            } else if (rowIndex == 4) {
                radar.ClearWaypoint();
            }
            break;

        case TabControls:
            if (rowIndex == 0) {
                EnsureHudEditorDefaultsLoaded();
                RefreshLiveWidgetRects(EditorOnFoot);
                m_editorPage = EditorOnFoot;
                m_selectedItemIdx = 0;
            } else if (rowIndex == 1) {
                EnsureHudEditorDefaultsLoaded();
                RefreshLiveWidgetRects(EditorVehicle);
                m_editorPage = EditorVehicle;
                m_selectedItemIdx = 0;
            } else if (rowIndex == 2 && pSettings) {
                pSettings->Get().bAutoAim = !pSettings->Get().bAutoAim;
            } else if (rowIndex == 3) {
                chat.ToggleVisible();
            } else if (rowIndex == 4) {
                chat.SetFontScaleMode((chat.GetFontScaleMode() + 1) % 3);
            } else if (rowIndex == 5) {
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
                ResetHudEditorPage(EditorOnFoot);
                ResetHudEditorPage(EditorVehicle);
                SaveHudEditorLayout();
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

void NativeSettingsMenu::RenderHudEditor(ImDrawList* draw, const ImVec2& displaySize) {
    ImFont* font = ImGui::GetFont();
    if (!font) return;
    const float s = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);

    // Transparan ringan agar tombol HUD default GTA di bawahnya tetap terlihat jelas
    draw->AddRectFilled(ImVec2(0.0f, 0.0f), displaySize, IM_COL32(6, 10, 16, 68));

    const float barH = 54.0f * s;
    const float barW = std::min(displaySize.x - 40.0f * s, 720.0f * s);
    const float barX = (displaySize.x - barW) * 0.5f;
    const float barY = 18.0f * s;
    draw->AddRectFilled(ImVec2(barX, barY), ImVec2(barX + barW, barY + barH), kTabBarBg, 10.0f * s);
    draw->AddRect(ImVec2(barX, barY), ImVec2(barX + barW, barY + barH), kPanelBorder, 10.0f * s, 0, 1.2f * s);

    const float slotW = barW * 0.25f;
    const char* btns[4] = {"ON-FOOT", "KENDARAAN", "RESET", "SIMPAN"};
    for (int i = 0; i < 4; ++i) {
        const ImVec2 bMin(barX + slotW * static_cast<float>(i) + 4.0f * s, barY + 5.0f * s);
        const ImVec2 bMax(barX + slotW * static_cast<float>(i + 1) - 4.0f * s, barY + barH - 5.0f * s);
        const bool active = (i == 0 && m_editorPage == EditorOnFoot) || (i == 1 && m_editorPage == EditorVehicle);
        const bool isSave = (i == 3);
        const ImU32 bg = active ? kTabActiveBg : (isSave ? IM_COL32(34, 150, 243, 235) : IM_COL32(255, 255, 255, 18));
        const ImU32 fg = active ? kTabActiveText : kTextPrimary;
        draw->AddRectFilled(bMin, bMax, bg, 8.0f * s);
        const float fs = 15.0f * s;
        const ImVec2 sz = font->CalcTextSizeA(fs, 240.0f, 0.0f, btns[i]);
        draw->AddText(font, fs, ImVec2((bMin.x + bMax.x - sz.x) * 0.5f, (bMin.y + bMax.y - sz.y) * 0.5f), fg, btns[i]);
    }

    const char* hint = (m_editorPage == EditorOnFoot)
            ? "Seret tombol on-foot (termasuk Penumpang berbingkai kuning) untuk atur posisi"
            : "Seret tombol kendaraan (termasuk Kunci berbingkai kuning) untuk atur posisi";
    const float hfs = 14.5f * s;
    const ImVec2 hsz = font->CalcTextSizeA(hfs, 960.0f, 0.0f, hint);
    draw->AddText(font, hfs, ImVec2((displaySize.x - hsz.x) * 0.5f, barY + barH + 10.0f * s), kTextPrimary, hint);

    const int count = (m_editorPage == EditorOnFoot) ? static_cast<int>(m_onFootItems.size()) : static_cast<int>(m_vehicleItems.size());
    HudControlItem* items = (m_editorPage == EditorOnFoot) ? m_onFootItems.data() : m_vehicleItems.data();
    m_selectedItemIdx = std::clamp(m_selectedItemIdx, 0, count - 1);

    for (int i = 0; i < count; ++i) {
        const HudControlItem& item = items[i];
        const float cx = item.normX * displaySize.x;
        const float cy = item.normY * displaySize.y;
        const float bw = std::max(54.0f * s, item.defaultNormW * displaySize.x * item.sizeScale);
        const float bh = std::max(54.0f * s, item.defaultNormH * displaySize.y * item.sizeScale);
        const ImVec2 bMin(cx - bw * 0.5f, cy - bh * 0.5f);
        const ImVec2 bMax(cx + bw * 0.5f, cy + bh * 0.5f);
        const bool selected = (i == m_selectedItemIdx);
        const int bgAlpha = std::clamp(static_cast<int>(item.opacity * 195.0f), 45, 220);
        const int fgAlpha = std::clamp(static_cast<int>(item.opacity * 255.0f), 90, 255);
        const float r = std::min(bw, bh) * 0.46f;
        const bool isExtra = (item.widgetId < 0);
        ImU32 ringCol = selected ? kAccentBlue : (isExtra ? IM_COL32(250, 204, 21, fgAlpha) : IM_COL32(226, 232, 240, fgAlpha));
        ImU32 fillCol = IM_COL32(15, 23, 42, bgAlpha);
        if (std::strcmp(item.id, "foot_attack") == 0) fillCol = IM_COL32(127, 29, 29, bgAlpha);
        else if (std::strcmp(item.id, "foot_sprint") == 0 || std::strcmp(item.id, "veh_gas") == 0) fillCol = IM_COL32(20, 83, 45, bgAlpha);
        else if (std::strcmp(item.id, "foot_jump") == 0 || std::strcmp(item.id, "veh_brake") == 0) fillCol = IM_COL32(113, 63, 18, bgAlpha);
        else if (std::strcmp(item.id, "foot_enter") == 0 || std::strcmp(item.id, "veh_exit") == 0 || std::strcmp(item.id, "extra_passenger") == 0) fillCol = IM_COL32(12, 74, 110, bgAlpha);
        else if (std::strcmp(item.id, "extra_lock") == 0 || std::strcmp(item.id, "extra_veh_lock") == 0) fillCol = IM_COL32(113, 63, 18, bgAlpha);
        draw->AddCircleFilled(ImVec2(cx, cy), r, fillCol, 32);
        draw->AddCircle(ImVec2(cx, cy), r, ringCol, 32, selected ? 3.5f * s : 2.0f * s);
        const ImU32 ic = IM_COL32(248, 250, 252, fgAlpha);
        const float ir = r * 0.44f;
        const float lw = std::max(2.0f, 2.6f * s);
        if (std::strcmp(item.id, "foot_jump") == 0 || std::strcmp(item.id, "veh_gas") == 0) {
            draw->AddLine(ImVec2(cx, cy - ir), ImVec2(cx, cy + ir), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.65f, cy - ir * 0.2f), ImVec2(cx, cy - ir), ic, lw);
            draw->AddLine(ImVec2(cx + ir * 0.65f, cy - ir * 0.2f), ImVec2(cx, cy - ir), ic, lw);
        } else if (std::strcmp(item.id, "foot_crouch") == 0 || std::strcmp(item.id, "veh_brake") == 0) {
            draw->AddLine(ImVec2(cx, cy - ir), ImVec2(cx, cy + ir), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.65f, cy + ir * 0.2f), ImVec2(cx, cy + ir), ic, lw);
            draw->AddLine(ImVec2(cx + ir * 0.65f, cy + ir * 0.2f), ImVec2(cx, cy + ir), ic, lw);
        } else if (std::strcmp(item.id, "veh_left") == 0) {
            draw->AddLine(ImVec2(cx + ir, cy), ImVec2(cx - ir, cy), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.2f, cy - ir * 0.65f), ImVec2(cx - ir, cy), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.2f, cy + ir * 0.65f), ImVec2(cx - ir, cy), ic, lw);
        } else if (std::strcmp(item.id, "veh_right") == 0) {
            draw->AddLine(ImVec2(cx - ir, cy), ImVec2(cx + ir, cy), ic, lw);
            draw->AddLine(ImVec2(cx + ir * 0.2f, cy - ir * 0.65f), ImVec2(cx + ir, cy), ic, lw);
            draw->AddLine(ImVec2(cx + ir * 0.2f, cy + ir * 0.65f), ImVec2(cx + ir, cy), ic, lw);
        } else if (std::strcmp(item.id, "foot_aim") == 0) {
            draw->AddCircle(ImVec2(cx, cy), ir * 0.8f, ic, 24, lw);
            draw->AddLine(ImVec2(cx - ir, cy), ImVec2(cx + ir, cy), ic, lw * 0.8f);
            draw->AddLine(ImVec2(cx, cy - ir), ImVec2(cx, cy + ir), ic, lw * 0.8f);
        } else if (std::strcmp(item.id, "foot_attack") == 0) {
            draw->AddRectFilled(ImVec2(cx - ir * 0.65f, cy - ir * 0.45f), ImVec2(cx + ir * 0.65f, cy + ir * 0.6f), ic, 4.0f * s);
            draw->AddLine(ImVec2(cx - ir * 0.3f, cy - ir * 0.8f), ImVec2(cx + ir * 0.3f, cy - ir * 0.8f), ic, lw);
        } else if (std::strcmp(item.id, "foot_sprint") == 0) {
            draw->AddCircleFilled(ImVec2(cx + ir * 0.25f, cy - ir * 0.65f), ir * 0.26f, ic, 16);
            draw->AddLine(ImVec2(cx + ir * 0.1f, cy - ir * 0.35f), ImVec2(cx - ir * 0.15f, cy + ir * 0.2f), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.15f, cy + ir * 0.2f), ImVec2(cx + ir * 0.45f, cy + ir * 0.75f), ic, lw);
            draw->AddLine(ImVec2(cx - ir * 0.15f, cy + ir * 0.2f), ImVec2(cx - ir * 0.55f, cy + ir * 0.7f), ic, lw);
        } else if (std::strcmp(item.id, "extra_lock") == 0 || std::strcmp(item.id, "extra_veh_lock") == 0) {
            draw->AddRectFilled(ImVec2(cx - ir * 0.6f, cy - ir * 0.1f), ImVec2(cx + ir * 0.6f, cy + ir * 0.75f), ic, 3.0f * s);
            draw->AddCircle(ImVec2(cx, cy - ir * 0.2f), ir * 0.42f, ic, 18, lw);
        } else if (std::strcmp(item.id, "foot_enter") == 0 || std::strcmp(item.id, "veh_exit") == 0 || std::strcmp(item.id, "extra_passenger") == 0) {
            draw->AddRectFilled(ImVec2(cx - ir * 0.85f, cy - ir * 0.1f), ImVec2(cx + ir * 0.85f, cy + ir * 0.5f), ic, 3.0f * s);
            draw->AddRectFilled(ImVec2(cx - ir * 0.55f, cy - ir * 0.6f), ImVec2(cx + ir * 0.55f, cy - ir * 0.05f), ic, 3.0f * s);
            draw->AddCircleFilled(ImVec2(cx - ir * 0.5f, cy + ir * 0.58f), ir * 0.22f, fillCol, 12);
            draw->AddCircleFilled(ImVec2(cx + ir * 0.5f, cy + ir * 0.58f), ir * 0.22f, fillCol, 12);
        } else {
            draw->AddCircle(ImVec2(cx, cy), ir * 0.75f, ic, 20, lw);
            draw->AddCircleFilled(ImVec2(cx, cy), ir * 0.28f, ic, 12);
        }

        const float lfs = 13.5f * s;
        const ImVec2 lsz = font->CalcTextSizeA(lfs, 220.0f, 0.0f, item.label);
        const float pillY = std::max(barY + barH + 34.0f * s, bMin.y - lsz.y - 6.0f * s);
        draw->AddRectFilled(ImVec2(cx - lsz.x * 0.5f - 7.0f * s, pillY - 2.0f * s),
                            ImVec2(cx + lsz.x * 0.5f + 7.0f * s, pillY + lsz.y + 2.0f * s),
                            selected ? kAccentBlue : IM_COL32(10, 14, 20, 210), 5.0f * s);
        draw->AddText(font, lfs, ImVec2(cx - lsz.x * 0.5f, pillY), kTextPrimary, item.label);
    }

    const HudControlItem& sel = items[m_selectedItemIdx];
    const float botW = std::min(displaySize.x - 40.0f * s, 680.0f * s);
    const float botH = 82.0f * s;
    const float botX = (displaySize.x - botW) * 0.5f;
    const float botY = displaySize.y - botH - 18.0f * s;
    draw->AddRectFilled(ImVec2(botX, botY), ImVec2(botX + botW, botY + botH), kPanelBg, 10.0f * s);
    draw->AddRect(ImVec2(botX, botY), ImVec2(botX + botW, botY + botH), kPanelBorder, 10.0f * s, 0, 1.2f * s);

    const float sliderL = botX + 185.0f * s;
    const float sliderR = botX + botW - 28.0f * s;
    char sBuf[64]{};
    std::snprintf(sBuf, sizeof(sBuf), "%s · Uk: %d%%", sel.label, static_cast<int>(sel.sizeScale * 100.0f + 0.5f));
    draw->AddText(font, 15.0f * s, ImVec2(botX + 16.0f * s, botY + 14.0f * s), kTextPrimary, sBuf);
    DrawSliderControl(draw, sliderL, sliderR, botY + 23.0f * s, (sel.sizeScale - 0.5f) / 1.0f, s);

    std::snprintf(sBuf, sizeof(sBuf), "Opasitas: %d%%", static_cast<int>(sel.opacity * 100.0f + 0.5f));
    draw->AddText(font, 15.0f * s, ImVec2(botX + 16.0f * s, botY + 48.0f * s), kTextPrimary, sBuf);
    DrawSliderControl(draw, sliderL, sliderR, botY + 57.0f * s, (sel.opacity - 0.25f) / 0.75f, s);
}

bool NativeSettingsMenu::OnHudEditorTouch(int type, float fx, float fy) {
    const float s = std::clamp(m_lastDisplaySize.y / 1080.0f, 0.65f, 1.45f);
    const int count = (m_editorPage == EditorOnFoot) ? static_cast<int>(m_onFootItems.size()) : static_cast<int>(m_vehicleItems.size());
    HudControlItem* items = (m_editorPage == EditorOnFoot) ? m_onFootItems.data() : m_vehicleItems.data();
    m_selectedItemIdx = std::clamp(m_selectedItemIdx, 0, count - 1);
    HudControlItem& sel = items[m_selectedItemIdx];

    const float botW = std::min(m_lastDisplaySize.x - 40.0f * s, 680.0f * s);
    const float botH = 82.0f * s;
    const float botX = (m_lastDisplaySize.x - botW) * 0.5f;
    const float botY = m_lastDisplaySize.y - botH - 18.0f * s;
    const float sliderL = botX + 185.0f * s;
    const float sliderR = botX + botW - 28.0f * s;

    if (m_editorSliderDrag >= 0) {
        const float frac = std::clamp((fx - sliderL) / std::max(1.0f, sliderR - sliderL), 0.0f, 1.0f);
        if (m_editorSliderDrag == 0) {
            sel.sizeScale = 0.5f + frac * 1.0f;
        } else {
            sel.opacity = 0.25f + frac * 0.75f;
        }
        sel.customized = true;
        SyncHudOverridesToWidgetGta(m_editorPage);
        if (type == kTouchPop) {
            m_editorSliderDrag = -1;
        }
        return true;
    }

    if (m_draggingItem) {
        if (type == kTouchMove || type == kTouchPush) {
            sel.normX = std::clamp(fx / std::max(1.0f, m_lastDisplaySize.x), 0.04f, 0.96f);
            sel.normY = std::clamp(fy / std::max(1.0f, m_lastDisplaySize.y), 0.08f, 0.92f);
            sel.customized = true;
            SyncHudOverridesToWidgetGta(m_editorPage);
        }
        if (type == kTouchPop) {
            m_draggingItem = false;
        }
        return true;
    }

    if (type != kTouchPush) return true;

    const float barH = 54.0f * s;
    const float barW = std::min(m_lastDisplaySize.x - 40.0f * s, 720.0f * s);
    const float barX = (m_lastDisplaySize.x - barW) * 0.5f;
    const float barY = 18.0f * s;
    if (fy >= barY && fy <= barY + barH && fx >= barX && fx <= barX + barW) {
        const int idx = std::clamp(static_cast<int>((fx - barX) / (barW * 0.25f)), 0, 3);
        if (idx == 0) {
            RefreshLiveWidgetRects(EditorOnFoot);
            m_editorPage = EditorOnFoot;
            m_selectedItemIdx = 0;
        } else if (idx == 1) {
            RefreshLiveWidgetRects(EditorVehicle);
            m_editorPage = EditorVehicle;
            m_selectedItemIdx = 0;
        } else if (idx == 2) {
            ResetHudEditorPage(m_editorPage);
            SaveHudEditorLayout();
        } else if (idx == 3) {
            SaveHudEditorLayout();
            m_editorPage = EditorNone;
        }
        return true;
    }

    if (fy >= botY && fy <= botY + botH && fx >= botX && fx <= botX + botW) {
        if (fx >= sliderL - 20.0f * s && fx <= sliderR + 20.0f * s) {
            const float frac = std::clamp((fx - sliderL) / std::max(1.0f, sliderR - sliderL), 0.0f, 1.0f);
            if (fy < botY + botH * 0.5f) {
                m_editorSliderDrag = 0;
                sel.sizeScale = 0.5f + frac * 1.0f;
            } else {
                m_editorSliderDrag = 1;
                sel.opacity = 0.25f + frac * 0.75f;
            }
            sel.customized = true;
            SyncHudOverridesToWidgetGta(m_editorPage);
        }
        return true;
    }

    for (int i = count - 1; i >= 0; --i) {
        const float cx = items[i].normX * m_lastDisplaySize.x;
        const float cy = items[i].normY * m_lastDisplaySize.y;
        const float hw = std::max(34.0f * s, 0.5f * items[i].defaultNormW * m_lastDisplaySize.x * items[i].sizeScale + 8.0f * s);
        const float hh = std::max(34.0f * s, 0.5f * items[i].defaultNormH * m_lastDisplaySize.y * items[i].sizeScale + 8.0f * s);
        if (fx >= cx - hw && fx <= cx + hw && fy >= cy - hh && fy <= cy + hh) {
            m_selectedItemIdx = i;
            m_draggingItem = true;
            return true;
        }
    }
    return true;
}

void NativeSettingsMenu::Render(ImDrawList* draw, const ImVec2& displaySize,
                                NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard&) {
    if (!m_open || !draw) return;
    ImFont* font = ImGui::GetFont();
    if (!font) return;

    m_lastDisplaySize = displaySize;
    m_hasLayout = true;

    if (m_editorPage != EditorNone) {
        RenderHudEditor(draw, displaySize);
        return;
    }

    const Layout layout = ComputeLayout(displaySize);
    const float s = layout.scale;

    draw->AddRectFilled(ImVec2(0.0f, 0.0f), displaySize, kBackdropDim);

    const float titleFontSize = 26.0f * s;
    draw->AddText(font, titleFontSize, ImVec2(layout.panelMin.x + 2.0f * s, layout.panelMin.y + 8.0f * s),
                  kTextPrimary, "Xyron Roleplay");

    draw->AddRectFilled(layout.closeMin, layout.closeMax, IM_COL32(18, 24, 34, 210), 8.0f * s);
    draw->AddRect(layout.closeMin, layout.closeMax, IM_COL32(255, 255, 255, 70), 8.0f * s, 0, 1.2f * s);
    const float padX = 11.0f * s;
    draw->AddLine(ImVec2(layout.closeMin.x + padX, layout.closeMin.y + padX),
                  ImVec2(layout.closeMax.x - padX, layout.closeMax.y - padX),
                  kTextPrimary, 2.0f * s);
    draw->AddLine(ImVec2(layout.closeMax.x - padX, layout.closeMin.y + padX),
                  ImVec2(layout.closeMin.x + padX, layout.closeMax.y - padX),
                  kTextPrimary, 2.0f * s);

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

    const ImVec2 bodyMin(layout.panelMin.x, layout.bodyTop);
    const ImVec2 bodyMax(layout.panelMax.x, layout.panelMax.y);
    draw->AddRectFilled(bodyMin, bodyMax, kPanelBg, 4.0f * s);
    draw->AddRect(bodyMin, bodyMax, kPanelBorder, 4.0f * s, 0, 1.0f * s);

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
            drawRow(1, "Buka Peta Penuh (GPS)", "Buka Peta", true);
            drawRow(2, "Rotasi Peta", radar.IsNorthUp() ? "Utara Tetap" : "Ikuti Kamera");
            drawRow(3, "Zoom Minimap", ZoomLabel(radar.GetZoomMode()));
            drawRow(4, "Rute GPS / Waypoint", radar.HasWaypoint() ? "Hapus Rute" : "Belum Ada", radar.HasWaypoint());
            break;

        case TabControls:
            drawRow(0, "Ubah Posisi HUD On-Foot (Bawaan GTA)", "Buka Editor", true);
            drawRow(1, "Ubah Posisi HUD Kendaraan (Bawaan GTA)", "Buka Editor", true);
            drawRow(2, "Auto Aim", OnOffLabel(pSettings ? pSettings->Get().bAutoAim : false));
            drawRow(3, "Tampilkan Kotak Chat", OnOffLabel(chat.IsVisible()));
            drawRow(4, "Ukuran Teks Chat", ChatSizeLabel(chat.GetFontScaleMode()));
            drawRow(5, "Ketik Pesan Chat", "Buka Keyboard", true);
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

    if (m_editorPage != EditorNone) {
        return OnHudEditorTouch(type, fx, fy);
    }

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

    if (type != kTouchPush) return true;

    if (PointInRect(fx, fy, ImVec2(layout.closeMin.x - 8.0f * s, layout.closeMin.y - 8.0f * s),
                    ImVec2(layout.closeMax.x + 8.0f * s, layout.closeMax.y + 8.0f * s))) {
        SetOpen(false);
        return true;
    }

    if (fy >= layout.tabTop && fy <= layout.tabBottom &&
        fx >= layout.panelMin.x && fx <= layout.panelMax.x) {
        const int tabIdx = std::clamp(static_cast<int>((fx - layout.panelMin.x) / layout.tabWidth), 0, TabCount - 1);
        m_activeTab = static_cast<Tab>(tabIdx);
        m_draggingSliderRow = -1;
        return true;
    }

    if (!PointInRect(fx, fy, layout.panelMin, layout.panelMax)) {
        SetOpen(false);
        return true;
    }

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
