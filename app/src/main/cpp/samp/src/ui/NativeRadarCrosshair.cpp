#include "NativeRadarCrosshair.h"

#include <algorithm>
#include <cmath>
#include <cstdio>

#include "main.h"
#include "game/Cam.h"
#include "game/Camera.h"
#include "game/Entity/CPedGTA.h"
#include "game/Entity/CVehicleGTA.h"
#include "game/GTASAEngineApi.h"
#include "game/aimstuff.h"
#include "game/game.h"
#include "net/netgame.h"

extern CGame* pGame;
extern CNetGame* pNetGame;
extern bool g_bHudMapEnabled;

namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kWorldHalf = 3000.0f;
constexpr float kWorldSize = kWorldHalf * 2.0f;
constexpr int kMapWidth = 1024;
constexpr int kMapHeight = 1024;
constexpr size_t kMapBytesPerPixel = 4;

constexpr int kTouchPush = 2;

float ZoomScaleForMode(int zoomMode) {
    switch (zoomMode) {
        case 0: return 0.72f;  // Dekat
        case 2: return 1.45f;  // Jauh
        default: return 1.0f;  // Normal
    }
}

float ComputeSubjectHeading(CPhysical* subject) {
    if (!subject) return 0.0f;
    float heading = subject->GetHeading();
    const CVector& movement = subject->GetMoveSpeed();
    const float horizontalSpeedSq = movement.x * movement.x + movement.y * movement.y;
    constexpr float kStationarySpeedSq = 0.0004f;
    if (horizontalSpeedSq > kStationarySpeedSq) {
        return heading;
    }
    const CVector& cameraFront = CCamera::GetActiveCamera().Front;
    const float camHorizSq = cameraFront.x * cameraFront.x + cameraFront.y * cameraFront.y;
    if (camHorizSq > 0.0001f) {
        // Sama dengan konvensi CPlaceable::GetHeading(): atan2(-forward.x, forward.y)
        heading = std::atan2(-cameraFront.x, cameraFront.y);
    }
    return heading;
}

float DistSq(float x1, float y1, float x2, float y2) {
    const float dx = x1 - x2;
    const float dy = y1 - y2;
    return dx * dx + dy * dy;
}

bool PointInRect(float x, float y, const ImVec2& min, const ImVec2& max) {
    return x >= min.x && x <= max.x && y >= min.y && y <= max.y;
}
}  // namespace

void NativeRadarCrosshair::SetZoomMode(int mode) {
    m_zoomMode = std::clamp(mode, 0, 2);
}

NativeRadarCrosshair::HudLayout NativeRadarCrosshair::ComputeHudLayout(const ImVec2& displaySize) const {
    HudLayout layout{};
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    layout.scale = scale;
    layout.radarRadius = 90.0f * scale;
    layout.radarCenter = ImVec2(18.0f * scale + layout.radarRadius, 18.0f * scale + layout.radarRadius);
    layout.btnRadius = 19.0f * scale;

    if (g_bHudMapEnabled) {
        const float arcR = layout.radarRadius + 24.0f * scale;
        const float menuAngle = -0.68f;  // kanan atas busur minimap
        const float chatAngle = 0.56f;   // kanan bawah busur minimap
        layout.menuBtnCenter = ImVec2(
                layout.radarCenter.x + std::cos(menuAngle) * arcR,
                layout.radarCenter.y + std::sin(menuAngle) * arcR);
        layout.chatBtnCenter = ImVec2(
                layout.radarCenter.x + std::cos(chatAngle) * arcR,
                layout.radarCenter.y + std::sin(chatAngle) * arcR);
    } else {
        const float baseY = 18.0f * scale + layout.btnRadius;
        layout.menuBtnCenter = ImVec2(18.0f * scale + layout.btnRadius, baseY);
        layout.chatBtnCenter = ImVec2(layout.menuBtnCenter.x + layout.btnRadius * 2.0f + 12.0f * scale, baseY);
    }
    return layout;
}

NativeRadarCrosshair::LargeMapLayout NativeRadarCrosshair::ComputeLargeMapLayout(const ImVec2& displaySize) const {
    LargeMapLayout layout{};
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    layout.scale = scale;
    layout.mapSize = std::min(displaySize.x, displaySize.y) * 0.88f;
    layout.mapMin = ImVec2(
            (displaySize.x - layout.mapSize) * 0.5f,
            (displaySize.y - layout.mapSize) * 0.5f);
    layout.mapMax = ImVec2(layout.mapMin.x + layout.mapSize, layout.mapMin.y + layout.mapSize);

    const float closeW = 128.0f * scale;
    const float closeH = 44.0f * scale;
    layout.closeMin = ImVec2(36.0f * scale, displaySize.y - closeH - 32.0f * scale);
    layout.closeMax = ImVec2(layout.closeMin.x + closeW, layout.closeMin.y + closeH);
    return layout;
}

