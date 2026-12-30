#pragma once

#include <array>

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

    enum EditorPage {
        EditorNone = 0,
        EditorOnFoot,
        EditorVehicle
    };

    bool IsOpen() const { return m_open; }
    EditorPage GetEditorPage() const { return m_editorPage; }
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

    struct HudControlItem {
        int widgetId;
        const char* id;
        const char* label;
        float normX;
        float normY;
        float defaultNormW;
        float defaultNormH;
        float sizeScale;  // 0.5..1.5
        float opacity;    // 0.25..1.0
        bool customized;
    };

    Layout ComputeLayout(const ImVec2& displaySize) const;
    int GetRowCount(Tab tab) const;
    void ApplySliderValue(Tab tab, int rowIndex, float fraction,
                          NativeRadarCrosshair& radar, NativeChatBox& chat);
    void ActivateRow(Tab tab, int rowIndex,
                     NativeRadarCrosshair& radar, NativeChatBox& chat, NativeScoreboard& scoreboard);

    void EnsureHudEditorDefaultsLoaded();
    void RefreshLiveWidgetRects(EditorPage page);
    void SyncHudOverridesToWidgetGta(EditorPage page) const;
    void ResetHudEditorPage(EditorPage page);
    void SaveHudEditorLayout() const;
    void PushExtraHudLayoutToJava() const;
    void RenderHudEditor(ImDrawList* draw, const ImVec2& displaySize);
    bool OnHudEditorTouch(int type, float fx, float fy);

    std::array<HudControlItem, 8> m_onFootItems{};
    std::array<HudControlItem, 9> m_vehicleItems{};
    bool m_hudDefaultsLoaded = false;

    EditorPage m_editorPage = EditorNone;
    int m_selectedItemIdx = 0;
    bool m_draggingItem = false;
    int m_editorSliderDrag = -1;  // 0 = size, 1 = opacity

    bool m_open = false;
    Tab m_activeTab = TabControls;
    ImVec2 m_lastDisplaySize{1920.0f, 1080.0f};
    bool m_hasLayout = false;

    int m_draggingSliderRow = -1;

    int m_renderDistance = 80;
    int m_audioVolume = 50;
    bool m_audioStreamEnabled = true;
    bool m_effectsEnabled = true;
    bool m_hudVisible = true;
    bool m_showNameTags = true;
};
