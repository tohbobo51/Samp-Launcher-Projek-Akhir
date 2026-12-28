#include "NativeRadarCrosshair.h"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <limits>
#include <queue>
#include <string>
#include <thread>
#include <unordered_map>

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

constexpr ImU32 kGpsOutline = IM_COL32(28, 8, 44, 235);
constexpr ImU32 kGpsLine = IM_COL32(192, 74, 255, 245);

struct RoadEdge {
    int nodeId = 0;
    float distance = 0.0f;
};

struct RoadNode {
    float x = 0.0f;
    float y = 0.0f;
    int compId = -1;
    std::vector<RoadEdge> neighbours;
};
}  // namespace

struct NativeRadarCrosshair::RoadGraph {
    std::unordered_map<int, RoadNode> nodes;
    int mainCompId = -1;
};

namespace {
class JsonCursor {
public:
    JsonCursor(const char* begin, const char* end) : m_cur(begin), m_end(end) {}

    bool Consume(char expected) {
        SkipWs();
        if (m_cur >= m_end || *m_cur != expected) return false;
        ++m_cur;
        return true;
    }

    bool ReadString(std::string& value) {
        SkipWs();
        if (m_cur >= m_end || *m_cur != '\"') return false;
        ++m_cur;
        value.clear();
        while (m_cur < m_end && *m_cur != '\"') {
            if (*m_cur == '\\') return false;
            value.push_back(*m_cur++);
        }
        if (m_cur >= m_end) return false;
        ++m_cur;
        return true;
    }