bool NativeRadarCrosshair::EnsureMapTextureLoaded(uint32_t nowMs) {
    if (m_mapTexture && m_mapTexture->raster) {
        return true;
    }
    if (m_lastMapLoadAttemptMs != 0 && (nowMs - m_lastMapLoadAttemptMs) < kMapLoadRetryIntervalMs) {
        return false;
    }
    m_lastMapLoadAttemptMs = nowMs;

    if (!g_pszStorage || !g_pszStorage[0] ||
        !RwImageCreate || !RwImageAllocatePixels || !RwImageDestroy ||
        !RwRasterCreate || !RwRasterSetFromImage) {
        return false;
    }

    char assetPath[512]{};
    std::snprintf(assetPath, sizeof(assetPath), "%sSAMP/nexion_radar/map_minimap.rgba", g_pszStorage);
    std::FILE* asset = std::fopen(assetPath, "rb");
    if (!asset) {
        return false;
    }

    RwImage* image = RwImageCreate(kMapWidth, kMapHeight, 32);
    if (!image || !RwImageAllocatePixels(image) || !image->cpPixels) {
        if (image) RwImageDestroy(image);
        std::fclose(asset);
        return false;
    }

    bool readOk = true;
    const size_t rowBytes = static_cast<size_t>(kMapWidth) * kMapBytesPerPixel;
    for (int row = 0; row < kMapHeight; ++row) {
        uint8_t* rowPixels = image->cpPixels + static_cast<size_t>(row) * image->stride;
        if (std::fread(rowPixels, 1, rowBytes, asset) != rowBytes) {
            readOk = false;
            break;
        }
    }
    std::fclose(asset);

    if (!readOk) {
        RwImageDestroy(image);
        return false;
    }

    RwRaster* raster = RwRasterCreate(
            kMapWidth, kMapHeight, 32, rwRASTERFORMAT8888 | rwRASTERTYPETEXTURE);
    if (!raster) {
        RwImageDestroy(image);
        return false;
    }

    RwRaster* uploadedRaster = RwRasterSetFromImage(raster, image);
    RwImageDestroy(image);
    if (!uploadedRaster) {
        if (RwRasterDestroy) RwRasterDestroy(raster);
        return false;
    }

    m_mapTexture = RwTextureCreate(uploadedRaster);
    if (!m_mapTexture) {
        if (RwRasterDestroy) RwRasterDestroy(uploadedRaster);
        return false;
    }

    RwTextureSetFilterMode(m_mapTexture, rwFILTERLINEAR);
    FLog("NativeRadarCrosshair: nexion_radar map_minimap.rgba loaded (%dx%d)", kMapWidth, kMapHeight);
    return true;
}

void NativeRadarCrosshair::UpdateSmoothedMotion(float targetHeading, bool inVehicle, uint32_t nowMs,
                                                float& outHeading, float& outWorldRange) {
    const float zoomMult = ZoomScaleForMode(m_zoomMode);
    const float targetRange = (inVehicle ? 540.0f : 360.0f) * zoomMult;
    if (!m_motionInitialized || (nowMs - m_lastMotionTickMs) > 250) {
        m_motionInitialized = true;
        m_smoothedHeading = targetHeading;
        m_smoothedWorldRange = targetRange;
        m_lastMotionTickMs = nowMs;
        outHeading = targetHeading;
        outWorldRange = targetRange;
        return;
    }

    const float dt = std::min(0.10f, static_cast<float>(nowMs - m_lastMotionTickMs) * 0.001f);
    m_lastMotionTickMs = nowMs;

    const float zoomBlend = 1.0f - std::exp(-3.0f * dt);
    const float headingBlend = 1.0f - std::exp(-10.0f * dt);
    m_smoothedWorldRange += (targetRange - m_smoothedWorldRange) * zoomBlend;

    float shortestAngle = std::fmod(targetHeading - m_smoothedHeading + kPi, kPi * 2.0f);
    if (shortestAngle < 0.0f) shortestAngle += kPi * 2.0f;
    shortestAngle -= kPi;
    m_smoothedHeading += shortestAngle * headingBlend;

    outHeading = m_smoothedHeading;
    outWorldRange = m_smoothedWorldRange;
}

