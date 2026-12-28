#pragma once

#include <array>
#include <cstdint>

#include "imgui.h"
#include "game/Core/Vector.h"
#include "game/RW/RenderWare.h"

class NativeRadarCrosshair {
public:
    bool SuppressNativeRadar() const { return m_replaceRadar; }
    bool SuppressNativeCrosshair() const { return m_replaceCrosshair; }

    void SetReplaceRadar(bool enabled) { m_replaceRadar = enabled; }
    void SetReplaceCrosshair(bool enabled) { m_replaceCrosshair = enabled; }

    void RenderRadar(ImDrawList* draw, const ImVec2& displaySize);
    void RenderCrosshair(ImDrawList* draw, const ImVec2& displaySize);

private:
    bool EnsureMapTextureLoaded(uint32_t nowMs);
    void UpdateSmoothedMotion(float targetHeading, bool inVehicle, uint32_t nowMs,
                              float& outHeading, float& outWorldRange);
    void DrawMapTexture(ImDrawList* draw, const ImVec2& center, float radius,
                        float mapU, float mapV, float heading, float worldRange) const;

    static ImVec2 WorldToRadar(float playerX, float playerY, float heading, float worldRange,
                               const CVector& world, const ImVec2& center, float radius,
                               float blipEdgePadding);
    static void DrawBlip(ImDrawList* draw, const ImVec2& pos, ImU32 color, float radius);
    void RefreshRadarCache(const CVector& local, float scale);

    struct RadarBlip {
        CVector position{};
        ImU32 color = 0;
        float radius = 0.0f;
    };

    static constexpr int kMaxCachedVehicles = 96;
    static constexpr int kMaxCachedPlayers = 64;
    static constexpr uint32_t kRadarCacheIntervalMs = 125;
    static constexpr uint32_t kMapLoadRetryIntervalMs = 1500;
    static constexpr float kRadarCullDistance = 650.0f;

    bool m_replaceRadar = true;
    bool m_replaceCrosshair = true;

    RwTexture* m_mapTexture = nullptr;
    uint32_t m_lastMapLoadAttemptMs = 0;

    bool m_motionInitialized = false;
    float m_smoothedHeading = 0.0f;
    float m_smoothedWorldRange = 360.0f;
    uint32_t m_lastMotionTickMs = 0;

    uint32_t m_lastRadarCacheMs = 0;
    int m_vehicleBlipCount = 0;
    int m_playerBlipCount = 0;
    std::array<RadarBlip, kMaxCachedVehicles> m_vehicleBlips{};
    std::array<RadarBlip, kMaxCachedPlayers> m_playerBlips{};
};
