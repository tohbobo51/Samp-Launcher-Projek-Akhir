#include "NativeChatBox.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>

#include "settings.h"

extern CSettings* pSettings;

namespace {
constexpr ImU32 kBoxBackground = IM_COL32(0, 0, 0, 0);
constexpr ImU32 kBoxBorder = IM_COL32(0, 0, 0, 0);
constexpr ImU32 kScrollbarTrack = IM_COL32(0, 0, 0, 0);
constexpr ImU32 kScrollbarThumb = IM_COL32(255, 255, 255, 95);
constexpr ImU32 kInputBackground = IM_COL32(12, 22, 36, 215);
constexpr ImU32 kInputBorder = IM_COL32(19, 152, 246, 185);
constexpr ImU32 kTextShadow = IM_COL32(0, 0, 0, 220);

constexpr int kTouchPop = 1;
constexpr int kTouchPush = 2;
constexpr int kTouchMove = 3;

int HexDigit(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return 10 + (c - 'a');
    if (c >= 'A' && c <= 'F') return 10 + (c - 'A');
    return -1;
}

bool ParseHexColorTag(const char* p, ImU32& outColor, ImU32 alphaSource) {
    if (!p || p[0] != '{') return false;
    for (int i = 1; i <= 7; ++i) {
        if (!p[i]) return false;
    }
    if (p[7] != '}') return false;
    int d[6];
    for (int i = 0; i < 6; ++i) {
        d[i] = HexDigit(p[1 + i]);
        if (d[i] < 0) return false;
    }
    const ImU32 r = static_cast<ImU32>((d[0] << 4) | d[1]);
    const ImU32 g = static_cast<ImU32>((d[2] << 4) | d[3]);
    const ImU32 b = static_cast<ImU32>((d[4] << 4) | d[5]);
    const ImU32 a = (alphaSource >> IM_COL32_A_SHIFT) & 0xFFu;
    outColor = IM_COL32(r, g, b, a);
    return true;
}

int Utf8CharLen(const char* p) {
    if (!p || !p[0]) return 0;
    const unsigned char c = static_cast<unsigned char>(p[0]);
    if (c < 0x80) return 1;
    if ((c & 0xE0) == 0xC0 && p[1]) return 2;
    if ((c & 0xF0) == 0xE0 && p[1] && p[2]) return 3;
    if ((c & 0xF8) == 0xF0 && p[1] && p[2] && p[3]) return 4;
    return 1;
}

struct ColoredSpan {
    int startByte;
    int endByte;
    ImU32 color;
};

struct VisualLine {
    int msgLogicalIndex;
    std::vector<ColoredSpan> spans;
};

void BuildVisualLinesForMessage(
        const char* text,
        ImU32 baseColor,
        int msgLogicalIndex,
        ImFont* font,
        float fontSize,
        float maxWidth,
        std::vector<VisualLine>& outLines) {
    if (!text) return;
    if (!text[0]) {
        VisualLine empty{};
        empty.msgLogicalIndex = msgLogicalIndex;
        outLines.push_back(std::move(empty));
        return;
    }

    VisualLine cur{};
    cur.msgLogicalIndex = msgLogicalIndex;
    float curX = 0.0f;
    ImU32 curColor = baseColor;

    int i = 0;
    const int len = static_cast<int>(std::strlen(text));

    auto flushLine = [&]() {
        outLines.push_back(std::move(cur));
        cur = VisualLine{};
        cur.msgLogicalIndex = msgLogicalIndex;
        curX = 0.0f;
    };

    auto appendSpan = [&](int s, int e, ImU32 color) {
        if (e <= s) return;
        if (!cur.spans.empty() && cur.spans.back().endByte == s && cur.spans.back().color == color) {
            cur.spans.back().endByte = e;
        } else {
            cur.spans.push_back(ColoredSpan{s, e, color});
        }
    };

    while (i < len) {
        if (text[i] == '\n') {
            flushLine();
            ++i;
            continue;
        }
        if (text[i] == '\r') {
            ++i;
            continue;
        }

        ImU32 parsedColor = 0;
        if (text[i] == '{' && ParseHexColorTag(text + i, parsedColor, baseColor)) {
            curColor = parsedColor;
            i += 8;
            continue;
        }

        // Handle leading spaces cleanly without wrapping empty whitespace awkwardly
        if (text[i] == ' ') {
            const float spaceW = font->CalcTextSizeA(fontSize, 10000.0f, 0.0f, " ", nullptr).x;
            if (curX > 0.0f && curX + spaceW <= maxWidth) {
                appendSpan(i, i + 1, curColor);
                curX += spaceW;
            } else if (curX > 0.0f) {
                flushLine();
            }
            ++i;
            continue;
        }

        // Read contiguous token until space, newline, or hex color tag
        const int tokStart = i;
        while (i < len && text[i] != ' ' && text[i] != '\n' && text[i] != '\r') {
            ImU32 nextCol = 0;
            if (text[i] == '{' && ParseHexColorTag(text + i, nextCol, baseColor)) {
                break;
            }
            i += Utf8CharLen(text + i);
        }
        const int tokEnd = i;
        if (tokEnd <= tokStart) {
            continue;
        }

        const float tokW = font->CalcTextSizeA(fontSize, 10000.0f, 0.0f, text + tokStart, text + tokEnd).x;
        if (curX > 0.0f && curX + tokW <= maxWidth) {
            appendSpan(tokStart, tokEnd, curColor);
            curX += tokW;
            continue;
        }

        // Token didn't fit on current non-empty line -> wrap to next line first
        if (curX > 0.0f) {
            flushLine();
        }

        // If token fits within full line width, place it whole
        if (tokW <= maxWidth) {
            appendSpan(tokStart, tokEnd, curColor);
            curX += tokW;
            continue;
        }

        // Hard character-wrap very long single tokens inside maxWidth
        int p = tokStart;
        while (p < tokEnd) {
            int segEnd = p;
            float segW = 0.0f;
            while (segEnd < tokEnd) {
                const int chLen = Utf8CharLen(text + segEnd);
                const float chW = font->CalcTextSizeA(
                        fontSize, 10000.0f, 0.0f, text + segEnd, text + segEnd + chLen).x;
                if (segEnd > p && curX + segW + chW > maxWidth) {
                    break;
                }
                segW += chW;
                segEnd += chLen;
                if (curX + segW >= maxWidth) {
                    break;
                }
            }
            if (segEnd == p) {
                segEnd += Utf8CharLen(text + p);
            }
            appendSpan(p, segEnd, curColor);
            p = segEnd;
            if (p < tokEnd) {
                flushLine();
            } else {
                curX += font->CalcTextSizeA(fontSize, 10000.0f, 0.0f, text + tokStart, text + segEnd).x;
            }
        }
    }

    if (!cur.spans.empty() || outLines.empty()) {
        outLines.push_back(std::move(cur));
    }
}

void DrawVisualLineShadowed(
        ImDrawList* draw,
        ImFont* font,
        float fontSize,
        const ImVec2& pos,
        const char* baseText,
        const VisualLine& vline) {
    float x = pos.x;
    for (const ColoredSpan& span : vline.spans) {
        const char* s = baseText + span.startByte;
        const char* e = baseText + span.endByte;
        if (e <= s) continue;
        draw->AddText(font, fontSize, ImVec2(x + 1.3f, pos.y + 1.3f), kTextShadow, s, e);
        draw->AddText(font, fontSize, ImVec2(x, pos.y), span.color, s, e);
        x += font->CalcTextSizeA(fontSize, 10000.0f, 0.0f, s, e).x;
    }
}
bool IsDigitChar(char c) {
    return c >= '0' && c <= '9';
}

bool MatchLeadingColorTag(const char* p) {
    if (!p || p[0] != '{') return false;
    for (int i = 1; i <= 6; ++i) {
        if (HexDigit(p[i]) < 0) return false;
    }
    return p[7] == '}';
}

// Hapus awalan timestamp seperti "[12:34:56] " atau "{AAAAAA}[12:34]{FFFFFF} "
// tanpa merusak tag warna isi pesan.
void StripLeadingTimestamp(const char* src, char* dst, int dstSize) {
    if (!dst || dstSize <= 0) return;
    if (!src) {
        dst[0] = '\0';
        return;
    }
    const char* p = src;
    char savedTag[9]{};
    bool hasSavedTag = false;
    if (MatchLeadingColorTag(p)) {
        std::memcpy(savedTag, p, 8);
        savedTag[8] = '\0';
        hasSavedTag = true;
        p += 8;
    }
    const char* afterSpaces = p;
    while (*afterSpaces == ' ') ++afterSpaces;

    bool matched = false;
    const char* tsEnd = afterSpaces;
    if (*afterSpaces == '[' &&
        IsDigitChar(afterSpaces[1]) && IsDigitChar(afterSpaces[2]) &&
        afterSpaces[3] == ':' &&
        IsDigitChar(afterSpaces[4]) && IsDigitChar(afterSpaces[5])) {
        if (afterSpaces[6] == ']') {
            matched = true;
            tsEnd = afterSpaces + 7;
        } else if (afterSpaces[6] == ':' &&
                   IsDigitChar(afterSpaces[7]) && IsDigitChar(afterSpaces[8]) &&
                   afterSpaces[9] == ']') {
            matched = true;
            tsEnd = afterSpaces + 10;
        }
    }

    if (!matched) {
        std::strncpy(dst, src, static_cast<size_t>(dstSize - 1));
        dst[dstSize - 1] = '\0';
        return;
    }

    while (*tsEnd == ' ') ++tsEnd;
    if (hasSavedTag && !MatchLeadingColorTag(tsEnd)) {
        std::snprintf(dst, static_cast<size_t>(dstSize), "%s%s", savedTag, tsEnd);
    } else {
        std::strncpy(dst, tsEnd, static_cast<size_t>(dstSize - 1));
        dst[dstSize - 1] = '\0';
    }
}
}  // namespace