void NativeRadarCrosshair::DrawMapTexture(ImDrawList* draw, const ImVec2& center, float radius,
                                          float mapU, float mapV, float heading, float worldRange) const {
    if (!m_mapTexture || !m_mapTexture->raster) return;

    constexpr int kSegments = 28;
    constexpr int kRings = 3;
    const float sinHeading = std::sin(heading);
    const float cosHeading = std::cos(heading);
    const float worldToUv = worldRange / kWorldSize;
    const ImTextureID texture = reinterpret_cast<ImTextureID>(m_mapTexture->raster);

    float cosSeg[kSegments + 1];
    float sinSeg[kSegments + 1];
    constexpr float kAngleStep = (2.0f * kPi) / static_cast<float>(kSegments);
    for (int i = 0; i <= kSegments; ++i) {
        const float a = -kPi + kAngleStep * static_cast<float>(i);
        cosSeg[i] = std::cos(a);
        sinSeg[i] = std::sin(a);
    }

    for (int ring = 0; ring < kRings; ++ring) {
        const float inner = radius * static_cast<float>(ring) / static_cast<float>(kRings);
        const float outer = radius * static_cast<float>(ring + 1) / static_cast<float>(kRings);
        for (int seg = 0; seg < kSegments; ++seg) {
            const ImVec2 p0(center.x + cosSeg[seg] * inner, center.y + sinSeg[seg] * inner);
            const ImVec2 p1(center.x + cosSeg[seg] * outer, center.y + sinSeg[seg] * outer);
            const ImVec2 p2(center.x + cosSeg[seg + 1] * outer, center.y + sinSeg[seg + 1] * outer);
            const ImVec2 p3(center.x + cosSeg[seg + 1] * inner, center.y + sinSeg[seg + 1] * inner);

            const float qx0 = (p0.x - center.x) / radius;
            const float qy0 = (p0.y - center.y) / radius;
            const ImVec2 uv0(
                    std::clamp(mapU + (cosHeading * qx0 + sinHeading * qy0) * worldToUv, 0.0f, 1.0f),
                    std::clamp(mapV + (-sinHeading * qx0 + cosHeading * qy0) * worldToUv, 0.0f, 1.0f));

            const float qx1 = (p1.x - center.x) / radius;
            const float qy1 = (p1.y - center.y) / radius;
            const ImVec2 uv1(
                    std::clamp(mapU + (cosHeading * qx1 + sinHeading * qy1) * worldToUv, 0.0f, 1.0f),
                    std::clamp(mapV + (-sinHeading * qx1 + cosHeading * qy1) * worldToUv, 0.0f, 1.0f));

            const float qx2 = (p2.x - center.x) / radius;
            const float qy2 = (p2.y - center.y) / radius;
            const ImVec2 uv2(
                    std::clamp(mapU + (cosHeading * qx2 + sinHeading * qy2) * worldToUv, 0.0f, 1.0f),
                    std::clamp(mapV + (-sinHeading * qx2 + cosHeading * qy2) * worldToUv, 0.0f, 1.0f));

            const float qx3 = (p3.x - center.x) / radius;
            const float qy3 = (p3.y - center.y) / radius;
            const ImVec2 uv3(
                    std::clamp(mapU + (cosHeading * qx3 + sinHeading * qy3) * worldToUv, 0.0f, 1.0f),
                    std::clamp(mapV + (-sinHeading * qx3 + cosHeading * qy3) * worldToUv, 0.0f, 1.0f));

            draw->AddImageQuad(texture, p0, p1, p2, p3, uv0, uv1, uv2, uv3, IM_COL32_WHITE);
        }
    }
}

void NativeRadarCrosshair::DrawMenuButton(ImDrawList* draw, const ImVec2& center, float radius, float scale) {
    draw->AddCircleFilled(center, radius, IM_COL32(16, 22, 32, 200), 28);
    draw->AddCircle(center, radius, IM_COL32(255, 255, 255, 165), 28, 1.3f * scale);
    const float halfW = radius * 0.42f;
    const float dy = radius * 0.28f;
    const float thick = std::max(1.8f, 2.2f * scale);
    const ImU32 lineCol = IM_COL32(248, 250, 252, 245);
    draw->AddLine(ImVec2(center.x - halfW, center.y - dy), ImVec2(center.x + halfW, center.y - dy), lineCol, thick);
    draw->AddLine(ImVec2(center.x - halfW, center.y), ImVec2(center.x + halfW, center.y), lineCol, thick);
    draw->AddLine(ImVec2(center.x - halfW, center.y + dy), ImVec2(center.x + halfW, center.y + dy), lineCol, thick);
}

