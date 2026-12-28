#pragma once

#include "imgui.h"

class NativeChatBox;
class NativeRadarCrosshair;
class NativeScoreboard;

class NativeSettingsMenu {
public:
    enum Tab {
        TabMap = 0,
        TabControls,
        TabGame,
        TabAudio,
        TabSettings,
        TabExit,
        TabCount
    };

    bool IsOpen() const { return m_open; }
    void SetOpen(bool open);
    void Toggle();
    void OpenToTab(Tab tab);

    void Render(ImDrawList* draw, const ImVec2& displaySize,
                NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard& scoreboard);
    bool OnTouchEvent(int type, int posX, int posY,
                      NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard& scoreboard);

private:
    struct Layout {
        float scale = 1.0f;
        ImVec2 panelMin{};
        ImVec2 panelMax{};
        ImVec2 closeMin{};
        ImVec2 closeMax{};
        float tabTop = 0.0f;
        float tabBottom = 0.0f;
        float tabWidth = 0.0f;
        float bodyTop = 0.0f;
        float rowHeight = 0.0f;
        float rowLeft = 0.0f;
        float rowRight = 0.0f;
        float sliderLeft = 0.0f;
        float sliderRight = 0.0f;
    };

    Layout ComputeLayout(const ImVec2& displaySize) const;
    int GetRowCount(Tab tab) const;
    void ApplySliderValue(Tab tab, int rowIndex, float fraction,
                          NativeRadarCrosshair& radar, NativeChatBox& chat);
    void ActivateRow(Tab tab, int rowIndex,
                     NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard& scoreboard);

    bool m_open = false;
    Tab m_activeTab = TabControls;
    ImVec2 m_lastDisplaySize{1920.0f, 1080.0f};
    bool m_hasLayout = false;

    int m_draggingSliderRow = -1;

    // Runtime-backed values
    int m_renderDistance = 80;       // 30..160 m
    int m_audioVolume = 50;          // 0..100 %
    bool m_audioStreamEnabled = true;
    bool m_effectsEnabled = true;
    bool m_hudVisible = true;
    bool m_showNameTags = true;
};