    bool ReadNumber(float& value) {
        SkipWs();
        if (m_cur >= m_end) return false;
        char* endPtr = nullptr;
        value = std::strtof(m_cur, &endPtr);
        if (!endPtr || endPtr == m_cur) return false;
        m_cur = endPtr;
        return true;
    }

private:
    void SkipWs() {
        while (m_cur < m_end && std::isspace(static_cast<unsigned char>(*m_cur))) ++m_cur;
    }
    const char* m_cur;
    const char* m_end;
};

bool ParseIntKey(const std::string& text, int& outVal) {
    char* endPtr = nullptr;
    const long val = std::strtol(text.c_str(), &endPtr, 10);
    if (!endPtr || endPtr == text.c_str() || *endPtr != '\0') return false;
    outVal = static_cast<int>(val);
    return true;
}

bool ParseNeighbours(JsonCursor& json, std::vector<RoadEdge>& outEdges) {
    if (!json.Consume('{')) return false;
    bool first = true;
    for (;;) {
        if (json.Consume('}')) return true;
        if (!first && !json.Consume(',')) return false;
        first = false;
        std::string key;
        int nId = 0;
        float dist = 0.0f;
        if (!json.ReadString(key) || !ParseIntKey(key, nId) ||
            !json.Consume(':') || !json.ReadNumber(dist)) {
            return false;
        }
        outEdges.push_back({nId, std::max(1.0f, dist)});
    }
}

bool ParseEdgesArray(JsonCursor& json, std::vector<RoadEdge>& outEdges) {
    if (!json.Consume('[')) return false;
    bool first = true;
    for (;;) {
        if (json.Consume(']')) return true;
        if (!first && !json.Consume(',')) return false;
        first = false;
        float nIdVal = 0.0f;
        float dist = 0.0f;
        if (!json.Consume('[') || !json.ReadNumber(nIdVal) ||
            !json.Consume(',') || !json.ReadNumber(dist) ||
            !json.Consume(']')) {
            return false;
        }
        outEdges.push_back({static_cast<int>(nIdVal), std::max(1.0f, dist)});
    }
}

bool ParseRoadNode(JsonCursor& json, int& outId, RoadNode& outNode) {
    if (!json.Consume('{')) return false;
    bool first = true;
    bool hasId = false, hasX = false, hasY = false, hasNeighbours = false;
    for (;;) {
        if (json.Consume('}')) break;
        if (!first && !json.Consume(',')) return false;
        first = false;
        std::string field;
        if (!json.ReadString(field) || !json.Consume(':')) return false;
        if (field == "id") {
            float idVal = 0.0f;
            if (!json.ReadNumber(idVal)) return false;
            outId = static_cast<int>(idVal);
            hasId = true;
        } else if (field == "x") {
            if (!json.ReadNumber(outNode.x)) return false;
            hasX = true;
        } else if (field == "y") {
            if (!json.ReadNumber(outNode.y)) return false;
            hasY = true;
        } else if (field == "z") {
            float ignoredZ = 0.0f;
            if (!json.ReadNumber(ignoredZ)) return false;
        } else if (field == "neighbours") {
            if (!ParseNeighbours(json, outNode.neighbours)) return false;
            hasNeighbours = true;
        } else if (field == "edges") {
            if (!ParseEdgesArray(json, outNode.neighbours)) return false;
            hasNeighbours = true;
        } else {
            return false;
        }
    }
    return hasId && hasX && hasY && hasNeighbours;
}

float DistBetween(const RoadNode& a, const RoadNode& b) {
    const float dx = a.x - b.x;
    const float dy = a.y - b.y;
    return std::sqrt(dx * dx + dy * dy);
}

void FinalizeRoadGraph(NativeRadarCrosshair::RoadGraph& graph) {
    struct PendingEdge { int target; int from; float dist; };
    std::vector<PendingEdge> toAdd;
    for (const auto& kv : graph.nodes) {
        const int u = kv.first;
        for (const RoadEdge& e : kv.second.neighbours) {
            auto vIt = graph.nodes.find(e.nodeId);
            if (vIt == graph.nodes.end() || e.nodeId == u) continue;
            bool exists = false;
            for (const RoadEdge& rev : vIt->second.neighbours) {
                if (rev.nodeId == u) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                const float d = e.distance > 0.5f ? e.distance : DistBetween(kv.second, vIt->second);
                toAdd.push_back({e.nodeId, u, std::max(1.0f, d)});
            }
        }
    }
    for (const auto& pe : toAdd) {
        graph.nodes[pe.target].neighbours.push_back({pe.from, pe.dist});
    }

    int nextComp = 0;
    int bestComp = -1;
    size_t bestSize = 0;
    std::vector<int> bfs;
    bfs.reserve(1024);
    for (auto& kv : graph.nodes) {
        if (kv.second.compId >= 0 || kv.second.neighbours.empty()) continue;
        const int compId = nextComp++;
        kv.second.compId = compId;
        bfs.clear();
        bfs.push_back(kv.first);
        size_t head = 0;
        while (head < bfs.size()) {
            const int cur = bfs[head++];
            auto curIt = graph.nodes.find(cur);
            if (curIt == graph.nodes.end()) continue;
            for (const RoadEdge& e : curIt->second.neighbours) {
                auto nbIt = graph.nodes.find(e.nodeId);
                if (nbIt == graph.nodes.end() || nbIt->second.compId >= 0) continue;
                nbIt->second.compId = compId;
                bfs.push_back(e.nodeId);
            }
        }
        if (bfs.size() > bestSize) {
            bestSize = bfs.size();
            bestComp = compId;
        }
    }
    graph.mainCompId = bestComp;
}

std::shared_ptr<NativeRadarCrosshair::RoadGraph> LoadRoadGraphFromFile(const std::string& path) {
    std::FILE* fp = std::fopen(path.c_str(), "rb");
    if (!fp) return nullptr;
    std::fseek(fp, 0, SEEK_END);
    const long size = std::ftell(fp);
    std::fseek(fp, 0, SEEK_SET);
    if (size <= 0 || size > 24 * 1024 * 1024) {
        std::fclose(fp);
        return nullptr;
    }
    std::string data;
    data.resize(static_cast<size_t>(size));
    const size_t read = std::fread(&data[0], 1, static_cast<size_t>(size), fp);
    std::fclose(fp);
    if (read != static_cast<size_t>(size)) return nullptr;

    JsonCursor json(data.data(), data.data() + data.size());
    auto graph = std::make_shared<NativeRadarCrosshair::RoadGraph>();
    graph->nodes.reserve(32000);
    if (json.Consume('{')) {
        bool first = true;
        for (;;) {
            if (json.Consume('}')) break;
            if (!first && !json.Consume(',')) return nullptr;
            first = false;
            std::string key;
            int keyId = 0;
            if (!json.ReadString(key) || !ParseIntKey(key, keyId) || !json.Consume(':')) {
                return nullptr;
            }
            int nodeId = keyId;
            RoadNode node;
            if (!ParseRoadNode(json, nodeId, node)) return nullptr;
            graph->nodes.emplace(nodeId, std::move(node));
        }
    } else {
        JsonCursor arrJson(data.data(), data.data() + data.size());
        if (!arrJson.Consume('[')) return nullptr;
        bool first = true;
        for (;;) {
            if (arrJson.Consume(']')) break;
            if (!first && !arrJson.Consume(',')) return nullptr;
            first = false;
            int nodeId = 0;
            RoadNode node;
            if (!ParseRoadNode(arrJson, nodeId, node)) return nullptr;
            graph->nodes.emplace(nodeId, std::move(node));
        }
    }
    if (graph->nodes.empty()) return nullptr;
    FinalizeRoadGraph(*graph);
    return graph;
}

const RoadNode* FindNearestNode(const NativeRadarCrosshair::RoadGraph& graph,
                                float wx, float wy, int requiredCompId, int& outId) {
    const RoadNode* best = nullptr;
    float bestDistSq = std::numeric_limits<float>::infinity();
    outId = -1;
    for (const auto& kv : graph.nodes) {
        if (kv.second.neighbours.empty()) continue;
        if (requiredCompId >= 0 && kv.second.compId != requiredCompId) continue;
        const float dx = kv.second.x - wx;
        const float dy = kv.second.y - wy;
        const float d2 = dx * dx + dy * dy;
        if (d2 < bestDistSq) {
            bestDistSq = d2;
            best = &kv.second;
            outId = kv.first;
        }
    }
    return best;
}

std::vector<NativeRadarCrosshair::WorldPoint> FindRoadRoute(
        const NativeRadarCrosshair::RoadGraph& graph,
        float startX, float startY, float targetX, float targetY) {
    int anyStartId = -1, anyTargetId = -1;
    const RoadNode* anyStart = FindNearestNode(graph, startX, startY, -1, anyStartId);
    const RoadNode* anyTarget = FindNearestNode(graph, targetX, targetY, -1, anyTargetId);
    if (!anyStart || !anyTarget) return {};

    int startId = anyStartId;
    int targetId = anyTargetId;
    const RoadNode* startNode = anyStart;
    const RoadNode* targetNode = anyTarget;

    // Jika node terdekat berada di fragmen/ramp terpisah, snap keduanya ke jaringan jalan utama!
    if (anyStart->compId != anyTarget->compId || anyStart->compId != graph.mainCompId) {
        const bool sameSmallLocal = (anyStart->compId == anyTarget->compId) &&
                ((anyStart->x - startX) * (anyStart->x - startX) + (anyStart->y - startY) * (anyStart->y - startY) < 160.0f * 160.0f) &&
                ((anyTarget->x - targetX) * (anyTarget->x - targetX) + (anyTarget->y - targetY) * (anyTarget->y - targetY) < 160.0f * 160.0f);
        if (!sameSmallLocal && graph.mainCompId >= 0) {
            int mainStartId = -1, mainTargetId = -1;
            const RoadNode* mainStart = FindNearestNode(graph, startX, startY, graph.mainCompId, mainStartId);
            const RoadNode* mainTarget = FindNearestNode(graph, targetX, targetY, graph.mainCompId, mainTargetId);
            if (mainStart && mainTarget) {
                startId = mainStartId;
                targetId = mainTargetId;
                startNode = mainStart;
                targetNode = mainTarget;
            }
        }
    }
    if (!startNode || !targetNode) return {};

    using Entry = std::pair<float, int>;
    std::priority_queue<Entry, std::vector<Entry>, std::greater<Entry>> open;
    std::unordered_map<int, float> gScore;
    std::unordered_map<int, int> prev;
    gScore.reserve(graph.nodes.size() / 2);
    prev.reserve(graph.nodes.size() / 2);

    gScore.emplace(startId, 0.0f);
    open.emplace(DistBetween(*startNode, *targetNode), startId);

    bool reached = (startId == targetId);
    while (!open.empty() && !reached) {
        const Entry top = open.top();
        open.pop();
        const int curId = top.second;
        auto curG = gScore.find(curId);
        auto curIt = graph.nodes.find(curId);
        if (curG == gScore.end() || curIt == graph.nodes.end()) continue;
        const float expectedF = curG->second + DistBetween(curIt->second, *targetNode);
        if (top.first > expectedF + 0.01f) continue;
        if (curId == targetId) {
            reached = true;
            break;
        }
        for (const RoadEdge& e : curIt->second.neighbours) {
            auto nextIt = graph.nodes.find(e.nodeId);
            if (nextIt == graph.nodes.end()) continue;
            const float ng = curG->second + e.distance;
            auto oldG = gScore.find(e.nodeId);
            if (oldG != gScore.end() && ng >= oldG->second) continue;
            prev[e.nodeId] = curId;
            gScore[e.nodeId] = ng;
            open.emplace(ng + DistBetween(nextIt->second, *targetNode), e.nodeId);
        }
    }
    if (!reached) return {};

    std::vector<int> rev;
    rev.reserve(512);
    for (int cur = targetId; cur != startId;) {
        rev.push_back(cur);
        auto p = prev.find(cur);
        if (p == prev.end()) return {};
        cur = p->second;
    }
    rev.push_back(startId);

    std::vector<NativeRadarCrosshair::WorldPoint> route;
    route.reserve(rev.size() + 2);
    route.push_back({startX, startY});
    for (auto it = rev.rbegin(); it != rev.rend(); ++it) {
        const RoadNode& n = graph.nodes.at(*it);
        route.push_back({n.x, n.y});
    }
    route.push_back({targetX, targetY});
    return route;
}

float ZoomScaleForMode(int zoomMode) {
    switch (zoomMode) {
        case 0: return 0.72f;
        case 2: return 1.45f;
        default: return 1.0f;
    }
}

float ComputeSubjectHeading(CPhysical* subject) {
    if (!subject) return 0.0f;
    float heading = subject->GetHeading();
    const CVector& movement = subject->GetMoveSpeed();
    const float horizontalSpeedSq = movement.x * movement.x + movement.y * movement.y;
    if (horizontalSpeedSq > 0.0004f) {
        return heading;
    }
    const CVector& cameraFront = CCamera::GetActiveCamera().Front;
    const float camHorizSq = cameraFront.x * cameraFront.x + cameraFront.y * cameraFront.y;
    if (camHorizSq > 0.0001f) {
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

void FormatDistance(float meters, char* buf, size_t bufSize) {
    if (meters >= 1000.0f) {
        std::snprintf(buf, bufSize, "%.1f km", meters * 0.001f);
    } else {
        std::snprintf(buf, bufSize, "%.0f m", meters);
    }
}
}  // namespace

void NativeRadarCrosshair::SetZoomMode(int mode) {
    m_zoomMode = std::clamp(mode, 0, 2);
}

void NativeRadarCrosshair::ClearWaypoint() {
    m_hasWaypoint = false;
    m_hasRouteOrigin = false;
    std::lock_guard<std::mutex> lock(m_gpsMutex);
    ++m_routeGeneration;
    m_activeRoute.clear();
}

NativeRadarCrosshair::HudLayout NativeRadarCrosshair::ComputeHudLayout(const ImVec2& displaySize) const {
    HudLayout layout{};
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    layout.scale = scale;
    // Minimap, tombol -3 (menu), dan tombol chat diperbesar agar nyaman dilihat & ditekan
    layout.radarRadius = 138.0f * scale;
    layout.radarCenter = ImVec2(20.0f * scale + layout.radarRadius, 20.0f * scale + layout.radarRadius);
    layout.btnRadius = 31.0f * scale;

    if (g_bHudMapEnabled) {
        const float arcR = layout.radarRadius + 36.0f * scale;
        const float menuAngle = -0.60f;
        const float chatAngle = 0.50f;
        layout.menuBtnCenter = ImVec2(
                layout.radarCenter.x + std::cos(menuAngle) * arcR,
                layout.radarCenter.y + std::sin(menuAngle) * arcR);
        layout.chatBtnCenter = ImVec2(
                layout.radarCenter.x + std::cos(chatAngle) * arcR,
                layout.radarCenter.y + std::sin(chatAngle) * arcR);
    } else {
        const float baseY = 18.0f * scale + layout.btnRadius;
        layout.menuBtnCenter = ImVec2(18.0f * scale + layout.btnRadius, baseY);
        layout.chatBtnCenter = ImVec2(layout.menuBtnCenter.x + layout.btnRadius * 2.0f + 14.0f * scale, baseY);
    }
    return layout;
}

NativeRadarCrosshair::LargeMapLayout NativeRadarCrosshair::ComputeLargeMapLayout(const ImVec2& displaySize) const {
    LargeMapLayout layout{};
    const float scale = std::clamp(displaySize.y / 1080.0f, 0.65f, 1.45f);
    layout.scale = scale;
    layout.mapSize = std::min(displaySize.x, displaySize.y) * 0.90f;
    layout.mapMin = ImVec2(
            (displaySize.x - layout.mapSize) * 0.5f,
            (displaySize.y - layout.mapSize) * 0.5f);
    layout.mapMax = ImVec2(layout.mapMin.x + layout.mapSize, layout.mapMin.y + layout.mapSize);

    const float closeW = 142.0f * scale;
    const float closeH = 48.0f * scale;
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
    return true;
}

void NativeRadarCrosshair::EnsureRoadGraphLoaded(uint32_t nowMs) {
    if (!g_pszStorage || !g_pszStorage[0]) return;
    {
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        if (m_roadGraph || m_graphLoading) return;
        if (m_lastGraphAttemptMs != 0 && (nowMs - m_lastGraphAttemptMs) < kGraphLoadRetryIntervalMs) return;
        m_lastGraphAttemptMs = nowMs;
        m_graphLoading = true;
    }

    char pathBuf[512]{};
    std::snprintf(pathBuf, sizeof(pathBuf), "%sSAMP/nexion_radar/nodes.json", g_pszStorage);
    std::string path(pathBuf);

    std::thread([this, path]() {
        auto graph = LoadRoadGraphFromFile(path);
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        m_roadGraph = std::move(graph);
        m_graphLoading = false;
    }).detach();
}

void NativeRadarCrosshair::MaybeUpdateGpsRoute(const CVector& local, uint32_t nowMs) {
    if (!m_hasWaypoint) return;

    // Otomatis hapus waypoint saat sudah sampai tujuan (< 18m)
    const float dxDest = m_waypointWorld.x - local.x;
    const float dyDest = m_waypointWorld.y - local.y;
    if (dxDest * dxDest + dyDest * dyDest < 18.0f * 18.0f) {
        ClearWaypoint();
        return;
    }

    EnsureRoadGraphLoaded(nowMs);

    std::shared_ptr<const RoadGraph> graph;
    uint32_t gen = 0;
    {
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        if (!m_roadGraph || m_routeCalculating) return;
        const bool needInitial = m_activeRoute.empty() || !m_hasRouteOrigin;
        const bool movedEnough = needInitial ||
                DistSq(local.x, local.y, m_lastRouteStartX, m_lastRouteStartY) > 25.0f * 25.0f;
        const bool cooldownPassed = needInitial || (m_lastRouteCalcMs == 0) || ((nowMs - m_lastRouteCalcMs) >= 1200);
        if (!movedEnough || !cooldownPassed) return;

        graph = m_roadGraph;
        gen = ++m_routeGeneration;
        m_routeCalculating = true;
        m_lastRouteCalcMs = nowMs;
        m_lastRouteStartX = local.x;
        m_lastRouteStartY = local.y;
        m_hasRouteOrigin = true;
    }

    const float sx = local.x;
    const float sy = local.y;
    const float tx = m_waypointWorld.x;
    const float ty = m_waypointWorld.y;

    std::thread([this, graph, gen, sx, sy, tx, ty]() {
        auto route = FindRoadRoute(*graph, sx, sy, tx, ty);
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        if (gen == m_routeGeneration) {
            m_activeRoute = std::move(route);
        }
        m_routeCalculating = false;
    }).detach();
}

void NativeRadarCrosshair::DrawGpsRouteOnRadar(ImDrawList* draw, const ImVec2& center, float radius,
                                               float playerX, float playerY, float heading,
                                               float worldRange, float scale) {
    if (!m_hasWaypoint) return;

    std::vector<WorldPoint> routeCopy;
    {
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        routeCopy = m_activeRoute;
    }

    const float sinH = std::sin(heading);
    const float cosH = std::cos(heading);
    const float scaleFactor = radius / std::max(1.0f, worldRange);
    const float maxR = radius - 3.0f * scale;
    const float maxRSq = maxR * maxR;

    auto project = [&](float wx, float wy) {
        const float dx = wx - playerX;
        const float dy = wy - playerY;
        return ImVec2(
                center.x + (cosH * dx + sinH * dy) * scaleFactor,
                center.y + (sinH * dx - cosH * dy) * scaleFactor);
    };

    const float outerThick = 6.8f * scale;
    const float innerThick = 4.2f * scale;

    auto drawClippedSegment = [&](ImVec2 a, ImVec2 b) {
        // Exact line-segment vs circle intersection agar ruas jalan panjang tetap lurus & akurat
        const float dx = b.x - a.x;
        const float dy = b.y - a.y;
        const float fx = a.x - center.x;
        const float fy = a.y - center.y;
        const float aa = dx * dx + dy * dy;
        if (aa < 0.0001f) return;
        const float bb = 2.0f * (fx * dx + fy * dy);
        const float cc = (fx * fx + fy * fy) - maxRSq;
        const float disc = bb * bb - 4.0f * aa * cc;
        if (disc <= 0.0f) return;
        const float sqrtDisc = std::sqrt(disc);
        const float t0 = std::max(0.0f, (-bb - sqrtDisc) / (2.0f * aa));
        const float t1 = std::min(1.0f, (-bb + sqrtDisc) / (2.0f * aa));
        if (t0 >= t1) return;
        const ImVec2 ca(a.x + dx * t0, a.y + dy * t0);
        const ImVec2 cb(a.x + dx * t1, a.y + dy * t1);
        draw->AddLine(ca, cb, kGpsOutline, outerThick);
        draw->AddLine(ca, cb, kGpsLine, innerThick);
    };

    if (routeCopy.size() >= 2) {
        for (size_t i = 1; i < routeCopy.size(); ++i) {
            drawClippedSegment(project(routeCopy[i - 1].x, routeCopy[i - 1].y),
                               project(routeCopy[i].x, routeCopy[i].y));
        }
    } else {
        // Fallback garis lurus ke tujuan saat graph jalan belum selesai dimuat
        drawClippedSegment(center, project(m_waypointWorld.x, m_waypointWorld.y));
    }
}

void NativeRadarCrosshair::DrawGpsRouteOnLargeMap(ImDrawList* draw, const LargeMapLayout& layout,
                                                  float playerX, float playerY) {
    if (!m_hasWaypoint) return;

    std::vector<WorldPoint> routeCopy;
    {
        std::lock_guard<std::mutex> lock(m_gpsMutex);
        routeCopy = m_activeRoute;
    }

    auto toScreen = [&](float wx, float wy) {
        const float u = std::clamp((wx + kWorldHalf) / kWorldSize, 0.0f, 1.0f);
        const float v = std::clamp((kWorldHalf - wy) / kWorldSize, 0.0f, 1.0f);
        return ImVec2(layout.mapMin.x + u * layout.mapSize, layout.mapMin.y + v * layout.mapSize);
    };

    const float s = layout.scale;
    const float outerThick = 6.5f * s;
    const float innerThick = 3.8f * s;

    if (routeCopy.size() >= 2) {
        for (size_t i = 1; i < routeCopy.size(); ++i) {
            const ImVec2 p1 = toScreen(routeCopy[i - 1].x, routeCopy[i - 1].y);
            const ImVec2 p2 = toScreen(routeCopy[i].x, routeCopy[i].y);
            draw->AddLine(p1, p2, kGpsOutline, outerThick);
        }
        for (size_t i = 1; i < routeCopy.size(); ++i) {
            const ImVec2 p1 = toScreen(routeCopy[i - 1].x, routeCopy[i - 1].y);
            const ImVec2 p2 = toScreen(routeCopy[i].x, routeCopy[i].y);
            draw->AddLine(p1, p2, kGpsLine, innerThick);
        }
    } else {
        const ImVec2 a = toScreen(playerX, playerY);
        const ImVec2 b = toScreen(m_waypointWorld.x, m_waypointWorld.y);
        draw->AddLine(a, b, kGpsOutline, outerThick);
        draw->AddLine(a, b, kGpsLine, innerThick);
    }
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
    draw->AddCircleFilled(center, radius, IM_COL32(16, 22, 32, 210), 32);
    draw->AddCircle(center, radius, IM_COL32(255, 255, 255, 175), 32, 1.5f * scale);
    const float halfW = radius * 0.44f;
    const float dy = radius * 0.28f;
    const float thick = std::max(2.2f, 2.7f * scale);
    const ImU32 lineCol = IM_COL32(248, 250, 252, 250);
    draw->AddLine(ImVec2(center.x - halfW, center.y - dy), ImVec2(center.x + halfW, center.y - dy), lineCol, thick);
    draw->AddLine(ImVec2(center.x - halfW, center.y), ImVec2(center.x + halfW, center.y), lineCol, thick);
    draw->AddLine(ImVec2(center.x - halfW, center.y + dy), ImVec2(center.x + halfW, center.y + dy), lineCol, thick);
}

void NativeRadarCrosshair::DrawChatButton(ImDrawList* draw, const ImVec2& center, float radius, float scale, bool chatVisible) {
    draw->AddCircleFilled(center, radius,
                          chatVisible ? IM_COL32(16, 22, 32, 212) : IM_COL32(16, 22, 32, 150), 32);
    draw->AddCircle(center, radius,
                    chatVisible ? IM_COL32(120, 205, 255, 218) : IM_COL32(255, 255, 255, 100), 32, 1.5f * scale);

    const ImU32 fg = chatVisible ? IM_COL32(248, 250, 252, 250) : IM_COL32(205, 212, 222, 150);
    const float bw = radius * 0.46f;
    const float bh = radius * 0.34f;
    const ImVec2 bMin(center.x - bw, center.y - bh - 1.5f * scale);
    const ImVec2 bMax(center.x + bw, center.y + bh - 1.5f * scale);
    draw->AddRect(bMin, bMax, fg, 3.6f * scale, 0, std::max(1.8f, 2.0f * scale));
    draw->AddTriangleFilled(
            ImVec2(center.x - bw * 0.45f, bMax.y - 0.5f * scale),
            ImVec2(center.x - bw * 0.08f, bMax.y - 0.5f * scale),
            ImVec2(center.x - bw * 0.55f, bMax.y + 5.2f * scale),
            fg);
    const float dotR = std::max(1.3f, 1.65f * scale);
    const float dotY = (bMin.y + bMax.y) * 0.5f;
    draw->AddCircleFilled(ImVec2(center.x - bw * 0.42f, dotY), dotR, fg, 8);
    draw->AddCircleFilled(ImVec2(center.x, dotY), dotR, fg, 8);
    draw->AddCircleFilled(ImVec2(center.x + bw * 0.42f, dotY), dotR, fg, 8);

    if (!chatVisible) {
        draw->AddLine(
                ImVec2(center.x - radius * 0.48f, center.y + radius * 0.48f),
                ImVec2(center.x + radius * 0.48f, center.y - radius * 0.48f),
                IM_COL32(255, 110, 110, 230),
                std::max(2.2f, 2.5f * scale));
    }
}

void NativeRadarCrosshair::DrawWaypointPin(ImDrawList* draw, const ImVec2& pos, float scale) {
    const float r = 7.2f * scale;
    draw->AddCircleFilled(pos, r + 2.2f * scale, IM_COL32(28, 8, 44, 225), 14);
    draw->AddCircleFilled(pos, r, IM_COL32(198, 78, 255, 255), 14);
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
    if (!pNetGame) return;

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
            blip.radius = 2.8f * scale;
        }
    }
    CPlayerPool* players = pNetGame->GetPlayerPool();
    if (!players) return;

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
        blip.radius = 3.8f * scale;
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