void NativeRadarCrosshair::DrawChatButton(ImDrawList* draw, const ImVec2& center, float radius, float scale, bool chatVisible) {
    draw->AddCircleFilled(center, radius,
                          chatVisible ? IM_COL32(16, 22, 32, 205) : IM_COL32(16, 22, 32, 145), 28);
    draw->AddCircle(center, radius,
                    chatVisible ? IM_COL32(120, 205, 255, 210) : IM_COL32(255, 255, 255, 95), 28, 1.3f * scale);

    const ImU32 fg = chatVisible ? IM_COL32(248, 250, 252, 245) : IM_COL32(205, 212, 222, 145);
    const float bw = radius * 0.46f;
    const float bh = radius * 0.34f;
    const ImVec2 bMin(center.x - bw, center.y - bh - 1.0f * scale);
    const ImVec2 bMax(center.x + bw, center.y + bh - 1.0f * scale);
    draw->AddRect(bMin, bMax, fg, 3.0f * scale, 0, std::max(1.5f, 1.7f * scale));
    // Ekor gelembung chat
    draw->AddTriangleFilled(
            ImVec2(center.x - bw * 0.45f, bMax.y - 0.5f * scale),
            ImVec2(center.x - bw * 0.10f, bMax.y - 0.5f * scale),
            ImVec2(center.x - bw * 0.55f, bMax.y + 4.2f * scale),
            fg);
    // Tiga titik kecil di dalam gelembung
    const float dotR = std::max(1.1f, 1.35f * scale);
    const float dotY = (bMin.y + bMax.y) * 0.5f;
    draw->AddCircleFilled(ImVec2(center.x - bw * 0.42f, dotY), dotR, fg, 8);
    draw->AddCircleFilled(ImVec2(center.x, dotY), dotR, fg, 8);
    draw->AddCircleFilled(ImVec2(center.x + bw * 0.42f, dotY), dotR, fg, 8);

    // Garis miring tipis saat chat disembunyikan
    if (!chatVisible) {
        draw->AddLine(
                ImVec2(center.x - radius * 0.48f, center.y + radius * 0.48f),
                ImVec2(center.x + radius * 0.48f, center.y - radius * 0.48f),
                IM_COL32(255, 110, 110, 225),
                std::max(1.8f, 2.0f * scale));
    }
}

void NativeRadarCrosshair::DrawWaypointPin(ImDrawList* draw, const ImVec2& pos, float scale) {
    const float r = 6.5f * scale;
    draw->AddCircleFilled(pos, r + 2.0f * scale, IM_COL32(0, 0, 0, 210), 14);
    draw->AddCircleFilled(pos, r, IM_COL32(240, 68, 68, 255), 14);
    draw->AddCircleFilled(pos, r * 0.42f, IM_COL32(255, 255, 255, 255), 10);
}

ImVec2 NativeRadarCrosshair::WorldToRadar(float playerX, float playerY, float heading, float worldRange,
                                          const CVector& world, const ImVec2& center, float radius,
                                          float blipEdgePadding) {
    const float dx = world.x - playerX;
    const float dy = world.y - playerY;
    const float sinHeading = std::sin(heading);
    const float cosHeading = std::cos(heading);
    const float scale = radius / std::max(1.0f, worldRange);

    float rx = (cosHeading * dx + sinHeading * dy) * scale;
    float ry = (sinHeading * dx - cosHeading * dy) * scale;
    const float maxDist = std::max(1.0f, radius - blipEdgePadding);
    const float len = std::sqrt(rx * rx + ry * ry);
    if (len > maxDist && len > 0.001f) {
        const float clampFactor = maxDist / len;
        rx *= clampFactor;
        ry *= clampFactor;
    }
    return ImVec2(center.x + rx, center.y + ry);
}

void NativeRadarCrosshair::DrawBlip(ImDrawList* draw, const ImVec2& pos, ImU32 color, float radius) {
    draw->AddCircleFilled(pos, radius + 1.0f, IM_COL32(0, 0, 0, 200), 8);
    draw->AddCircleFilled(pos, radius, color, 8);
}

void NativeRadarCrosshair::RefreshRadarCache(const CVector& local, float scale) {
    m_vehicleBlipCount = 0;
    m_playerBlipCount = 0;
    if (!pNetGame) {
        return;
    }
    const float maxDistanceSq = kRadarCullDistance * kRadarCullDistance;
    if (CVehiclePool* vehicles = pNetGame->GetVehiclePool()) {
        for (VEHICLEID id = 0; id < MAX_VEHICLES && m_vehicleBlipCount < kMaxCachedVehicles; ++id) {
            if (!vehicles->GetSlotState(id)) continue;
            CVehicle* vehicle = vehicles->GetAt(id);
            if (!vehicle || !vehicle->m_pVehicle) continue;
            const CVector pos = vehicle->m_pVehicle->GetPosition();
            const float dx = pos.x - local.x;
            const float dy = pos.y - local.y;
            if (dx * dx + dy * dy > maxDistanceSq) continue;
            RadarBlip& blip = m_vehicleBlips[m_vehicleBlipCount++];
            blip.position = pos;
            blip.color = IM_COL32(235, 238, 244, 225);
            blip.radius = 2.6f * scale;
        }
    }
    CPlayerPool* players = pNetGame->GetPlayerPool();
    if (!players) {
        return;
    }
    for (PLAYERID id = 0; id < MAX_PLAYERS && m_playerBlipCount < kMaxCachedPlayers; ++id) {
        if (!players->GetSlotState(id)) continue;
        CRemotePlayer* remote = players->GetAt(id);
        if (!remote || !remote->IsActive() || remote->IsNPC()) continue;
        CPlayerPed* ped = remote->GetPlayerPed();
        if (!ped || !ped->m_pPed) continue;
        const CVector pos = ped->m_pPed->GetPosition();
        const float dx = pos.x - local.x;
        const float dy = pos.y - local.y;
        if (dx * dx + dy * dy > maxDistanceSq) continue;
        RadarBlip& blip = m_playerBlips[m_playerBlipCount++];
        blip.position = pos;
        blip.color = IM_COL32(60, 215, 105, 255);
        blip.radius = 3.5f * scale;
    }
}