void NativeChatBox::SetFontScaleMode(int mode) {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_fontScaleMode = std::clamp(mode, 0, 2);
}

void NativeChatBox::RequestOpenKeyboard() {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_openKeyboardRequested = true;
}

void NativeChatBox::SetInputActive(bool active) {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_inputActive = active;
    if (!active) {
        m_inputDraft[0] = '\0';
    }
}

void NativeChatBox::SetInputDraft(const char* draft) {
    std::lock_guard<std::mutex> lock(m_mutex);
    CopyText(m_inputDraft.data(), kMaxDraft, draft ? draft : "");
}

void NativeChatBox::AddClientMessage(const char* text, ImU32 color) {
    AddLine(text, color);
}

void NativeChatBox::AddPlayerMessage(const char* nick, const char* text, ImU32 nickColor) {
    char line[kMaxText]{};
    std::snprintf(line, sizeof(line), "%s: %s", nick ? nick : "", text ? text : "");
    AddLine(line, nickColor);
}

void NativeChatBox::AddInfoMessage(const char* fmt, ...) {
    va_list args;
    va_start(args, fmt);
    AddFormatted(IM_COL32(0, 210, 210, 255), fmt, args);
    va_end(args);
}

void NativeChatBox::AddDebugMessage(const char* fmt, ...) {
    va_list args;
    va_start(args, fmt);
    AddFormatted(IM_COL32(195, 195, 195, 255), fmt, args);
    va_end(args);
}

