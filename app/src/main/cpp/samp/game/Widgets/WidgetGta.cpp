//
// Created by x1y2z on 03.02.2023.
//

#include "WidgetGta.h"
#include "main.h"
#include "game/game.h"
#include "game/util.h"
#include "game/Entity/CPedGTA.h"
#include "game/GTASAEngineApi.h"
#include "game/GTASAEnginePedInputBindings.h"
#include "net/netgame.h"
#include "vendor/armhook/patch.h"
#include "WidgetRegionLook.h"
#include "TouchInterface.h"
#include "WidgetButton.h"
#include "src/ui/SampUiController.h"
#include "util/CUtil.h"
#include "game/RW/RenderWare.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <mutex>

extern CNetGame *pNetGame;
extern CGame *pGame;

CWidgetGta* m_pWidgets[WidgetIDs::NUM_WIDGETS];

enum eWidgetState {
    STATE_NONE,
    STATE_FIXED
};

WidgetIDs GetWidgetTypeFromWidget(CWidgetGta* pWidget)
{
    if(!pWidget) return static_cast<WidgetIDs>(-1);

    for(int i = 0; i < WidgetIDs::NUM_WIDGETS; ++i)
    {
        if(m_pWidgets[i] && pWidget == m_pWidgets[i]) return static_cast<WidgetIDs>(i);
        if(CTouchInterface::m_pWidgets &&
           CTouchInterface::m_pWidgets[i] &&
           pWidget == CTouchInterface::m_pWidgets[i])
        {
            return static_cast<WidgetIDs>(i);
        }
    }

    return static_cast<WidgetIDs>(-1);
}

void SetWidgetFromId(int idWidget, CWidgetGta* pWidget)
{
    if(idWidget < 0 || idWidget >= WidgetIDs::NUM_WIDGETS) return;
    m_pWidgets[idWidget] = pWidget;
}