void NativeRadarCrosshair::RenderRadar(ImDrawList* draw, const ImVec2& displaySize,
                                       bool chatVisible, bool overlayOpen) {
    if (!m_replaceRadar || !draw || !pGame || !pNetGame) return;
    if (m_largeMapOpen || overlayOpen) return;

    CPlayerPed* localPed = pGame->FindPlayerPed();
    if (!localPed || !localPed->m_pPed) return;

    m_lastDisplaySize = displaySize;
    m_hasHudLayout = true;
    const HudLayout layout = ComputeHudLayout(displaySize);
    const float scale = layout.scale;

    bool inVehicle = false;
    CPhysical* subject = localPed->m_pPed;
    if (localPed->IsInVehicle()) {
        CVehicle* currentVeh = localPed->GetCurrentVehicle();
        if (currentVeh && currentVeh->m_pVehicle) {
            subject = currentVeh->m_pVehicle;
            inVehicle = true;
        }
    }

    const CVector local = subject->GetPosition();
    const uint32_t now = GetTickCount();

    if (g_bHudMapEnabled) {
        const bool hasMapTexture = EnsureMapTextureLoaded(now);

        const float targetHeading = m_northUp ? 0.0f : ComputeSubjectHeading(subject);
        float heading = targetHeading;
        float worldRange = 360.0f * ZoomScaleForMode(m_zoomMode);
        UpdateSmoothedMotion(targetHeading, inVehicle, now, heading, worldRange);

        if (m_lastRadarCacheMs == 0 || now - m_lastRadarCacheMs >= kRadarCacheIntervalMs) {
            RefreshRadarCache(local, scale);
            m_lastRadarCacheMs = now;
        }

        const ImVec2 center = layout.radarCenter;
        const float radius = layout.radarRadius;

        draw->AddCircleFilled(center, radius, IM_COL32(20, 29, 40, hasMapTexture ? 175 : 200), 64);

        if (hasMapTexture) {
            const float mapU = std::clamp((local.x + kWorldHalf) / kWorldSize, 0.0f, 1.0f);
            const float mapV = std::clamp((kWorldHalf - local.y) / kWorldSize, 0.0f, 1.0f);
            DrawMapTexture(draw, center, radius - 1.0f * scale, mapU, mapV, heading, worldRange);
        } else {
            draw->AddLine(ImVec2(center.x - radius, center.y), ImVec2(center.x + radius, center.y),
                          IM_COL32(255, 255, 255, 26), 1.0f);
            draw->AddLine(ImVec2(center.x, center.y - radius), ImVec2(center.x, center.y + radius),
                          IM_COL32(255, 255, 255, 26), 1.0f);
        }

        const float blipPadding = 6.0f * scale;
        for (int i = 0; i < m_vehicleBlipCount; ++i) {
            const RadarBlip& blip = m_vehicleBlips[i];
            DrawBlip(draw,
                     WorldToRadar(local.x, local.y, heading, worldRange, blip.position, center, radius, blipPadding),
                     blip.color,
                     blip.radius);
        }
        for (int i = 0; i < m_playerBlipCount; ++i) {
            const RadarBlip& blip = m_playerBlips[i];
            DrawBlip(draw,
                     WorldToRadar(local.x, local.y, heading, worldRange, blip.position, center, radius, blipPadding),
                     blip.color,
                     blip.radius);
        }
        if (m_hasWaypoint) {
            DrawWaypointPin(draw,
                            WorldToRadar(local.x, local.y, heading, worldRange, m_waypointWorld, center, radius, blipPadding),
                            scale * 0.85f);
        }

        // Panah pemain relatif terhadap rotasi peta
        const float arrowSize = 9.0f * scale;
        const float arrowRotation = heading - subject->GetHeading();
        const float arrowSin = std::sin(arrowRotation);
        const float arrowCos = std::cos(arrowRotation);
        const auto rotateArrow = [&](float x, float y) {
            return ImVec2(center.x + arrowCos * x - arrowSin * y,
                          center.y + arrowSin * x + arrowCos * y);
        };
        const ImVec2 arrowTop = rotateArrow(0.0f, -arrowSize);
        const ImVec2 arrowLeft = rotateArrow(-arrowSize * 0.72f, arrowSize * 0.72f);
        const ImVec2 arrowRight = rotateArrow(arrowSize * 0.72f, arrowSize * 0.72f);
        draw->AddTriangleFilled(arrowTop, arrowLeft, arrowRight, IM_COL32(245, 248, 252, 255));
        draw->AddTriangle(arrowTop, arrowLeft, arrowRight, IM_COL32(15, 20, 28, 255), 1.6f * scale);

        // Ring luar putih tipis
        draw->AddCircle(center, radius + 1.5f * scale, IM_COL32(245, 247, 250, 232), 64, 1.8f * scale);

        // Penanda Utara ("N") berputar di tepi lingkaran
        const float northX = center.x + std::sin(heading) * radius;
        const float northY = center.y - std::cos(heading) * radius;
        const float northFontSize = 11.0f * scale;
        const float northBadgeR = 8.0f * scale;
        draw->AddCircleFilled(ImVec2(northX, northY), northBadgeR, IM_COL32(14, 20, 28, 235), 20);
        draw->AddCircle(ImVec2(northX, northY), northBadgeR, IM_COL32(245, 247, 250, 210), 20, 1.2f * scale);
        ImFont* font = ImGui::GetFont();
        const ImVec2 nSize = font ? font->CalcTextSizeA(northFontSize, 100.0f, 0.0f, "N") : ImVec2(8.0f * scale, northFontSize);
        draw->AddText(font, northFontSize,
                      ImVec2(northX - nSize.x * 0.5f, northY - nSize.y * 0.5f),
                      IM_COL32(255, 255, 255, 245), "N");
    }

    // Tombol garis-3 (Settings) & tombol Chat melengkung di samping kanan minimap
    DrawMenuButton(draw, layout.menuBtnCenter, layout.btnRadius, scale);
    DrawChatButton(draw, layout.chatBtnCenter, layout.btnRadius, scale, chatVisible);
}