    EnsureRoadGraphLoaded(now);
    MaybeUpdateGpsRoute(local, now);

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

        draw->AddCircleFilled(center, radius, IM_COL32(20, 29, 40, hasMapTexture ? 185 : 205), 64);

        if (hasMapTexture) {
            const float mapU = std::clamp((local.x + kWorldHalf) / kWorldSize, 0.0f, 1.0f);
            const float mapV = std::clamp((kWorldHalf - local.y) / kWorldSize, 0.0f, 1.0f);
            DrawMapTexture(draw, center, radius - 1.5f * scale, mapU, mapV, heading, worldRange);
        } else {
            draw->AddLine(ImVec2(center.x - radius, center.y), ImVec2(center.x + radius, center.y),
                          IM_COL32(255, 255, 255, 26), 1.0f);
            draw->AddLine(ImVec2(center.x, center.y - radius), ImVec2(center.x, center.y + radius),
                          IM_COL32(255, 255, 255, 26), 1.0f);
        }

        // Rute GPS ala GTA 5 di atas minimap
        DrawGpsRouteOnRadar(draw, center, radius, local.x, local.y, heading, worldRange, scale);

        const float blipPadding = 7.0f * scale;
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
                            scale * 0.90f);
        }

        // Panah pemain relatif terhadap rotasi peta
        const float arrowSize = 10.5f * scale;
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
        draw->AddTriangle(arrowTop, arrowLeft, arrowRight, IM_COL32(15, 20, 28, 255), 1.8f * scale);

        // Ring luar putih tipis
        draw->AddCircle(center, radius + 1.5f * scale, IM_COL32(245, 247, 250, 235), 64, 2.0f * scale);

        // Penanda Utara ("N") berputar di tepi lingkaran
        const float northX = center.x + std::sin(heading) * radius;
        const float northY = center.y - std::cos(heading) * radius;
        const float northFontSize = 12.0f * scale;
        const float northBadgeR = 9.5f * scale;
        draw->AddCircleFilled(ImVec2(northX, northY), northBadgeR, IM_COL32(14, 20, 28, 238), 20);
        draw->AddCircle(ImVec2(northX, northY), northBadgeR, IM_COL32(245, 247, 250, 215), 20, 1.3f * scale);
        ImFont* font = ImGui::GetFont();
        const ImVec2 nSize = font ? font->CalcTextSizeA(northFontSize, 100.0f, 0.0f, "N") : ImVec2(8.0f * scale, northFontSize);
        draw->AddText(font, northFontSize,
                      ImVec2(northX - nSize.x * 0.5f, northY - nSize.y * 0.5f),
                      IM_COL32(255, 255, 255, 250), "N");

        // Badge jarak GPS ringkas tepat di bawah minimap saat waypoint aktif
        if (m_hasWaypoint && font) {
            const float dist = std::sqrt(DistSq(local.x, local.y, m_waypointWorld.x, m_waypointWorld.y));
            char distBuf[32]{};
            FormatDistance(dist, distBuf, sizeof(distBuf));
            const float fs = 13.0f * scale;
            const ImVec2 sz = font->CalcTextSizeA(fs, 200.0f, 0.0f, distBuf);
            const ImVec2 pillMin(center.x - sz.x * 0.5f - 10.0f * scale, center.y + radius + 8.0f * scale);
            const ImVec2 pillMax(center.x + sz.x * 0.5f + 10.0f * scale, pillMin.y + sz.y + 8.0f * scale);
            draw->AddRectFilled(pillMin, pillMax, IM_COL32(28, 12, 42, 225), 8.0f * scale);
            draw->AddRect(pillMin, pillMax, IM_COL32(198, 78, 255, 220), 8.0f * scale, 0, 1.2f * scale);
            draw->AddText(font, fs, ImVec2(pillMin.x + 10.0f * scale, pillMin.y + 4.0f * scale),
                          IM_COL32(248, 240, 255, 255), distBuf);
        }
    }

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
    EnsureRoadGraphLoaded(now);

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
    MaybeUpdateGpsRoute(local, now);

    if (m_lastRadarCacheMs == 0 || now - m_lastRadarCacheMs >= kRadarCacheIntervalMs) {
        RefreshRadarCache(local, s);
        m_lastRadarCacheMs = now;
    }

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

    // Rute GPS ala GTA 5 di atas peta penuh
    DrawGpsRouteOnLargeMap(draw, layout, local.x, local.y);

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
        DrawWaypointPin(draw, worldToScreen(m_waypointWorld), s * 1.2f);
    }

    const ImVec2 playerScreen = worldToScreen(local);
    const float heading = -subject->GetHeading();
    const float sinH = std::sin(heading);
    const float cosH = std::cos(heading);
    const float arrow = 11.5f * s;
    const auto rot = [&](float x, float y) {
        return ImVec2(playerScreen.x + cosH * x - sinH * y, playerScreen.y + sinH * x + cosH * y);
    };
    draw->AddTriangleFilled(rot(0.0f, -arrow), rot(-arrow * 0.72f, arrow * 0.72f), rot(arrow * 0.72f, arrow * 0.72f),
                            IM_COL32(248, 250, 252, 255));
    draw->AddTriangle(rot(0.0f, -arrow), rot(-arrow * 0.72f, arrow * 0.72f), rot(arrow * 0.72f, arrow * 0.72f),
                      IM_COL32(14, 18, 26, 255), 1.8f * s);

    ImFont* font = ImGui::GetFont();
    if (font) {
        char hint[96]{};
        if (m_hasWaypoint) {
            const float dist = std::sqrt(DistSq(local.x, local.y, m_waypointWorld.x, m_waypointWorld.y));
            char distBuf[32]{};
            FormatDistance(dist, distBuf, sizeof(distBuf));
            std::snprintf(hint, sizeof(hint), "GPS aktif: %s · ketuk tanda untuk hapus", distBuf);
        } else {
            std::snprintf(hint, sizeof(hint), "Ketuk peta untuk rute GPS");
        }
        const float hintFont = 15.0f * s;
        const ImVec2 hsz = font->CalcTextSizeA(hintFont, 600.0f, 0.0f, hint);
        const ImVec2 hMax(displaySize.x - 28.0f * s, 26.0f * s + hsz.y + 18.0f * s);
        const ImVec2 hMin(hMax.x - hsz.x - 28.0f * s, 26.0f * s);
        draw->AddRectFilled(hMin, hMax, m_hasWaypoint ? IM_COL32(28, 12, 42, 228) : IM_COL32(16, 22, 32, 215), 8.0f * s);
        draw->AddRect(hMin, hMax, m_hasWaypoint ? IM_COL32(198, 78, 255, 220) : IM_COL32(255, 255, 255, 45), 8.0f * s, 0, 1.2f * s);
        draw->AddText(font, hintFont, ImVec2(hMin.x + 14.0f * s, hMin.y + 9.0f * s), IM_COL32(248, 245, 255, 250), hint);
    }

    // Tombol "Tutup" kiri bawah
    draw->AddRectFilled(layout.closeMin, layout.closeMax, IM_COL32(16, 22, 32, 230), 10.0f * s);
    draw->AddRect(layout.closeMin, layout.closeMax, IM_COL32(255, 255, 255, 70), 10.0f * s, 0, 1.3f * s);
    if (font) {
        const char* label = "Tutup";
        const float fs = 17.5f * s;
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
    const float hitBtnR = layout.btnRadius + 12.0f * layout.scale;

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

    if (PointInRect(fx, fy, ImVec2(layout.closeMin.x - 10.0f * s, layout.closeMin.y - 10.0f * s),
                    ImVec2(layout.closeMax.x + 10.0f * s, layout.closeMax.y + 10.0f * s))) {
        m_largeMapOpen = false;
        return true;
    }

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
            const float clearR = 32.0f * s;
            if (DistSq(fx, fy, curX, curY) <= clearR * clearR) {
                ClearWaypoint();
                return true;
            }
        }
        m_waypointWorld = CVector(worldX, worldY, 0.0f);
        m_hasWaypoint = true;
        m_hasRouteOrigin = false;
        m_lastRouteCalcMs = 0;
        {
            std::lock_guard<std::mutex> lock(m_gpsMutex);
            ++m_routeGeneration;
            m_activeRoute.clear();
        }
        return true;
    }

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