void NativeChatBox::AddLine(const char* text, ImU32 color) {
    std::lock_guard<std::mutex> lock(m_mutex);
    int slot = 0;
    if (m_count == kMaxLines) {
        slot = m_start;
        m_start = (m_start + 1) % kMaxLines;
    } else {
        slot = (m_start + m_count) % kMaxLines;
        ++m_count;
    }

    char cleaned[kMaxText]{};
    StripLeadingTimestamp(text ? text : "", cleaned, sizeof(cleaned));
    CopyText(m_lines[slot].text, kMaxText, cleaned);
    m_lines[slot].color = color;
    if (m_scrollOffsetLines > 0) {
        m_scrollOffsetLines = std::min(m_scrollOffsetLines + 1, std::max(0, m_maxScrollLines));
    }
}

void NativeChatBox::AddFormatted(ImU32 color, const char* fmt, va_list args) {
    char line[kMaxText]{};
    std::vsnprintf(line, sizeof(line), fmt ? fmt : "", args);
    AddLine(line, color);
}

int NativeChatBox::PhysicalIndex(int logicalIndex) const {
    return (m_start + logicalIndex) % kMaxLines;
}

void NativeChatBox::CopyText(char* dst, int dstSize, const char* src) {
    if (!dst || dstSize <= 0) return;
    if (!src) {
        dst[0] = '\0';
        return;
    }
    std::strncpy(dst, src, static_cast<size_t>(dstSize - 1));
    dst[dstSize - 1] = '\0';
}