void NativeRadarCrosshair::RenderLargeMap(ImDrawList* draw, const ImVec2& displaySize) {
    if (!m_largeMapOpen || !draw || !pGame || !pNetGame) return;

    m_lastDisplaySize = displaySize;
    m_hasLargeMapLayout = true;
    const LargeMapLayout layout = ComputeLargeMapLayout(displaySize);
    const float s = layout.scale;
    const uint32_t now = GetTickCount();

    const bool hasMapTexture = EnsureMapTextureLoaded(now);

    CPlayerPed* localPed = pGame->FindPlayerPed();
    if (!localPed || !localPed->m_pPed) return;

    CPhysical* subject = localPed->m_pPed;
    if (localPed->IsInVehicle()) {
        CVehicle* currentVeh = localPed->GetCurrentVehicle();
        if (currentVeh && currentVeh->m_pVehicle) {
            subject = currentVeh->m_pVehicle;
        }
    }
    const CVector local = subject->GetPosition();

    if (m_lastRadarCacheMs == 0 || now - m_lastRadarCacheMs >= kRadarCacheIntervalMs) {
        RefreshRadarCache(local, s);
        m_lastRadarCacheMs = now;
    }

    // Peta penuh transparan langsung di atas dunia game (tanpa kotak hitam di belakang laut)
    if (hasMapTexture && m_mapTexture && m_mapTexture->raster) {
        draw->AddImage(
                reinterpret_cast<ImTextureID>(m_mapTexture->raster),
                layout.mapMin,
                layout.mapMax,
                ImVec2(0.0f, 0.0f),
                ImVec2(1.0f, 1.0f),
                IM_COL32_WHITE);
    } else {
        draw->AddRectFilled(layout.mapMin, layout.mapMax, IM_COL32(18, 24, 34, 185), 10.0f * s);
    }

    auto worldToScreen = [&](const CVector& pos) {
        const float u = std::clamp((pos.x + kWorldHalf) / kWorldSize, 0.0f, 1.0f);
        const float v = std::clamp((kWorldHalf - pos.y) / kWorldSize, 0.0f, 1.0f);
        return ImVec2(layout.mapMin.x + u * layout.mapSize, layout.mapMin.y + v * layout.mapSize);
    };

    for (int i = 0; i < m_vehicleBlipCount; ++i) {
        DrawBlip(draw, worldToScreen(m_vehicleBlips[i].position), IM_COL32(235, 238, 244, 210), 2.8f * s);
    }
    for (int i = 0; i < m_playerBlipCount; ++i) {
        DrawBlip(draw, worldToScreen(m_playerBlips[i].position), IM_COL32(60, 215, 105, 255), 4.0f * s);
    }
    if (m_hasWaypoint) {
        DrawWaypointPin(draw, worldToScreen(m_waypointWorld), s * 1.15f);
    }

    // Panah lokasi pemain menghadap arah asli di peta penuh
    const ImVec2 playerScreen = worldToScreen(local);
    const float heading = -subject->GetHeading();
    const float sinH = std::sin(heading);
    const float cosH = std::cos(heading);
    const float arrow = 11.0f * s;
    const auto rot = [&](float x, float y) {
        return ImVec2(playerScreen.x + cosH * x - sinH * y, playerScreen.y + sinH * x + cosH * y);
    };
    draw->AddTriangleFilled(rot(0.0f, -arrow), rot(-arrow * 0.72f, arrow * 0.72f), rot(arrow * 0.72f, arrow * 0.72f),
                            IM_COL32(248, 250, 252, 255));
    draw->AddTriangle(rot(0.0f, -arrow), rot(-arrow * 0.72f, arrow * 0.72f), rot(arrow * 0.72f, arrow * 0.72f),
                      IM_COL32(14, 18, 26, 255), 1.8f * s);

    // Info singkat pojok kanan atas
    ImFont* font = ImGui::GetFont();
    if (font) {
        const char* hint = m_hasWaypoint ? "Ketuk tanda untuk hapus" : "Ketuk peta untuk tandai lokasi";
        const float hintFont = 14.5f * s;
        const ImVec2 hsz = font->CalcTextSizeA(hintFont, 400.0f, 0.0f, hint);
        const ImVec2 hMax(displaySize.x - 28.0f * s, 26.0f * s + hsz.y + 18.0f * s);
        const ImVec2 hMin(hMax.x - hsz.x - 28.0f * s, 26.0f * s);
        draw->AddRectFilled(hMin, hMax, IM_COL32(16, 22, 32, 215), 8.0f * s);
        draw->AddRect(hMin, hMax, IM_COL32(255, 255, 255, 45), 8.0f * s, 0, 1.0f);
        draw->AddText(font, hintFont, ImVec2(hMin.x + 14.0f * s, hMin.y + 9.0f * s), IM_COL32(245, 247, 250, 245), hint);
    }

    // Tombol "Tutup" kiri bawah (seperti "Fechar" di screenshot referensi)
    draw->AddRectFilled(layout.closeMin, layout.closeMax, IM_COL32(16, 22, 32, 228), 10.0f * s);
    draw->AddRect(layout.closeMin, layout.closeMax, IM_COL32(255, 255, 255, 65), 10.0f * s, 0, 1.2f * s);
    if (font) {
        const char* label = "Tutup";
        const float fs = 17.0f * s;
        const ImVec2 sz = font->CalcTextSizeA(fs, 200.0f, 0.0f, label);
        draw->AddText(font, fs,
                      ImVec2((layout.closeMin.x + layout.closeMax.x - sz.x) * 0.5f,
                             (layout.closeMin.y + layout.closeMax.y - sz.y) * 0.5f),
                      IM_COL32(248, 250, 252, 255), label);
    }
}

