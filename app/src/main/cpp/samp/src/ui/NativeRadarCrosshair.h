#pragma once

#include <array>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

#include "imgui.h"
#include "game/Core/Vector.h"
#include "game/RW/RenderWare.h"

class NativeRadarCrosshair {
public:
    enum HudAction {
        ActionNone = 0,
        ActionOpenSettings,
        ActionToggleChat,
        ActionOpenLargeMap
    };

    bool SuppressNativeRadar() const { return m_replaceRadar; }
    bool SuppressNativeCrosshair() const { return m_replaceCrosshair; }

    void SetReplaceRadar(bool enabled) { m_replaceRadar = enabled; }
    void SetReplaceCrosshair(bool enabled) { m_replaceCrosshair = enabled; }

    bool IsLargeMapOpen() const { return m_largeMapOpen; }
    void SetLargeMapOpen(bool open) { m_largeMapOpen = open; }

    bool IsNorthUp() const { return m_northUp; }
    void SetNorthUp(bool northUp) { m_northUp = northUp; }

    int GetZoomMode() const { return m_zoomMode; }
    void SetZoomMode(int mode);

    bool HasWaypoint() const { return m_hasWaypoint; }
    void ClearWaypoint();
    void SetWaypoint(float worldX, float worldY);

    void RenderRadar(ImDrawList* draw, const ImVec2& displaySize, bool chatVisible, bool overlayOpen);
    void RenderLargeMap(ImDrawList* draw, const ImVec2& displaySize);
    void RenderCrosshair(ImDrawList* draw, const ImVec2& displaySize);

    HudAction OnHudTouchEvent(int type, int posX, int posY);
    bool OnLargeMapTouchEvent(int type, int posX, int posY);

    struct WorldPoint {
        float x = 0.0f;
        float y = 0.0f;
    };
    struct RoadGraph;

private:
    struct HudLayout {
        float scale = 1.0f;
        ImVec2 radarCenter{};
        float radarRadius = 0.0f;
        ImVec2 menuBtnCenter{};
        ImVec2 chatBtnCenter{};
        float btnRadius = 0.0f;
    };

    struct LargeMapLayout {
        float scale = 1.0f;
        ImVec2 mapMin{};
        ImVec2 mapMax{};
        float mapSize = 0.0f;
        ImVec2 closeMin{};
        ImVec2 closeMax{};
    };

    HudLayout ComputeHudLayout(const ImVec2& displaySize) const;
    LargeMapLayout ComputeLargeMapLayout(const ImVec2& displaySize) const;

    bool EnsureMapTextureLoaded(uint32_t nowMs);
    void EnsureRoadGraphLoaded(uint32_t nowMs);
    void MaybeUpdateGpsRoute(const CVector& local, uint32_t nowMs);
    void DrawGpsRouteOnRadar(ImDrawList* draw, const ImVec2& center, float radius,
                             float playerX, float playerY, float heading, float worldRange, float scale);
    void DrawGpsRouteOnLargeMap(ImDrawList* draw, const LargeMapLayout& layout,
                                float playerX, float playerY);

    void UpdateSmoothedMotion(float targetHeading, bool inVehicle, uint32_t nowMs,
                              float& outHeading, float& outWorldRange);
    void DrawMapTexture(ImDrawList* draw, const ImVec2& center, float radius,
                        float mapU, float mapV, float heading, float worldRange) const;

    static void DrawMenuButton(ImDrawList* draw, const ImVec2& center, float radius, float scale);
    static void DrawChatButton(ImDrawList* draw, const ImVec2& center, float radius, float scale, bool chatVisible);
    static void DrawWaypointPin(ImDrawList* draw, const ImVec2& pos, float scale);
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
    static constexpr uint32_t kGraphLoadRetryIntervalMs = 4000;
    static constexpr float kRadarCullDistance = 900.0f;

    bool m_replaceRadar = true;
    bool m_replaceCrosshair = true;
    bool m_largeMapOpen = false;
    bool m_northUp = false;
    int m_zoomMode = 1;  // 0 = Dekat, 1 = Normal, 2 = Jauh

    bool m_hasWaypoint = false;
    CVector m_waypointWorld{};

    RwTexture* m_mapTexture = nullptr;
    uint32_t m_lastMapLoadAttemptMs = 0;

    // GTA 5-style GPS road graph & active route
    std::mutex m_gpsMutex;
    std::shared_ptr<const RoadGraph> m_roadGraph;
    bool m_graphLoading = false;
    uint32_t m_lastGraphAttemptMs = 0;

    std::vector<WorldPoint> m_activeRoute;
    bool m_routeCalculating = false;
    uint32_t m_routeGeneration = 0;
    uint32_t m_lastRouteCalcMs = 0;
    float m_lastRouteStartX = 0.0f;
    float m_lastRouteStartY = 0.0f;
    bool m_hasRouteOrigin = false;

    bool m_motionInitialized = false;
    float m_smoothedHeading = 0.0f;
    float m_smoothedWorldRange = 360.0f;
    uint32_t m_lastMotionTickMs = 0;

    ImVec2 m_lastDisplaySize{1920.0f, 1080.0f};
    bool m_hasHudLayout = false;
    bool m_hasLargeMapLayout = false;

    uint32_t m_lastRadarCacheMs = 0;
    int m_vehicleBlipCount = 0;
    int m_playerBlipCount = 0;
    std::array<RadarBlip, kMaxCachedVehicles> m_vehicleBlips{};
    std::array<RadarBlip, kMaxCachedPlayers> m_playerBlips{};

    // GTA 5 Large Map zoom/pan & category legend state
    float m_mapZoom = 1.0f;
    float m_mapCenterU = 0.5f;
    float m_mapCenterV = 0.5f;
    bool m_mapDragging = false;
    bool m_mapMoved = false;
    float m_dragStartX = 0.0f;
    float m_dragStartY = 0.0f;
    float m_dragLastX = 0.0f;
    float m_dragLastY = 0.0f;
    int m_selectedCategory = 1; // Default Toko 24/7
    int m_selectedPoiIdx = 0;
};