bool NativeChatBox::OnTouchEvent(int type, int posX, int posY) {
    std::lock_guard<std::mutex> lock(m_mutex);
    if (!m_visible || !m_hasLayout) {
        m_touchCaptured = false;
        return false;
    }

    const float fx = static_cast<float>(posX);
    const float fy = static_cast<float>(posY);
    const bool inside =
            fx >= m_lastOrigin.x && fx <= m_lastOrigin.x + m_lastSize.x &&
            fy >= m_lastOrigin.y && fy <= m_lastOrigin.y + m_lastSize.y;

    if (type == kTouchPush) {
        if (!inside) {
            return false;
        }
        m_touchCaptured = true;
        m_touchDidDrag = false;
        m_lastTouchY = fy;
        m_dragAccumPx = 0.0f;
        m_totalDragPx = 0.0f;
        return true;
    }

    if (!m_touchCaptured) {
        return false;
    }

    if (type == kTouchMove) {
        const float dy = fy - m_lastTouchY;
        m_lastTouchY = fy;
        m_dragAccumPx += dy;
        m_totalDragPx += std::fabs(dy);

        const float dragThreshold = std::max(12.0f, 16.0f * m_lastScale);
        if (m_totalDragPx >= dragThreshold) {
            m_touchDidDrag = true;
        }

        const float stepPx = std::max(16.0f, m_lastFontSize * 0.85f);
        if (std::fabs(m_dragAccumPx) >= stepPx) {
            const int steps = static_cast<int>(m_dragAccumPx / stepPx);
            m_dragAccumPx -= static_cast<float>(steps) * stepPx;
            if (steps != 0) {
                // Dragging finger down (+dy) scrolls up toward older chat messages
                m_scrollOffsetLines = std::clamp(
                        m_scrollOffsetLines + steps, 0, std::max(0, m_maxScrollLines));
            }
        }
        return true;
    }

    if (type == kTouchPop) {
        m_touchCaptured = false;
        const float tapThreshold = std::max(14.0f, 20.0f * m_lastScale);
        if (!m_touchDidDrag && m_totalDragPx < tapThreshold && inside) {
            m_openKeyboardRequested = true;
        }
        return true;
    }

    return true;
}

bool NativeChatBox::ConsumeOpenKeyboardRequest() {
    std::lock_guard<std::mutex> lock(m_mutex);
    const bool requested = m_openKeyboardRequested;
    m_openKeyboardRequested = false;
    return requested;
}

void NativeChatBox::ResolveLayout(const ImVec2& displaySize, ImVec2& origin, ImVec2& size,
                                  float& fontSize, int& maxMessages) const {
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    const float fontMult = (m_fontScaleMode == 0) ? 0.84f : (m_fontScaleMode == 2 ? 1.18f : 1.0f);
    fontSize = 24.0f * scale * fontMult;
    maxMessages = 15;

    if (pSettings) {
        maxMessages = std::clamp(pSettings->Get().iChatMaxMessages, 5, 25);
    }

    // Posisikan kotak chat rapi di sebelah kanan minimap + tombol lengkung kiri atas.
    const float x = std::max(displaySize.x * 0.205f, 368.0f * scale);
    const float y = 14.0f * scale;
    const float width = std::clamp(displaySize.x * 0.46f, 440.0f * scale, 1020.0f * scale);
    const float height = std::clamp(displaySize.y * 0.28f, 210.0f * scale, 300.0f * scale);

    origin = ImVec2(x, y);
    size = ImVec2(std::min(width, std::max(220.0f, displaySize.x - x - 16.0f * scale)), height);
}