NativeRadarCrosshair::HudAction NativeRadarCrosshair::OnHudTouchEvent(int type, int posX, int posY) {
    if (!m_hasHudLayout || m_largeMapOpen || type != kTouchPush) {
        return ActionNone;
    }
    const float fx = static_cast<float>(posX);
    const float fy = static_cast<float>(posY);
    const HudLayout layout = ComputeHudLayout(m_lastDisplaySize);
    const float hitBtnR = layout.btnRadius + 10.0f * layout.scale;

    if (DistSq(fx, fy, layout.menuBtnCenter.x, layout.menuBtnCenter.y) <= hitBtnR * hitBtnR) {
        return ActionOpenSettings;
    }
    if (DistSq(fx, fy, layout.chatBtnCenter.x, layout.chatBtnCenter.y) <= hitBtnR * hitBtnR) {
        return ActionToggleChat;
    }
    if (g_bHudMapEnabled &&
        DistSq(fx, fy, layout.radarCenter.x, layout.radarCenter.y) <= layout.radarRadius * layout.radarRadius) {
        return ActionOpenLargeMap;
    }
    return ActionNone;
}

bool NativeRadarCrosshair::OnLargeMapTouchEvent(int type, int posX, int posY) {
    if (!m_largeMapOpen || !m_hasLargeMapLayout) {
        return false;
    }
    if (type != kTouchPush) {
        return true;
    }

    const float fx = static_cast<float>(posX);
    const float fy = static_cast<float>(posY);
    const LargeMapLayout layout = ComputeLargeMapLayout(m_lastDisplaySize);
    const float s = layout.scale;

    // Tombol Tutup kiri bawah
    if (PointInRect(fx, fy, ImVec2(layout.closeMin.x - 10.0f * s, layout.closeMin.y - 10.0f * s),
                    ImVec2(layout.closeMax.x + 10.0f * s, layout.closeMax.y + 10.0f * s))) {
        m_largeMapOpen = false;
        return true;
    }

    // Sentuh di dalam peta untuk set / hapus waypoint
    if (PointInRect(fx, fy, layout.mapMin, layout.mapMax)) {
        const float u = std::clamp((fx - layout.mapMin.x) / layout.mapSize, 0.0f, 1.0f);
        const float v = std::clamp((fy - layout.mapMin.y) / layout.mapSize, 0.0f, 1.0f);
        const float worldX = u * kWorldSize - kWorldHalf;
        const float worldY = kWorldHalf - v * kWorldSize;

        if (m_hasWaypoint) {
            const float curU = (m_waypointWorld.x + kWorldHalf) / kWorldSize;
            const float curV = (kWorldHalf - m_waypointWorld.y) / kWorldSize;
            const float curX = layout.mapMin.x + curU * layout.mapSize;
            const float curY = layout.mapMin.y + curV * layout.mapSize;
            const float clearR = 30.0f * s;
            if (DistSq(fx, fy, curX, curY) <= clearR * clearR) {
                m_hasWaypoint = false;
                return true;
            }
        }
        m_waypointWorld = CVector(worldX, worldY, 0.0f);
        m_hasWaypoint = true;
        return true;
    }

    // Ketuk di luar peta menutup peta penuh
    m_largeMapOpen = false;
    return true;
}

