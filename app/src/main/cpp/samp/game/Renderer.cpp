//
// Created by x1y2z on 15.11.2023.
//

#include "Renderer.h"
#include "../main.h"
#include "GTASAEngineApi.h"

void CRenderer::InjectHooks() {
    GTASAEngineApi::BindRendererGlobals(&ms_bRenderOutsideTunnels,
                                        &m_loadingPriority,
                                        &ms_aVisibleEntityPtrs,
                                        &ms_nNoOfVisibleEntities,
                                        nullptr,
                                        nullptr,
                                        nullptr,
                                        nullptr,
                                        nullptr,
                                        nullptr);
}
