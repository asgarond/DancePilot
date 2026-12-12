LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := dancepilot_tempo
# Rubber Band is a git submodule (rubberband/, v4.0.0); its single-file build needs no other library.
LOCAL_SRC_FILES := tempo_jni.cpp rubberband/single/RubberBandSingle.cpp
LOCAL_C_INCLUDES := $(LOCAL_PATH)/rubberband
# Optimised in debug builds too: the R3 engine is too slow for real time without it.
LOCAL_CFLAGS := -O3 -DNDEBUG -ffast-math
LOCAL_CPPFLAGS := -std=c++17 -fexceptions -frtti
include $(BUILD_SHARED_LIBRARY)
