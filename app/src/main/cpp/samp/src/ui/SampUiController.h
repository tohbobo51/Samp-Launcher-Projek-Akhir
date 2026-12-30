#pragma once

#include "Native3DTextLabels.h"
#include "NativeChatBox.h"
#include "NativeNameTags.h"
#include "NativeRadarCrosshair.h"
#include "NativeScoreboard.h"
#include "NativeSettingsMenu.h"

class SampUiController {
public:
    static bool IsEnabled();
    static void SetEnabled(bool enabled);

    static void Render();
    static bool ShouldSuppressNativeRadar();
    static bool ShouldSuppressNativeCrosshair();
    static void InstallNativePatches();

    static void AddClientMessage(const char* text, ImU32 color);
    static void AddPlayerMessage(const char* nick, const char* text, ImU32 nickColor);
    static void AddInfoMessage(const char* fmt, ...);
    static void AddDebugMessage(const char* fmt, ...);
    static void SetChatInputActive(bool active);
    static void SetChatInputDraft(const char* draft);
    static void ToggleChatVisible();
    static bool OnTouchEvent(int type, int posX, int posY);
    static bool WantsInputCapture();

    static void SetScoreboardVisible(bool visible);
    static void ToggleScoreboard();
    static bool IsScoreboardVisible();

    static void OpenSettingsMenu();
    static void CloseSettingsMenu();
    static bool IsSettingsMenuOpen();
    static bool IsHudEditorOnFoot();
    static bool IsHudEditorVehicle();
    static NativeRadarCrosshair& RadarCrosshair();

private:
    static NativeChatBox& Chat();
    static Native3DTextLabels& TextLabels();
    static NativeNameTags& NameTags();
    static NativeScoreboard& Scoreboard();
    static NativeSettingsMenu& SettingsMenu();

    static bool s_enabled;
};
