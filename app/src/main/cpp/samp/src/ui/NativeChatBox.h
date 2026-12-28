#pragma once

#include <array>
#include <cstdarg>
#include <cstdint>
#include <mutex>

#include "imgui.h"

class NativeChatBox {
public:
    static constexpr int kMaxLines = 128;
    static constexpr int kMaxText = 256;
    static constexpr int kMaxDraft = 256;

    void AddClientMessage(const char* text, ImU32 color);
    void AddPlayerMessage(const char* nick, const char* text, ImU32 nickColor);
    void AddInfoMessage(const char* fmt, ...);
    void AddDebugMessage(const char* fmt, ...);

    void SetVisible(bool visible) { m_visible = visible; }
    bool IsVisible() const { return m_visible; }
    void ToggleVisible() { m_visible = !m_visible; }
    int GetFontScaleMode() const { return m_fontScaleMode; }
    void SetFontScaleMode(int mode);
    void RequestOpenKeyboard();

    void SetInputActive(bool active);
    bool IsInputActive() const { return m_inputActive; }
    void SetInputDraft(const char* draft);

    bool OnTouchEvent(int type, int posX, int posY);
    bool ConsumeOpenKeyboardRequest();

    void Render(ImDrawList* draw, const ImVec2& displaySize);

private:
    struct Line {
        char text[kMaxText]{};
        ImU32 color{};
    };

    void AddLine(const char* text, ImU32 color);
    void AddFormatted(ImU32 color, const char* fmt, va_list args);
    int PhysicalIndex(int logicalIndex) const;
    void ResolveLayout(const ImVec2& displaySize, ImVec2& origin, ImVec2& size,
                       float& fontSize, int& maxMessages) const;
    static void CopyText(char* dst, int dstSize, const char* src);

    mutable std::mutex m_mutex;
    std::array<Line, kMaxLines> m_lines{};
    std::array<char, kMaxDraft> m_inputDraft{};
    int m_start = 0;
    int m_count = 0;
    int m_scrollOffsetLines = 0;
    int m_maxScrollLines = 0;
    int m_fontScaleMode = 1;  // 0 = Kecil, 1 = Normal, 2 = Besar
    bool m_visible = true;
    bool m_inputActive = false;

    ImVec2 m_lastOrigin{160.0f, 14.0f};
    ImVec2 m_lastSize{840.0f, 280.0f};
    float m_lastFontSize = 25.0f;
    float m_lastScale = 1.0f;
    bool m_hasLayout = false;

    bool m_touchCaptured = false;
    bool m_touchDidDrag = false;
    float m_lastTouchY = 0.0f;
    float m_dragAccumPx = 0.0f;
    float m_totalDragPx = 0.0f;
    bool m_openKeyboardRequested = false;
};