void NativeRadarCrosshair::RenderCrosshair(ImDrawList* draw, const ImVec2& displaySize) {
    if (!m_replaceCrosshair || !draw || !pGame || !pNetGame) return;
    if (m_largeMapOpen) return;

    CPlayerPed* ped = pGame->FindPlayerPed();
    if (!ped || !ped->m_pPed) return;

    const int camMode = GameGetLocalPlayerCameraMode();
    const int normalized = camMode & 0xFFFD;
    if (!(camMode == 53 || camMode == 39 || normalized == 40)) return;

    const float scale = std::max(0.75f, displaySize.y / 1080.0f);
    float radius = 18.0f * scale;
    if (ped->m_pPed) {
        radius += std::clamp(GTASAEngineApi::GetWeaponRadiusOnScreen(ped->m_pPed), 0.0f, 2.0f) * 11.0f * scale;
    }

    const ImVec2 center(displaySize.x * 0.5f, displaySize.y * 0.5f);
    const ImU32 color = IM_COL32(255, 255, 255, 230);
    const ImU32 shadow = IM_COL32(0, 0, 0, 180);
    const float gap = 7.0f * scale;
    const float len = radius;
    const float thick = 2.2f * scale;

    draw->AddLine(ImVec2(center.x - gap - len + 1.0f, center.y + 1.0f), ImVec2(center.x - gap + 1.0f, center.y + 1.0f), shadow, thick + 1.0f);
    draw->AddLine(ImVec2(center.x + gap + 1.0f, center.y + 1.0f), ImVec2(center.x + gap + len + 1.0f, center.y + 1.0f), shadow, thick + 1.0f);
    draw->AddLine(ImVec2(center.x + 1.0f, center.y - gap - len + 1.0f), ImVec2(center.x + 1.0f, center.y - gap + 1.0f), shadow, thick + 1.0f);
    draw->AddLine(ImVec2(center.x + 1.0f, center.y + gap + 1.0f), ImVec2(center.x + 1.0f, center.y + gap + len + 1.0f), shadow, thick + 1.0f);

    draw->AddLine(ImVec2(center.x - gap - len, center.y), ImVec2(center.x - gap, center.y), color, thick);
    draw->AddLine(ImVec2(center.x + gap, center.y), ImVec2(center.x + gap + len, center.y), color, thick);
    draw->AddLine(ImVec2(center.x, center.y - gap - len), ImVec2(center.x, center.y - gap), color, thick);
    draw->AddLine(ImVec2(center.x, center.y + gap), ImVec2(center.x, center.y + gap + len), color, thick);
    draw->AddCircle(center, 2.0f * scale, IM_COL32(65, 220, 230, 240), 12, 1.6f * scale);
}
