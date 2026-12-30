#include "SampUiController.h"

#include <cstdarg>
#include <cstdio>

#include "gui/gui.h"
#include "main.h"
#include "game/game.h"
#include "java/jniutil.h"
extern CGame* pGame;
extern CJavaWrapper* pJavaWrapper;

extern UI* pUI;

bool SampUiController::s_enabled = true;

NativeChatBox& SampUiController::Chat() {
    static NativeChatBox chat;
    return chat;
}

Native3DTextLabels& SampUiController::TextLabels() {
    static Native3DTextLabels labels;
    return labels;
}

NativeNameTags& SampUiController::NameTags() {
    static NativeNameTags tags;
    return tags;
}

NativeScoreboard& SampUiController::Scoreboard() {
    static NativeScoreboard scoreboard;
    return scoreboard;
}

NativeRadarCrosshair& SampUiController::RadarCrosshair() {
    static NativeRadarCrosshair radarCrosshair;
    return radarCrosshair;
}

NativeSettingsMenu& SampUiController::SettingsMenu() {
    static NativeSettingsMenu settingsMenu;
    return settingsMenu;
}

bool SampUiController::IsEnabled() {
    return s_enabled;
}

void SampUiController::SetEnabled(bool enabled) {
    s_enabled = enabled;
}

void SampUiController::Render() {
    if (!s_enabled) return;

    if (Chat().ConsumeOpenKeyboardRequest() && pUI && pUI->chat()) {
        pUI->chat()->openKeyboard();
    }

    ImDrawList* draw = ImGui::GetBackgroundDrawList();
    ImDrawList* fgDraw = ImGui::GetForegroundDrawList();
    const ImVec2 displaySize = ImGui::GetIO().DisplaySize;

    const bool settingsOpen = SettingsMenu().IsOpen();
    const bool largeMapOpen = RadarCrosshair().IsLargeMapOpen();

    if (!settingsOpen && !largeMapOpen) {
        RadarCrosshair().RenderRadar(draw, displaySize, Chat().IsVisible(), false);
        TextLabels().Render(draw, displaySize);
        NameTags().Render(draw, displaySize);
        Chat().Render(draw, displaySize);
        RadarCrosshair().RenderCrosshair(draw, displaySize);
    }

    Scoreboard().Render(fgDraw, displaySize);

    if (largeMapOpen) {
        RadarCrosshair().RenderLargeMap(fgDraw, displaySize);
    }
    if (settingsOpen) {
        SettingsMenu().Render(fgDraw, displaySize, RadarCrosshair(), Chat(), Scoreboard());
    }
}

bool SampUiController::ShouldSuppressNativeRadar() {
    return s_enabled && RadarCrosshair().SuppressNativeRadar();
}

bool SampUiController::ShouldSuppressNativeCrosshair() {
    return s_enabled && RadarCrosshair().SuppressNativeCrosshair();
}

void SampUiController::InstallNativePatches() {
    FLog("[SAMP_UI] Native UI active: Render2dStuff shared ImGui pipeline, radar/crosshair native draws suppressed by hooks.");
}

void SampUiController::AddClientMessage(const char* text, ImU32 color) {
    Chat().AddClientMessage(text, color);
}

void SampUiController::AddPlayerMessage(const char* nick, const char* text, ImU32 nickColor) {
    Chat().AddPlayerMessage(nick, text, nickColor);
}

void SampUiController::AddInfoMessage(const char* fmt, ...) {
    char line[NativeChatBox::kMaxText]{};
    va_list args;
    va_start(args, fmt);
    std::vsnprintf(line, sizeof(line), fmt ? fmt : "", args);
    va_end(args);
    Chat().AddClientMessage(line, IM_COL32(0, 210, 210, 255));
}

void SampUiController::AddDebugMessage(const char* fmt, ...) {
    char line[NativeChatBox::kMaxText]{};
    va_list args;
    va_start(args, fmt);
    std::vsnprintf(line, sizeof(line), fmt ? fmt : "", args);
    va_end(args);
    Chat().AddClientMessage(line, IM_COL32(195, 195, 195, 255));
}

void SampUiController::SetChatInputActive(bool active) {
    Chat().SetInputActive(active);
}

void SampUiController::SetChatInputDraft(const char* draft) {
    Chat().SetInputDraft(draft);
}

void SampUiController::ToggleChatVisible() {
    Chat().ToggleVisible();
}

bool SampUiController::OnTouchEvent(int type, int posX, int posY) {
    if (!s_enabled) return false;

    if (SettingsMenu().IsOpen()) {
        return SettingsMenu().OnTouchEvent(type, posX, posY, RadarCrosshair(), Chat(), Scoreboard());
    }
    if (RadarCrosshair().IsLargeMapOpen()) {
        return RadarCrosshair().OnLargeMapTouchEvent(type, posX, posY);
    }

    const NativeRadarCrosshair::HudAction action = RadarCrosshair().OnHudTouchEvent(type, posX, posY);
    if (action == NativeRadarCrosshair::ActionOpenSettings) {
        SettingsMenu().SetOpen(true);
        return true;
    }
    if (action == NativeRadarCrosshair::ActionToggleChat) {
        Chat().ToggleVisible();
        return true;
    }
    if (action == NativeRadarCrosshair::ActionOpenLargeMap) {
        RadarCrosshair().SetLargeMapOpen(false);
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
        return true;
    }

    return Chat().OnTouchEvent(type, posX, posY);
}

bool SampUiController::WantsInputCapture() {
    if (!s_enabled) return false;
    return Chat().IsInputActive() ||
           Scoreboard().IsVisible() ||
           RadarCrosshair().IsLargeMapOpen() ||
           SettingsMenu().IsOpen();
}

void SampUiController::SetScoreboardVisible(bool visible) {
    Scoreboard().SetVisible(visible);
}

void SampUiController::ToggleScoreboard() {
    Scoreboard().Toggle();
}

bool SampUiController::IsScoreboardVisible() {
    return Scoreboard().IsVisible();
}

void SampUiController::OpenSettingsMenu() {
    RadarCrosshair().SetLargeMapOpen(false);
    SettingsMenu().SetOpen(true);
}

void SampUiController::CloseSettingsMenu() {
    SettingsMenu().SetOpen(false);
}

bool SampUiController::IsSettingsMenuOpen() {
    return SettingsMenu().IsOpen();
}

bool SampUiController::IsHudEditorOnFoot() {
    return s_enabled && SettingsMenu().IsOpen() &&
           SettingsMenu().GetEditorPage() == NativeSettingsMenu::EditorOnFoot;
}

bool SampUiController::IsHudEditorVehicle() {
    return s_enabled && SettingsMenu().IsOpen() &&
           SettingsMenu().GetEditorPage() == NativeSettingsMenu::EditorVehicle;
}
