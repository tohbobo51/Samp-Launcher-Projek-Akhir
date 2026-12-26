LOCAL_PATH := $(call my-dir)

# 1) Prebuilt opus static library
include $(CLEAR_VARS)
LOCAL_MODULE := libopus
LOCAL_SRC_FILES := vendor/libs/libopus.a
include $(PREBUILT_STATIC_LIBRARY)

# 2) Prebuilt SAMPMobileCef static library
include $(CLEAR_VARS)
LOCAL_MODULE := libSAMPMobileCef
LOCAL_SRC_FILES := vendor/cef/libSAMPMobileCef.a
include $(PREBUILT_STATIC_LIBRARY)

# 3) Main libSAMP shared library
include $(CLEAR_VARS)
LOCAL_MODULE := libSAMP
LOCAL_C_INCLUDES += $(LOCAL_PATH) $(wildcard $(LOCAL_PATH)/vendor/)

FILE_LIST := $(wildcard $(LOCAL_PATH)/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/**/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/**/**/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/**/**/**/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/**/**/**/**/*.c*)
FILE_LIST += $(wildcard $(LOCAL_PATH)/**/**/**/**/**/**/*.c*)
LOCAL_SRC_FILES := $(FILE_LIST:$(LOCAL_PATH)/%=%)

LOCAL_LDLIBS := -llog -lz -ljnigraphics -landroid -lEGL -lGLESv2 -lOpenSLES
LOCAL_STATIC_LIBRARIES := libopus libSAMPMobileCef
LOCAL_CPPFLAGS := -w -s -Wall -fvisibility=default -pthread -O2 -std=c++14 -fexceptions -frtti -fstrict-aliasing -fno-omit-frame-pointer -mfloat-abi=soft -fstack-protector -fno-short-enums
LOCAL_CFLAGS := -DRAKSAMP_CLIENT

include $(BUILD_SHARED_LIBRARY)
