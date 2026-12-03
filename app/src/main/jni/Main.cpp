
#include "Includes.h"
#include "CODM.h"

#include <cstdlib>
#include <string>

bool titleValid = false;

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_gotoubun_Floating_Title(JNIEnv *env, jobject thiz) {
    if (env == nullptr) {
        return nullptr;
    }

    titleValid = true;
    return env->NewStringUTF("PMods Sausage");
}

}

// Recebe as configurações enviadas pelo Java
void native_onSendConfig(JNIEnv *env, jobject thiz, jstring s, jstring v) {

    if (env == nullptr || s == nullptr || v == nullptr) {
        return;
    }

    const char *config = env->GetStringUTFChars(s, nullptr);

    if (config == nullptr) {
        return;
    }

    const char *value = env->GetStringUTFChars(v, nullptr);

    if (value == nullptr) {
        env->ReleaseStringUTFChars(s, config);
        return;
    }

    unsigned long parsedValue = strtoul(value, nullptr, 0);

    Config[std::string(config)] = (u_long) parsedValue;

    // Libera as strings utilizadas
    env->ReleaseStringUTFChars(s, config);
    env->ReleaseStringUTFChars(v, value);
}

int Register1(JNIEnv *env) {

    if (env == nullptr) {
        return -1;
    }

    JNINativeMethod methods[] = {
        {
            "onSendConfig",
            "(Ljava/lang/String;Ljava/lang/String;)V",
            (void *) native_onSendConfig
        },
        {
            "onCanvasDraw",
            "(Landroid/graphics/Canvas;IIF)V",
            (void *) native_onCanvasDraw
        }
    };

    jclass clazz = env->FindClass("com/gotoubun/Floating");

    if (clazz == nullptr) {
        return -1;
    }

    jint result = env->RegisterNatives(
        clazz,
        methods,
        sizeof(methods) / sizeof(methods[0])
    );

    env->DeleteLocalRef(clazz);

    if (result != JNI_OK) {
        return -1;
    }

    return 0;
}

int Register2(JNIEnv *env) {

    if (env == nullptr) {
        return -1;
    }

    JNINativeMethod methods[] = {
        {
            "Init",
            "(Landroid/content/Context;)V",
            (void *) native_Init
        }
    };

    jclass clazz = env->FindClass("com/gotoubun/Launcher");

    if (clazz == nullptr) {
        return -1;
    }

    jint result = env->RegisterNatives(
        clazz,
        methods,
        sizeof(methods) / sizeof(methods[0])
    );

    env->DeleteLocalRef(clazz);

    if (result != JNI_OK) {
        return -1;
    }

    return 0;
}

JNIEXPORT jint JNICALL
JNI_OnLoad(JavaVM *vm, void *reserved) {

    if (vm == nullptr) {
        return JNI_ERR;
    }

    JNIEnv *env = nullptr;

    jint status = vm->GetEnv(
        (void **) &env,
        JNI_VERSION_1_6
    );

    if (status != JNI_OK || env == nullptr) {
        return JNI_ERR;
    }

    if (Register1(env) != 0) {
        return JNI_ERR;
    }

    if (Register2(env) != 0) {
        return JNI_ERR;
    }

    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
JNI_OnUnload(JavaVM *vm, void *reserved) {

    // Nenhuma liberação adicional necessária aqui.
}