void NativeChatBox::Render(ImDrawList* draw, const ImVec2& displaySize) {
    if (!m_visible || !draw) return;

    ImFont* font = ImGui::GetFont();
    if (!font) return;

    ImVec2 origin{};
    ImVec2 size{};
    float fontSize = 0.0f;
    int maxMessages = 0;
    ResolveLayout(displaySize, origin, size, fontSize, maxMessages);

    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.50f);
    const float rounding = 10.0f * scale;
    const float paddingX = 12.0f * scale;
    const float paddingY = 8.0f * scale;
    const float scrollbarReserve = 10.0f * scale;
    const float wrapWidth = std::max(40.0f, size.x - paddingX * 2.0f - scrollbarReserve);
    const float lineHeight = fontSize * 1.18f;

    const ImVec2 boxMax(origin.x + size.x, origin.y + size.y);
    const ImVec2 contentMin(origin.x + paddingX, origin.y + paddingY);
    const ImVec2 contentMax(boxMax.x - paddingX - scrollbarReserve, boxMax.y - paddingY);

    std::vector<Line> snapshotLines;
    char draftSnapshot[kMaxDraft]{};
    bool inputActiveSnapshot = false;
    int scrollOffset = 0;

    {
        std::lock_guard<std::mutex> lock(m_mutex);
        m_lastOrigin = origin;
        m_lastSize = size;
        m_lastFontSize = fontSize;
        m_lastScale = scale;
        m_hasLayout = true;

        snapshotLines.reserve(static_cast<size_t>(m_count));
        for (int i = 0; i < m_count; ++i) {
            snapshotLines.push_back(m_lines[PhysicalIndex(i)]);
        }
        CopyText(draftSnapshot, sizeof(draftSnapshot), m_inputDraft.data());
        inputActiveSnapshot = m_inputActive;
        scrollOffset = m_scrollOffsetLines;
    }

    // Background kotak chat dibuat transparan penuh (opacity 0) sesuai permintaan.
    // Area clip, scroll, dan tap-to-type tetap aktif pada bounds [origin, boxMax].
    if ((kBoxBackground & IM_COL32_A_MASK) != 0) {
        draw->AddRectFilled(origin, boxMax, kBoxBackground, rounding);
    }
    if ((kBoxBorder & IM_COL32_A_MASK) != 0) {
        draw->AddRect(origin, boxMax, kBoxBorder, rounding, 0, 1.2f * scale);
    }

    std::vector<VisualLine> visualLines;
    visualLines.reserve(snapshotLines.size() * 2);
    for (int i = 0; i < static_cast<int>(snapshotLines.size()); ++i) {
        BuildVisualLinesForMessage(
                snapshotLines[i].text,
                snapshotLines[i].color,
                i,
                font,
                fontSize,
                wrapWidth,
                visualLines);
    }

    const float contentHeight = std::max(lineHeight, contentMax.y - contentMin.y);
    const int visibleCapacity = std::max(1, static_cast<int>(std::floor(contentHeight / lineHeight)));
    const int totalVisual = static_cast<int>(visualLines.size());
    const int maxScroll = std::max(0, totalVisual - visibleCapacity);

    scrollOffset = std::clamp(scrollOffset, 0, maxScroll);
    {
        std::lock_guard<std::mutex> lock(m_mutex);
        m_maxScrollLines = maxScroll;
        m_scrollOffsetLines = std::clamp(m_scrollOffsetLines, 0, maxScroll);
        scrollOffset = m_scrollOffsetLines;
    }

    // Gambar teks chat strictly di dalam area kotak (tidak bisa keluar kotak)
    draw->PushClipRect(contentMin, contentMax, true);
    if (totalVisual > 0) {
        const int endIdx = std::max(0, totalVisual - 1 - scrollOffset);
        float y = contentMax.y - lineHeight;
        for (int idx = endIdx; idx >= 0; --idx) {
            if (y + lineHeight <= contentMin.y) {
                break;
            }
            const VisualLine& vline = visualLines[idx];
            const char* rawText = snapshotLines[vline.msgLogicalIndex].text;
            DrawVisualLineShadowed(draw, font, fontSize, ImVec2(contentMin.x, y), rawText, vline);
            y -= lineHeight;
        }
    }
    draw->PopClipRect();

    // Scrollbar kanan saat isi chat bisa di-scroll
    if (maxScroll > 0) {
        const float trackX1 = boxMax.x - 7.0f * scale;
        const float trackX2 = boxMax.x - 3.5f * scale;
        const float trackY1 = origin.y + paddingY;
        const float trackY2 = boxMax.y - paddingY;
        const float trackH = std::max(10.0f, trackY2 - trackY1);

        if ((kScrollbarTrack & IM_COL32_A_MASK) != 0) {
            draw->AddRectFilled(
                    ImVec2(trackX1, trackY1),
                    ImVec2(trackX2, trackY2),
                    kScrollbarTrack,
                    2.0f * scale);
        }

        const float ratio = static_cast<float>(visibleCapacity) / static_cast<float>(totalVisual);
        const float thumbH = std::clamp(trackH * ratio, 18.0f * scale, trackH);
        const float scrollFraction = 1.0f - (static_cast<float>(scrollOffset) / static_cast<float>(maxScroll));
        const float thumbY1 = trackY1 + scrollFraction * (trackH - thumbH);

        draw->AddRectFilled(
                ImVec2(trackX1, thumbY1),
                ImVec2(trackX2, thumbY1 + thumbH),
                kScrollbarThumb,
                2.0f * scale);
    }

    // Pratinjau teks yang sedang diketik SEBELUM dikirim
    if (inputActiveSnapshot) {
        const float draftBarH = 36.0f * scale;
        const ImVec2 inputMin(origin.x, boxMax.y + 6.0f * scale);
        const ImVec2 inputMax(boxMax.x, inputMin.y + draftBarH);
        const ImVec2 inputPadMin(inputMin.x + 12.0f * scale, inputMin.y + 4.0f * scale);
        const ImVec2 inputPadMax(inputMax.x - 12.0f * scale, inputMax.y - 4.0f * scale);

        draw->AddRectFilled(inputMin, inputMax, kInputBackground, 8.0f * scale);
        draw->AddRect(inputMin, inputMax, kInputBorder, 8.0f * scale, 0, 1.3f * scale);

        const auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::steady_clock::now().time_since_epoch()).count();
        const bool caretVisible = ((ms / 450) % 2) == 0;

        char displayBuf[kMaxDraft + 8]{};
        ImU32 textColor = IM_COL32(255, 255, 255, 255);
        if (draftSnapshot[0] != '\0') {
            std::snprintf(displayBuf, sizeof(displayBuf), "%s%s", draftSnapshot, caretVisible ? "|" : "");
        } else {
            textColor = IM_COL32(205, 222, 240, 210);
            std::snprintf(displayBuf, sizeof(displayBuf), "%sKetik pesan atau /perintah...", caretVisible ? "| " : "");
        }

        const float draftFontSize = fontSize * 0.92f;
        const float availW = std::max(24.0f, inputPadMax.x - inputPadMin.x);
        const float textW = font->CalcTextSizeA(draftFontSize, 10000.0f, 0.0f, displayBuf).x;
        const float textX = textW > availW ? (inputPadMax.x - textW) : inputPadMin.x;
        const float textY = inputMin.y + (draftBarH - draftFontSize) * 0.5f;

        draw->PushClipRect(inputPadMin, inputPadMax, true);
        draw->AddText(font, draftFontSize, ImVec2(textX + 1.0f, textY + 1.0f), kTextShadow, displayBuf);
        draw->AddText(font, draftFontSize, ImVec2(textX, textY), textColor, displayBuf);
        draw->PopClipRect();
    }
}
