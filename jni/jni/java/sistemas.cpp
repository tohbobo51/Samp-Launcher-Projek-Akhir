#include "main.h"
#include "game/game.h"
#include "net/netgame.h"
#include "jniutil.h"

extern CGame *pGame;
extern UI *pUI;
extern CNetGame *pNetGame;

bool bNeedEnterVehicle = false;
bool OpenButton = false;
extern bool Mchat;

extern "C" {
	JNIEXPORT void JNICALL Java_com_xyron_game_main_ui_RadialMenu_sendCommand(JNIEnv* pEnv, jobject thiz, jbyteArray str)
	{
		jboolean isCopy = true;

		jbyte* pMsg = pEnv->GetByteArrayElements(str, &isCopy);
		jsize length = pEnv->GetArrayLength(str);

		std::string szStr((char*)pMsg, length);

		if(pNetGame) {
			pNetGame->SendChatCommand((char*)szStr.c_str());
		}

		pEnv->ReleaseByteArrayElements(str, pMsg, JNI_ABORT);
	}
}

extern "C" {
	JNIEXPORT void JNICALL Java_com_xyron_game_main_SAMP_sendCommandV(JNIEnv* pEnv, jobject thiz, jbyteArray str)
	{
		jboolean isCopy = true;

		jbyte* pMsg = pEnv->GetByteArrayElements(str, &isCopy);
		jsize length = pEnv->GetArrayLength(str);

		std::string szStr((char*)pMsg, length);

		if(pNetGame) {
			pNetGame->SendChatCommand((char*)szStr.c_str());
		}

		pEnv->ReleaseByteArrayElements(str, pMsg, JNI_ABORT);
	}
}
extern "C"
{
	JNIEXPORT void JNICALL
	Java_com_xyron_game_main_SAMP_ClickEnterPassengerButton(JNIEnv *env, jobject thiz) 
	{
		bNeedEnterVehicle = true;
	}
}
extern "C"
{
	JNIEXPORT void JNICALL
	Java_com_xyron_game_main_SAMP_ClickLockVehicleButton(JNIEnv *env, jobject thiz) 
	{
		pNetGame->SendChatCommand("/trancar");
	}
}

extern "C" {
	JNIEXPORT void JNICALL Java_com_xyron_game_main_SAMP_onClickButton(JNIEnv* pEnv, jobject thiz, jint action)
	{
		switch(action) 
		{
			case 1: // Y
			{
				LocalPlayerKeys.bKeys[ePadKeys::KEY_YES] = true;
				break;
			}
			case 2: // F
			{
				LocalPlayerKeys.bKeys[ePadKeys::KEY_SECONDARY_ATTACK] = true;
				break;
			}
		}
	}		
}

extern "C"
{
	JNIEXPORT void JNICALL
	Java_com_xyron_game_main_SAMP_MostrarChat(JNIEnv *env, jobject thiz) 
	{
		if (Mchat == false) {
			if (pUI) { pUI->chat()->setVisible(true); Mchat = true; }
		}
		else {
			if (pUI) { pUI->chat()->setVisible(false); Mchat = false; }
		} 
	}
}

/*
		if (Tab == 0) {
			if (pUI) { pUI->playertablist()->show(); Tab = 1; }
		}
		else {
			Tab = 0;
		} 
*/
extern "C" {
    JNIEXPORT void JNICALL Java_com_xyron_game_main_SAMP_sendCustomPacket(JNIEnv* pEnv, jobject thiz, jint eventId, jbyteArray payload)
    {
        if (!pNetGame || !pNetGame->GetRakClient() || !payload) {
            return;
        }
        jboolean isCopy = false;
        jbyte* pData = pEnv->GetByteArrayElements(payload, &isCopy);
        jsize len = pEnv->GetArrayLength(payload);
        if (len > 4096) {
            len = 4096;
        }
        RakNet::BitStream bs;
        bs.Write((uint8_t)ID_CUSTOM_CEF);
        bs.Write((int32_t)eventId);
        bs.Write((uint16_t)len);
        if (len > 0 && pData) {
            bs.Write((const char*)pData, len);
        }
        pNetGame->GetRakClient()->Send(&bs, HIGH_PRIORITY, RELIABLE_ORDERED, 0);
        if (pData) {
            pEnv->ReleaseByteArrayElements(payload, pData, JNI_ABORT);
        }
    }
}