void SetWidgetFromName(const char* name, CWidgetGta* pWidget)
{
    if(!name || !pWidget) return;

    if(!strcmp("accelerate", name)) SetWidgetFromId(WidgetIDs::WIDGET_ACCELERATE, pWidget);
    if(!strcmp("hud_car", name) || !strcmp("enter_car", name) || !strcmp("exit_car", name) || !strcmp("button_enter_car", name) || !strcmp("enter_exit", name)) SetWidgetFromId(WidgetIDs::WIDGET_ENTER_CAR, pWidget);
    if(!strcmp("brake", name)) SetWidgetFromId(WidgetIDs::WIDGET_BRAKE, pWidget);
    if(!strcmp("attack", name) || !strcmp("targeting", name) || !strcmp("button_attack", name) || !strcmp("punch", name)) SetWidgetFromId(WidgetIDs::WIDGET_ATTACK, pWidget);
    if(!strcmp("car_shoot", name) || !strcmp("vehicle_fire", name) || !strcmp("shoot", name) || !strcmp("fire", name) || !strcmp("button_fire", name) || !strcmp("tank_fire", name) || !strcmp("tank_shoot", name)) SetWidgetFromId(WidgetIDs::WIDGET_CAR_SHOOT, pWidget);
    if(!strcmp("vehicle_shoot_left", name) || !strcmp("leftshoot", name) || !strcmp("vehicle_fire_left", name) || !strcmp("tank_fire_left", name) || !strcmp("turret_left", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_SHOOT_LEFT, pWidget);
    if(!strcmp("vehicle_shoot_right", name) || !strcmp("rightshoot", name) || !strcmp("vehicle_fire_right", name) || !strcmp("tank_fire_right", name) || !strcmp("turret_right", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_SHOOT_RIGHT, pWidget);
    if(!strcmp("vc_shoot", name)) SetWidgetFromId(WidgetIDs::WIDGET_VC_SHOOT, pWidget);
    if(!strcmp("vc_shoot_alt", name)) SetWidgetFromId(WidgetIDs::WIDGET_VC_SHOOT_ALT, pWidget);
    if(!strcmp("air_gun", name)) SetWidgetFromId(WidgetIDs::WIDGET_AIR_GUN, pWidget);
    if(!strcmp("rocket", name) || !strcmp("hud_rockets", name)) SetWidgetFromId(WidgetIDs::WIDGET_ROCKET, pWidget);
    if(!strcmp("vehicle_bomb", name) || !strcmp("hud_detonator", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_BOMB, pWidget);
    if(!strcmp("vehicle_turret_left", name) || !strcmp("hud_tank_left", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_TURRET_LEFT, pWidget);
    if(!strcmp("vehicle_turret_right", name) || !strcmp("hud_tank_right", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_TURRET_RIGHT, pWidget);
    if(!strcmp("handbrake", name) || !strcmp("air_shoot", name)) SetWidgetFromId(WidgetIDs::WIDGET_HANDBRAKE, pWidget);
    if(!strcmp("horn", name)) SetWidgetFromId(WidgetIDs::WIDGET_HORN, pWidget);
    if(!strcmp("sprint", name) || !strcmp("run", name) || !strcmp("button_run", name)) SetWidgetFromId(WidgetIDs::WIDGET_SPRINT, pWidget);
    if(!strcmp("button_sprint", name) || !strcmp("sprint_swim", name) || !strcmp("button_jump", name) || !strcmp("jump", name)) SetWidgetFromId(WidgetIDs::WIDGET_BUTTON_SPRINT, pWidget);
    if(!strcmp("button_swim", name)) SetWidgetFromId(WidgetIDs::WIDGET_BUTTON_SWIM, pWidget);
    if(!strcmp("button_crouch", name)) SetWidgetFromId(WidgetIDs::WIDGET_BUTTON_CROUCH, pWidget);
    if(!strcmp("button_dive", name) || !strcmp("hud_dive", name)) SetWidgetFromId(WidgetIDs::WIDGET_BUTTON_DIVE, pWidget);
    if(!strcmp("nitro", name) || !strcmp("hud_nitro", name)) SetWidgetFromId(WidgetIDs::WIDGET_NITRO, pWidget);
    if(!strcmp("hydraulics", name)) SetWidgetFromId(WidgetIDs::WIDGET_HYDRAULICS, pWidget);
    if(!strcmp("auto_hydraulics", name)) SetWidgetFromId(WidgetIDs::WIDGET_AUTO_HYDRAULICS, pWidget);
    if(!strcmp("drive", name)) SetWidgetFromId(WidgetIDs::WIDGET_DRIVE_HYBRID, pWidget);
    if(!strcmp("shoot_look", name)) SetWidgetFromId(WidgetIDs::WIDGET_SHOOT_LOOK, pWidget);
    if(!strcmp("cam_toggle", name) || !strcmp("cam-toggle", name) || !strcmp("camera", name) || !strcmp("camera_toggle", name) || !strcmp("button_camera", name)) SetWidgetFromId(WidgetIDs::WIDGET_CAM_TOGGLE, pWidget);
    if(!strcmp("vehicle_steer_left", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_STEER_LEFT, pWidget);
    if(!strcmp("vehicle_steer_right", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_STEER_RIGHT, pWidget);
    if(!strcmp("vehicle_steer_analog", name)) SetWidgetFromId(WidgetIDs::WIDGET_VEHICLE_STEER_ANALOG, pWidget);
    if(!strcmp("ped_move", name)) SetWidgetFromId(WidgetIDs::WIDGET_PED_MOVE, pWidget);
    if(!strcmp("hud_lockon", name)) SetWidgetFromId(WidgetIDs::WIDGET_ENTER_TARGETING, pWidget);
    if(!strcmp("hud_swapgun", name)) SetWidgetFromId(WidgetIDs::WIDGET_SWAP_WEAPONS, pWidget);
    if(!strcmp("hud_circle", name)) SetWidgetFromId(WidgetIDs::WIDGET_THUMB_CIRCLE, pWidget);
    if(!strcmp("look", name) || !strcmp("camera_look", name) || !strcmp("look_region", name)) SetWidgetFromId(WidgetIDs::WIDGET_LOOK, pWidget);
    if(!strcmp("hud_parachute", name)) SetWidgetFromId(WidgetIDs::WIDGET_PARACHUTE, pWidget);
}

namespace {
constexpr size_t kMaxSuppressedSourceHudNativeWidgets = 256;
CWidgetGta* s_suppressedSourceHudNativeWidgets[kMaxSuppressedSourceHudNativeWidgets]{};

bool IsSourceHudNativeWidgetName(const char* name)
{
    if(!name || !name[0]) return false;

    return !strcmp("accelerate", name) ||
           !strcmp("brake", name) ||
           !strcmp("handbrake", name) ||
           !strcmp("hud_car", name) ||
           !strcmp("enter_car", name) ||
           !strcmp("exit_car", name) ||
           !strcmp("button_enter_car", name) ||
           !strcmp("enter_exit", name) ||
           !strcmp("attack", name) ||
           !strcmp("targeting", name) ||
           !strcmp("button_attack", name) ||
           !strcmp("punch", name) ||
           !strcmp("shoot", name) ||
           !strcmp("fire", name) ||
           !strcmp("button_fire", name) ||
           !strcmp("car_shoot", name) ||
           !strcmp("vehicle_fire", name) ||
           !strcmp("tank_fire", name) ||
           !strcmp("tank_shoot", name) ||
           !strcmp("leftshoot", name) ||
           !strcmp("rightshoot", name) ||
           !strcmp("vehicle_shoot_left", name) ||
           !strcmp("vehicle_shoot_right", name) ||
           !strcmp("vehicle_fire_left", name) ||
           !strcmp("vehicle_fire_right", name) ||
           !strcmp("tank_fire_left", name) ||
           !strcmp("tank_fire_right", name) ||
           !strcmp("turret_left", name) ||
           !strcmp("turret_right", name) ||
           !strcmp("vc_shoot", name) ||
           !strcmp("vc_shoot_alt", name) ||
           !strcmp("air_gun", name) ||
           !strcmp("rocket", name) ||
           !strcmp("hud_rockets", name) ||
           !strcmp("vehicle_bomb", name) ||
           !strcmp("hud_detonator", name) ||
           !strcmp("vehicle_turret_left", name) ||
           !strcmp("vehicle_turret_right", name) ||
           !strcmp("hud_tank_left", name) ||
           !strcmp("hud_tank_right", name) ||
           !strcmp("horn", name) ||
           !strcmp("sprint", name) ||
           !strcmp("run", name) ||
           !strcmp("button_run", name) ||
           !strcmp("button_sprint", name) ||
           !strcmp("sprint_swim", name) ||
           !strcmp("button_jump", name) ||
           !strcmp("jump", name) ||
           !strcmp("button_swim", name) ||
           !strcmp("button_crouch", name) ||
           !strcmp("button_dive", name) ||
           !strcmp("hud_dive", name) ||
           !strcmp("nitro", name) ||
           !strcmp("hud_nitro", name) ||
           !strcmp("hydraulics", name) ||
           !strcmp("auto_hydraulics", name) ||
           !strcmp("drive", name) ||
           !strcmp("cam_toggle", name) ||
           !strcmp("cam-toggle", name) ||
           !strcmp("camera", name) ||
           !strcmp("camera_toggle", name) ||
           !strcmp("button_camera", name) ||
           !strcmp("vehicle_steer_left", name) ||
           !strcmp("vehicle_steer_right", name) ||
           !strcmp("vehicle_steer_analog", name) ||
           !strcmp("hud_lockon", name) ||
           !strcmp("hud_swapgun", name) ||
           !strcmp("hud_circle", name);
}

void RememberSuppressedSourceHudNativeWidget(CWidgetGta* widget)
{
    if(!widget) return;

    for(CWidgetGta* stored : s_suppressedSourceHudNativeWidgets)
    {
        if(stored == widget) return;
    }

    for(CWidgetGta*& stored : s_suppressedSourceHudNativeWidgets)
    {
        if(!stored)
        {
            stored = widget;
            return;
        }
    }
}

bool IsRememberedSuppressedSourceHudNativeWidget(CWidgetGta* widget)
{
    if(!widget) return false;

    for(CWidgetGta* stored : s_suppressedSourceHudNativeWidgets)
    {
        if(stored == widget) return true;
    }

    return false;
}

bool IsSourceHudNativeWidgetId(WidgetIDs widgetType)
{
    switch(widgetType)
    {
        case WidgetIDs::WIDGET_ENTER_CAR:
        case WidgetIDs::WIDGET_ATTACK:
        case WidgetIDs::WIDGET_ENTER_TARGETING:
        case WidgetIDs::WIDGET_EXIT_TARGETING:
        case WidgetIDs::WIDGET_CAR_SHOOT:
        case WidgetIDs::WIDGET_HYDRAULICS:
        case WidgetIDs::WIDGET_AUTO_HYDRAULICS:
        case WidgetIDs::WIDGET_VEHICLE_SHOOT_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_SHOOT_RIGHT:
        case WidgetIDs::WIDGET_VC_SHOOT:
        case WidgetIDs::WIDGET_VC_SHOOT_ALT:
        case WidgetIDs::WIDGET_AIR_GUN:
        case WidgetIDs::WIDGET_ROCKET:
        case WidgetIDs::WIDGET_VEHICLE_BOMB:
        case WidgetIDs::WIDGET_NITRO:
        case WidgetIDs::WIDGET_VEHICLE_TURRET_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_TURRET_RIGHT:
        case WidgetIDs::WIDGET_ACCELERATE:
        case WidgetIDs::WIDGET_BRAKE:
        case WidgetIDs::WIDGET_HANDBRAKE:
        case WidgetIDs::WIDGET_HORN:
        case WidgetIDs::WIDGET_CAM_TOGGLE:
        case WidgetIDs::WIDGET_SWAP_WEAPONS:
        case WidgetIDs::WIDGET_BUTTON_SPRINT:
        case WidgetIDs::WIDGET_BUTTON_CROUCH:
        case WidgetIDs::WIDGET_BUTTON_DIVE:
        case WidgetIDs::WIDGET_BUTTON_SWIM:
        case WidgetIDs::WIDGET_SPRINT:
        case WidgetIDs::WIDGET_BASKETBALL_JUMP:
        case WidgetIDs::WIDGET_THUMB_CIRCLE:
        case WidgetIDs::WIDGET_DRIVE_HYBRID:
        case WidgetIDs::WIDGET_VEHICLE_STEER_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_STEER_RIGHT:
        case WidgetIDs::WIDGET_VEHICLE_STEER_ANALOG:
        case WidgetIDs::WIDGET_VEHICLE_LANECORRECTION:
        case WidgetIDs::WIDGET_VEHICLE_FLICK:
            return true;
        default:
            return false;
    }
}

bool IsSourceHudNativeHid(HIDMapping mapping)
{
    switch(mapping)
    {
        case HID_MAPPING_ATTACK:
        case HID_MAPPING_SPRINT:
        case HID_MAPPING_JUMP:
        case HID_MAPPING_CROUCH:
        case HID_MAPPING_ENTER_CAR:
        case HID_MAPPING_BRAKE:
        case HID_MAPPING_HANDBRAKE:
        case HID_MAPPING_ACCELERATE:
        case HID_MAPPING_CAMERA_CLOSER:
        case HID_MAPPING_CAMERA_FARTHER:
        case HID_MAPPING_PED_LOOK_BACK:
        case HID_MAPPING_VEHICLE_LOOK_LEFT:
        case HID_MAPPING_VEHICLE_LOOK_RIGHT:
        case HID_MAPPING_VEHICLE_LOOK_BACK:
        case HID_MAPPING_HORN:
        case HID_MAPPING_NITRO:
        case HID_MAPPING_AUTO_HYDRAULICS:
        case HID_MAPPING_VEHICLE_BOMB:
        case HID_MAPPING_TURRET_LEFT:
        case HID_MAPPING_TURRET_RIGHT:
        case HID_MAPPING_SWAP_WEAPONS_AND_PURCHASE:
        case HID_MAPPING_WEAPON_ZOOM_IN:
        case HID_MAPPING_WEAPON_ZOOM_OUT:
        case HID_MAPPING_ENTER_AND_EXIT_TARGETING:
        case HID_MAPPING_FLIGHT_PRIMARY_ATTACK:
        case HID_MAPPING_FLIGHT_SECONDARY_ATTACK:
        case HID_MAPPING_FLIGHT_ASCEND:
        case HID_MAPPING_FLIGHT_DESCEND:
        case HID_MAPPING_FLIGHT_ALT_LEFT:
        case HID_MAPPING_FLIGHT_ALT_RIGHT:
        case HID_MAPPING_FLIGHT_ALT_UP:
        case HID_MAPPING_FLIGHT_ALT_DOWN:
        case HID_MAPPING_ALT_ATTACK:
        case HID_MAPPING_BLOCK:
        case HID_MAPPING_TAKE_COVER_LEFT:
        case HID_MAPPING_TAKE_COVER_RIGHT:
        case HID_MAPPING_TOGGLE_LANDING_GEAR:
        case HID_MAPPING_BASKETBALL_SHOOT:
        case HID_MAPPING_BUNNY_HOP:
        case HID_MAPPING_VEHICLE_STEER_X:
        case HID_MAPPING_VEHICLE_STEER_Y:
        case HID_MAPPING_VEHICLE_STEER_LEFT:
        case HID_MAPPING_VEHICLE_STEER_RIGHT:
            return true;
        default:
            return false;
    }
}

bool ShouldSuppressSourceHudNativeWidget(CWidgetGta* pWidget)
{
    (void)pWidget;
    // Keep native GTA touch controls active (analog stick, sprint, jump, attack, vehicle controls).
    // Native radar is still suppressed separately by SampUiController::ShouldSuppressNativeRadar().
    return false;
}

void ResetSuppressedWidgetTouch(CWidgetGta* pWidget, CVector2D* pVecOut)
{
    if(pVecOut)
    {
        pVecOut->x = 0.0f;
        pVecOut->y = 0.0f;
    }

    if(!pWidget) return;

    pWidget->m_fTapHoldTime = 0.0f;
    pWidget->m_bTaphold = false;
    pWidget->m_nTouchIndex = -1;
}

void DisableSuppressedNativeWidget(CWidgetGta* pWidget)
{
    if(!pWidget) return;

    pWidget->m_bEnabled = false;
    pWidget->m_bCachedEnabled = false;
    pWidget->m_Color.a = 0;
    ResetSuppressedWidgetTouch(pWidget, nullptr);
}
}

eWidgetState ProcessFixedWidget(CWidgetGta* pWidget)
{
    WidgetIDs widgetType = GetWidgetTypeFromWidget(pWidget);
    CPlayerPed *pPlayerPed = pGame ? pGame->FindPlayerPed() : nullptr;
    if (!pPlayerPed) return STATE_NONE;

    const bool edOnFoot = SampUiController::IsHudEditorOnFoot();
    const bool edVehicle = SampUiController::IsHudEditorVehicle();
    const bool inVehOrJet = pPlayerPed->IsInVehicle() || pPlayerPed->IsInJetpackMode();

    switch(widgetType)
    {
        case -1:
            return STATE_NONE;

        case WidgetIDs::WIDGET_ATTACK:
        case WidgetIDs::WIDGET_SPRINT:
        case WidgetIDs::WIDGET_BUTTON_SPRINT:
        case WidgetIDs::WIDGET_BUTTON_CROUCH:
        case WidgetIDs::WIDGET_BUTTON_DIVE:
        case WidgetIDs::WIDGET_BUTTON_SWIM:
        case WidgetIDs::WIDGET_ENTER_TARGETING:
        case WidgetIDs::WIDGET_EXIT_TARGETING:
        case WidgetIDs::WIDGET_SWAP_WEAPONS:
            if (edOnFoot) return STATE_NONE;
            if (edVehicle || inVehOrJet) return STATE_FIXED;
            break;

        case WidgetIDs::WIDGET_ACCELERATE:
        case WidgetIDs::WIDGET_BRAKE:
        case WidgetIDs::WIDGET_HANDBRAKE:
        case WidgetIDs::WIDGET_HORN:
        case WidgetIDs::WIDGET_CAM_TOGGLE:
        case WidgetIDs::WIDGET_VEHICLE_STEER_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_STEER_RIGHT:
        case WidgetIDs::WIDGET_VEHICLE_STEER_ANALOG:
        case WidgetIDs::WIDGET_CAR_SHOOT:
        case WidgetIDs::WIDGET_NITRO:
        case WidgetIDs::WIDGET_HYDRAULICS:
        case WidgetIDs::WIDGET_AUTO_HYDRAULICS:
        case WidgetIDs::WIDGET_DRIVE_HYBRID:
        case WidgetIDs::WIDGET_VEHICLE_SHOOT_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_SHOOT_RIGHT:
        case WidgetIDs::WIDGET_VC_SHOOT:
        case WidgetIDs::WIDGET_VC_SHOOT_ALT:
        case WidgetIDs::WIDGET_AIR_GUN:
        case WidgetIDs::WIDGET_ROCKET:
        case WidgetIDs::WIDGET_VEHICLE_BOMB:
        case WidgetIDs::WIDGET_VEHICLE_TURRET_LEFT:
        case WidgetIDs::WIDGET_VEHICLE_TURRET_RIGHT:
        case WidgetIDs::WIDGET_VEHICLE_SLIDER_LEFT_BUTTON:
        case WidgetIDs::WIDGET_VEHICLE_SLIDER_RIGHT_BUTTON:
        case WidgetIDs::WIDGET_SWIPE_RADIO:
            if (edVehicle) return STATE_NONE;
            if (edOnFoot || !inVehOrJet) return STATE_FIXED;
            break;

        case WidgetIDs::WIDGET_ENTER_CAR:
            if (edOnFoot || edVehicle) return STATE_NONE;
            if (pPlayerPed->IsInJetpackMode()) return STATE_NONE;
            if (pNetGame)
            {
                CVehiclePool *pVehiclePool = pNetGame->GetVehiclePool();
                if (pVehiclePool)
                {
                    VEHICLEID vehicleId = pVehiclePool->FindNearestToLocalPlayerPed();
                    if (vehicleId == INVALID_VEHICLE_ID) return STATE_FIXED;
                    CVehicle *pVehicle = pVehiclePool->GetAt(vehicleId);
                    if (pVehicle && pVehicle->m_pVehicle &&
                        !pPlayerPed->IsInVehicle() &&
                        pVehicle->m_pVehicle->GetDistanceFromLocalPlayerPed() > 10.0f)
                    {
                        return STATE_FIXED;
                    }
                }
            }
            break;
    }
    return STATE_NONE;
}

void CWidgetGta::SetEnabled(bool bEnabled) {
    m_bEnabled = bEnabled;
}

bool (*CWidget__IsTouched)(uintptr_t *thiz, CVector2D *pVecOut);
bool CWidget__IsTouched_hook(uintptr_t *thiz, CVector2D *pVecOut) {
//    if(*thiz == CWidgetGta::pWidgets[WIDGET_POSITION_HORN]) {
//        return true;
//    }
//    if(!CHUD::bIsShow)
//        return false;

    CWidgetGta* widget = reinterpret_cast<CWidgetGta*>(thiz);
    if(ShouldSuppressSourceHudNativeWidget(widget))
    {
        DisableSuppressedNativeWidget(widget);
        ResetSuppressedWidgetTouch(widget, pVecOut);
        return false;
    }

    if (SampUiController::ShouldSuppressNativeRadar() && widget &&
        (widget->m_HIDMapping == HID_MAPPING_RADAR ||
         (CTouchInterface::m_pWidgets && CTouchInterface::m_pWidgets[WidgetIDs::WIDGET_RADAR] == widget))) {
        if (pVecOut) {
            pVecOut->x = 0.0f;
            pVecOut->y = 0.0f;
        }
        widget->m_fTapHoldTime = 0.0f;
        widget->m_bTaphold = false;
        widget->m_nTouchIndex = -1;
        return false;
    }

    return CWidget__IsTouched(thiz, pVecOut);
}

bool (*CWidget__IsReleased)(uintptr_t *thiz, CVector2D *pVecOut);
bool CWidget__IsReleased_hook(uintptr_t *thiz, CVector2D *pVecOut) {
    CWidgetGta* widget = reinterpret_cast<CWidgetGta*>(thiz);
    if(ShouldSuppressSourceHudNativeWidget(widget))
    {
        DisableSuppressedNativeWidget(widget);
        ResetSuppressedWidgetTouch(widget, pVecOut);
        return false;
    }

    if (SampUiController::ShouldSuppressNativeRadar() && widget &&
        (widget->m_HIDMapping == HID_MAPPING_RADAR ||
         (CTouchInterface::m_pWidgets && CTouchInterface::m_pWidgets[WidgetIDs::WIDGET_RADAR] == widget))) {
        if (pVecOut) {
            pVecOut->x = 0.0f;
            pVecOut->y = 0.0f;
        }
        widget->m_fTapHoldTime = 0.0f;
        widget->m_bTaphold = false;
        widget->m_nTouchIndex = -1;
        return false;
    }

    return CWidget__IsReleased(thiz, pVecOut);
}

uintptr_t (*CWidget)(CWidgetButton* thiz, const char* name, uintptr_t* a3, int a4, uintptr_t* a5);
uintptr_t CWidget_hook(CWidgetButton* thiz, const char* name, uintptr_t*  a3, int a4, uintptr_t* a5)
{
    FLog("New Widget: \"%s\" 0x%zX", name, static_cast<size_t>(GTASAEngineApi::RebaseFromGta(reinterpret_cast<uintptr_t>(thiz))));

    SetWidgetFromName(name, thiz);
    if(IsSourceHudNativeWidgetName(name))
    {
        RememberSuppressedSourceHudNativeWidget(thiz);
    }
    return CWidget(thiz, name, a3, a4, a5);
}

void (*CWidget__SetEnabled)(CWidgetGta* pWidget, bool bEnabled);
void CWidget__SetEnabled_hook(CWidgetGta* pWidget, bool bEnabled)
{
    if(ShouldSuppressSourceHudNativeWidget(pWidget))
    {
        DisableSuppressedNativeWidget(pWidget);
        bEnabled = false;
    }

    if(pNetGame)
    {
        switch(ProcessFixedWidget(pWidget))
        {
            case STATE_NONE: break;
            case STATE_FIXED:
                bEnabled = false;
                break;
        }
    }

    CWidget__SetEnabled(pWidget, bEnabled);
}


namespace {
struct LiveDefaultRect {
    bool valid = false;
    float normX = 0.5f;
    float normY = 0.5f;
    float normW = 0.08f;
    float normH = 0.14f;
};

struct WidgetBaselineSnapshot {
    bool valid = false;
    float minX = 0.0f;
    float maxX = 0.0f;
    float minY = 0.0f;
    float maxY = 0.0f;
    float extraL = 0.0f;
    float extraR = 0.0f;
    float extraT = 0.0f;
    float extraB = 0.0f;
    uint8_t baseAlpha = 255;

    bool appliedActive = false;
    float appliedMinX = 0.0f;
    float appliedMaxX = 0.0f;
    float appliedMinY = 0.0f;
    float appliedMaxY = 0.0f;
    uint8_t appliedAlpha = 255;
};

struct WidgetOverrideEntry {
    bool customized = false;
    float normX = 0.5f;
    float normY = 0.5f;
    float sizeScale = 1.0f;
    float opacity = 1.0f;
};

std::mutex g_hudOverrideMutex;
std::array<LiveDefaultRect, WidgetIDs::NUM_WIDGETS> g_liveDefaultRects{};
std::array<WidgetBaselineSnapshot, WidgetIDs::NUM_WIDGETS> g_widgetBaselines{};
std::array<WidgetOverrideEntry, WidgetIDs::NUM_WIDGETS> g_footOverrides{};
std::array<WidgetOverrideEntry, WidgetIDs::NUM_WIDGETS> g_vehOverrides{};
bool g_hudDiskLoaded = false;

bool NearlyEqual(float a, float b) {
    return std::fabs(a - b) <= 0.75f;
}

int ResolveIniKeyToWidget(const char* id, bool& outInVehicle) {
    if (!id) return -1;
    outInVehicle = false;
    if (!std::strcmp(id, "foot_attack")) return WidgetIDs::WIDGET_ATTACK;
    if (!std::strcmp(id, "foot_sprint")) return WidgetIDs::WIDGET_SPRINT;
    if (!std::strcmp(id, "foot_jump")) return WidgetIDs::WIDGET_BUTTON_SPRINT;
    if (!std::strcmp(id, "foot_aim")) return WidgetIDs::WIDGET_ENTER_TARGETING;
    if (!std::strcmp(id, "foot_crouch")) return WidgetIDs::WIDGET_BUTTON_CROUCH;
    if (!std::strcmp(id, "foot_weapon")) return WidgetIDs::WIDGET_SWAP_WEAPONS;
    if (!std::strcmp(id, "foot_enter")) return WidgetIDs::WIDGET_ENTER_CAR;

    outInVehicle = true;
    if (!std::strcmp(id, "veh_gas")) return WidgetIDs::WIDGET_ACCELERATE;
    if (!std::strcmp(id, "veh_brake")) return WidgetIDs::WIDGET_BRAKE;
    if (!std::strcmp(id, "veh_left")) return WidgetIDs::WIDGET_VEHICLE_STEER_LEFT;
    if (!std::strcmp(id, "veh_right")) return WidgetIDs::WIDGET_VEHICLE_STEER_RIGHT;
    if (!std::strcmp(id, "veh_handbrake")) return WidgetIDs::WIDGET_HANDBRAKE;
    if (!std::strcmp(id, "veh_exit")) return WidgetIDs::WIDGET_ENTER_CAR;
    if (!std::strcmp(id, "veh_horn")) return WidgetIDs::WIDGET_HORN;
    if (!std::strcmp(id, "veh_cam")) return WidgetIDs::WIDGET_CAM_TOGGLE;
    return -1;
}

void RecordLiveDefaultRectLocked(int wid, float cx, float cy, float w, float h) {
    if (wid < 0 || wid >= WidgetIDs::NUM_WIDGETS) return;
    if (w <= 0.005f || h <= 0.005f) return;
    g_liveDefaultRects[wid].valid = true;
    g_liveDefaultRects[wid].normX = std::clamp(cx, 0.02f, 0.98f);
    g_liveDefaultRects[wid].normY = std::clamp(cy, 0.04f, 0.96f);
    g_liveDefaultRects[wid].normW = std::clamp(w, 0.03f, 0.35f);
    g_liveDefaultRects[wid].normH = std::clamp(h, 0.04f, 0.45f);
}

void ApplyOrderedRect(CRect& rect, float minX, float maxX, float minY, float maxY,
                      bool xNormal, bool yNormal) {
    if (xNormal) {
        rect.left = minX;
        rect.right = maxX;
    } else {
        rect.right = minX;
        rect.left = maxX;
    }
    if (yNormal) {
        rect.top = minY;
        rect.bottom = maxY;
    } else {
        rect.bottom = minY;
        rect.top = maxY;
    }
}
}  // namespace

void EnsureHudWidgetOverridesLoadedFromDisk() {
    std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
    if (g_hudDiskLoaded) return;
    g_hudDiskLoaded = true;

    if (!g_pszStorage || !g_pszStorage[0]) return;
    char path[512]{};
    std::snprintf(path, sizeof(path), "%sSAMP/hud_layout.ini", g_pszStorage);
    std::FILE* fp = std::fopen(path, "r");
    if (!fp) return;

    char line[160]{};
    bool isV2 = false;
    while (std::fgets(line, sizeof(line), fp)) {
        if (std::strncmp(line, "# xyron_hud_v2", 14) == 0) {
            isV2 = true;
            continue;
        }
        if (!isV2) continue;
        char id[32]{};
        float x = 0.0f, y = 0.0f, sz = 1.0f, op = 1.0f;
        int custom = 0;
        if (std::sscanf(line, "%31[^=]=%f,%f,%f,%f,%d", id, &x, &y, &sz, &op, &custom) == 6) {
            bool inVeh = false;
            const int wid = ResolveIniKeyToWidget(id, inVeh);
            if (wid >= 0 && wid < WidgetIDs::NUM_WIDGETS && custom != 0) {
                auto& table = inVeh ? g_vehOverrides : g_footOverrides;
                table[wid].customized = true;
                table[wid].normX = std::clamp(x, 0.04f, 0.96f);
                table[wid].normY = std::clamp(y, 0.08f, 0.92f);
                table[wid].sizeScale = std::clamp(sz, 0.5f, 1.5f);
                table[wid].opacity = std::clamp(op, 0.25f, 1.0f);
            }
        }
    }
    std::fclose(fp);
}

void SetHudWidgetOverrides(const HudWidgetOverride* items, int count, bool inVehicle) {
    std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
    g_hudDiskLoaded = true;
    auto& table = inVehicle ? g_vehOverrides : g_footOverrides;
    if (!items || count <= 0) return;
    for (int i = 0; i < count; ++i) {
        const int wid = items[i].widgetId;
        if (wid < 0 || wid >= WidgetIDs::NUM_WIDGETS) continue;
        table[wid].customized = items[i].customized;
        table[wid].normX = std::clamp(items[i].normX, 0.04f, 0.96f);
        table[wid].normY = std::clamp(items[i].normY, 0.08f, 0.92f);
        table[wid].sizeScale = std::clamp(items[i].sizeScale, 0.5f, 1.5f);
        table[wid].opacity = std::clamp(items[i].opacity, 0.25f, 1.0f);
    }
}

void ClearHudWidgetOverrides(bool inVehicle) {
    std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
    g_hudDiskLoaded = true;
    auto& table = inVehicle ? g_vehOverrides : g_footOverrides;
    for (auto& entry : table) {
        entry = WidgetOverrideEntry{};
    }
}

bool GetLiveHudWidgetDefaultNormRect(int widgetId, float& outNormX, float& outNormY,
                                     float& outNormW, float& outNormH) {
    if (widgetId < 0 || widgetId >= WidgetIDs::NUM_WIDGETS) return false;
    {
        std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
        if (g_liveDefaultRects[widgetId].valid) {
            outNormX = g_liveDefaultRects[widgetId].normX;
            outNormY = g_liveDefaultRects[widgetId].normY;
            outNormW = g_liveDefaultRects[widgetId].normW;
            outNormH = g_liveDefaultRects[widgetId].normH;
            return true;
        }
    }

    CWidgetGta* w = m_pWidgets[widgetId];
    if (!w && CTouchInterface::m_pWidgets) {
        w = CTouchInterface::m_pWidgets[widgetId];
    }
    if (!w || !RsGlobal || RsGlobal->maximumWidth <= 0 || RsGlobal->maximumHeight <= 0) {
        return false;
    }

    const float sw = static_cast<float>(RsGlobal->maximumWidth);
    const float sh = static_cast<float>(RsGlobal->maximumHeight);
    const float minX = std::min(w->m_RectScreen.left, w->m_RectScreen.right);
    const float maxX = std::max(w->m_RectScreen.left, w->m_RectScreen.right);
    const float minY = std::min(w->m_RectScreen.top, w->m_RectScreen.bottom);
    const float maxY = std::max(w->m_RectScreen.top, w->m_RectScreen.bottom);
    const float rw = maxX - minX;
    const float rh = maxY - minY;
    if (rw <= 2.0f || rh <= 2.0f) return false;

    outNormX = std::clamp((minX + maxX) * 0.5f / sw, 0.04f, 0.96f);
    outNormY = std::clamp((minY + maxY) * 0.5f / sh, 0.08f, 0.92f);
    outNormW = std::clamp(rw / sw, 0.03f, 0.35f);
    outNormH = std::clamp(rh / sh, 0.04f, 0.45f);
    return true;
}

void (*CWidgetButton__Update)(CWidgetButton* thiz);
void CWidgetButton__Update_hook(CWidgetButton* thiz) {
    if(ShouldSuppressSourceHudNativeWidget(thiz))
    {
        DisableSuppressedNativeWidget(thiz);
        return;
    }

    if(pNetGame)
    {
        if (ProcessFixedWidget(thiz) == STATE_FIXED)
        {
            thiz->m_bEnabled = false;
            thiz->m_bCachedEnabled = false;
            ResetSuppressedWidgetTouch(thiz, nullptr);
            return;
        }
    }

    CWidgetButton__Update(thiz);

    if (!thiz || !pNetGame || !RsGlobal || RsGlobal->maximumWidth <= 0 || RsGlobal->maximumHeight <= 0) {
        return;
    }

    EnsureHudWidgetOverridesLoadedFromDisk();

    const WidgetIDs wid = GetWidgetTypeFromWidget(thiz);
    if (wid < 0 || wid >= WidgetIDs::NUM_WIDGETS) {
        return;
    }

    const float sw = static_cast<float>(RsGlobal->maximumWidth);
    const float sh = static_cast<float>(RsGlobal->maximumHeight);

    const bool screenXNormal = (thiz->m_RectScreen.left <= thiz->m_RectScreen.right);
    const bool screenYNormal = (thiz->m_RectScreen.top <= thiz->m_RectScreen.bottom);
    const float curMinX = std::min(thiz->m_RectScreen.left, thiz->m_RectScreen.right);
    const float curMaxX = std::max(thiz->m_RectScreen.left, thiz->m_RectScreen.right);
    const float curMinY = std::min(thiz->m_RectScreen.top, thiz->m_RectScreen.bottom);
    const float curMaxY = std::max(thiz->m_RectScreen.top, thiz->m_RectScreen.bottom);
    const float curW = curMaxX - curMinX;
    const float curH = curMaxY - curMinY;
    if (curW <= 2.0f || curH <= 2.0f) {
        return;
    }

    const bool padXNormal = (thiz->m_RectPaddedScreen.left <= thiz->m_RectPaddedScreen.right);
    const bool padYNormal = (thiz->m_RectPaddedScreen.top <= thiz->m_RectPaddedScreen.bottom);
    const float padMinX = std::min(thiz->m_RectPaddedScreen.left, thiz->m_RectPaddedScreen.right);
    const float padMaxX = std::max(thiz->m_RectPaddedScreen.left, thiz->m_RectPaddedScreen.right);
    const float padMinY = std::min(thiz->m_RectPaddedScreen.top, thiz->m_RectPaddedScreen.bottom);
    const float padMaxY = std::max(thiz->m_RectPaddedScreen.top, thiz->m_RectPaddedScreen.bottom);

    CPedGTA* rawPed = GamePool_FindPlayerPed();
    const bool inVehicle = SampUiController::IsHudEditorVehicle() || (!SampUiController::IsHudEditorOnFoot() && (rawPed != nullptr) && rawPed->IsInVehicle());

    WidgetOverrideEntry ov{};
    WidgetBaselineSnapshot base{};
    bool restoreOriginal = false;
    {
        std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
        WidgetBaselineSnapshot& snap = g_widgetBaselines[wid];
        const bool isSameAsApplied = snap.appliedActive &&
                NearlyEqual(curMinX, snap.appliedMinX) &&
                NearlyEqual(curMaxX, snap.appliedMaxX) &&
                NearlyEqual(curMinY, snap.appliedMinY) &&
                NearlyEqual(curMaxY, snap.appliedMaxY);
        if (!snap.valid || !isSameAsApplied) {
            snap.valid = true;
            snap.minX = curMinX;
            snap.maxX = curMaxX;
            snap.minY = curMinY;
            snap.maxY = curMaxY;
            snap.extraL = std::max(0.0f, curMinX - padMinX);
            snap.extraR = std::max(0.0f, padMaxX - curMaxX);
            snap.extraT = std::max(0.0f, curMinY - padMinY);
            snap.extraB = std::max(0.0f, padMaxY - curMaxY);
            snap.baseAlpha = thiz->m_Color.a > 0 ? thiz->m_Color.a : 255;
        } else if (thiz->m_Color.a > 0 && (!snap.appliedActive || thiz->m_Color.a != snap.appliedAlpha)) {
            snap.baseAlpha = thiz->m_Color.a;
        }

        const float baseW = snap.maxX - snap.minX;
        const float baseH = snap.maxY - snap.minY;
        RecordLiveDefaultRectLocked(wid, (snap.minX + snap.maxX) * 0.5f / sw,
                                    (snap.minY + snap.maxY) * 0.5f / sh, baseW / sw, baseH / sh);

        const auto& table = inVehicle ? g_vehOverrides : g_footOverrides;
        ov = table[wid];
        if (!ov.customized && snap.appliedActive) {
            restoreOriginal = true;
            snap.appliedActive = false;
        }
        base = snap;
    }

    if (!ov.customized) {
        if (restoreOriginal && base.valid) {
            ApplyOrderedRect(thiz->m_RectScreen, base.minX, base.maxX, base.minY, base.maxY,
                             screenXNormal, screenYNormal);
            ApplyOrderedRect(thiz->m_RectPaddedScreen,
                             base.minX - base.extraL, base.maxX + base.extraR,
                             base.minY - base.extraT, base.maxY + base.extraB,
                             padXNormal, padYNormal);
            if (thiz->m_Color.a > 0) {
                thiz->m_Color.a = base.baseAlpha;
            }
        }
        return;
    }

    const float defW = base.maxX - base.minX;
    const float defH = base.maxY - base.minY;
    const float newW = defW * ov.sizeScale;
    const float newH = defH * ov.sizeScale;
    const float newCx = std::clamp(ov.normX * sw, newW * 0.5f, std::max(newW * 0.5f, sw - newW * 0.5f));
    const float newCy = std::clamp(ov.normY * sh, newH * 0.5f, std::max(newH * 0.5f, sh - newH * 0.5f));

    const float nMinX = newCx - newW * 0.5f;
    const float nMaxX = newCx + newW * 0.5f;
    const float nMinY = newCy - newH * 0.5f;
    const float nMaxY = newCy + newH * 0.5f;

    ApplyOrderedRect(thiz->m_RectScreen, nMinX, nMaxX, nMinY, nMaxY, screenXNormal, screenYNormal);
    ApplyOrderedRect(thiz->m_RectPaddedScreen,
                     nMinX - base.extraL * ov.sizeScale,
                     nMaxX + base.extraR * ov.sizeScale,
                     nMinY - base.extraT * ov.sizeScale,
                     nMaxY + base.extraB * ov.sizeScale,
                     padXNormal, padYNormal);

    uint8_t outAlpha = thiz->m_Color.a;
    if (thiz->m_Color.a > 0) {
        const float scaledA = std::clamp(static_cast<float>(base.baseAlpha) * ov.opacity, 20.0f, 255.0f);
        outAlpha = static_cast<uint8_t>(scaledA);
        thiz->m_Color.a = outAlpha;
    }

    {
        std::lock_guard<std::mutex> lock(g_hudOverrideMutex);
        WidgetBaselineSnapshot& snap = g_widgetBaselines[wid];
        snap.appliedActive = true;
        snap.appliedMinX = nMinX;
        snap.appliedMaxX = nMaxX;
        snap.appliedMinY = nMinY;
        snap.appliedMaxY = nMaxY;
        snap.appliedAlpha = outAlpha;
    }
}

void CWidgetGta::InjectHooks() {
    GTASAEngineApi::InstallWidgetButtonUpdateHook(&CWidgetButton__Update_hook, &CWidgetButton__Update);
    CHook::InlineHook("_ZN13CWidgetButtonC2EPKcRK14WidgetPositionjj10HIDMapping", &CWidget_hook, &CWidget);
    CHook::InlineHook("_ZN7CWidget10SetEnabledEb", &CWidget__SetEnabled_hook, &CWidget__SetEnabled);
    GTASAEngineApi::InstallWidgetTouchHooks(&CWidget__IsTouched_hook, &CWidget__IsTouched,
                                            &CWidget__IsReleased_hook, &CWidget__IsReleased);
}

void CWidgetGta::SetTexture(const char *name) {
    m_Sprite.m_pTexture = CUtil::LoadTextureFromDB("mobile", name);
}

bool CWidgetGta::IsReleased(CVector2D *pVecOut) {
    return GTASAEngineApi::WidgetIsReleased(this, pVecOut);
}

bool CWidgetGta::IsTouched(CVector2D *pVecOut) {
    return GTASAEngineApi::WidgetIsTouched(this, pVecOut);
}
