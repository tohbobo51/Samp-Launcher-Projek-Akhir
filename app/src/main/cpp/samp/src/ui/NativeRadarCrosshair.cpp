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
constexpr float kOnFootRange = 360.0f;
constexpr float kVehicleRange = 540.0f;
constexpr int kMapWidth = 1024;
constexpr int kMapHeight = 1024;
constexpr size_t kMapBytesPerPixel = 4;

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
}  // namespace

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
    const float targetRange = inVehicle ? kVehicleRange : kOnFootRange;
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

void NativeRadarCrosshair::RenderRadar(ImDrawList* draw, const ImVec2& displaySize) {
    if (!g_bHudMapEnabled || !m_replaceRadar || !draw || !pGame || !pNetGame) return;
    CPlayerPed* localPed = pGame->FindPlayerPed();
    if (!localPed || !localPed->m_pPed) return;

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
    const float scale = std::max(0.75f, displaySize.y / 1080.0f);
    const uint32_t now = GetTickCount();

    const bool hasMapTexture = EnsureMapTextureLoaded(now);

    const float targetHeading = ComputeSubjectHeading(subject);
    float heading = targetHeading;
    float worldRange = inVehicle ? kVehicleRange : kOnFootRange;
    UpdateSmoothedMotion(targetHeading, inVehicle, now, heading, worldRange);

    if (m_lastRadarCacheMs == 0 || now - m_lastRadarCacheMs >= kRadarCacheIntervalMs) {
        RefreshRadarCache(local, scale);
        m_lastRadarCacheMs = now;
    }

    const float size = 188.0f * scale;
    const ImVec2 origin(28.0f * scale, displaySize.y - size - 30.0f * scale);
    const ImVec2 center(origin.x + size * 0.5f, origin.y + size * 0.5f);
    const float radius = size * 0.5f;

    // Latar air / fallback gelap agar garis pantai HD map terlihat jelas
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

    // Panah pemain mengikuti rotasi relatif terhadap kamera/peta (sesuai nexion_minimap)
    const float arrowSize = 9.5f * scale;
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

    // Ring luar putih bersih
    draw->AddCircle(center, radius + 1.5f * scale, IM_COL32(245, 247, 250, 232), 64, 1.8f * scale);

    // Penanda Utara ("N") berputar mengikuti arah utara asli di tepi lingkaran
    const float northX = center.x + std::sin(heading) * radius;
    const float northY = center.y - std::cos(heading) * radius;
    const float northFontSize = 11.5f * scale;
    const float northBadgeR = 8.5f * scale;
    draw->AddCircleFilled(ImVec2(northX, northY), northBadgeR, IM_COL32(14, 20, 28, 235), 20);
    draw->AddCircle(ImVec2(northX, northY), northBadgeR, IM_COL32(245, 247, 250, 210), 20, 1.2f * scale);
    ImFont* font = ImGui::GetFont();
    const ImVec2 nSize = font ? font->CalcTextSizeA(northFontSize, 100.0f, 0.0f, "N") : ImVec2(8.0f * scale, northFontSize);
    draw->AddText(font, northFontSize,
                  ImVec2(northX - nSize.x * 0.5f, northY - nSize.y * 0.5f),
                  IM_COL32(255, 255, 255, 245), "N");
}

void NativeRadarCrosshair::RenderCrosshair(ImDrawList* draw, const ImVec2& displaySize) {
    if (!m_replaceCrosshair || !draw || !pGame || !pNetGame) return;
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
