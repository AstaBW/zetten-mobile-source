/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * Ponte JNI para o status "Jogando ZETTEN CLIENT" no Discord (Discord Social SDK, opcional).
 * Só é compilada quando o SDK do Discord (libs/discord_partner_sdk.aar) está presente; o SDK não faz
 * parte deste código-fonte e precisa ser baixado no Discord Developer Portal por quem for compilar.
 * Usa o modo sem login: conversa com o app do Discord instalado e logado no aparelho.
 */
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <android/log.h>
#include <jni.h>
#include <memory>
#include <mutex>
#include <string>

#define TAG "ZettenDiscord"

static std::shared_ptr<discordpp::Client> gClient;
static std::mutex gLock;

static std::string str(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_movtery_zalithlauncher_zetten_ZettenDiscord_nativeInit(JNIEnv *, jclass, jlong appId) {
    std::lock_guard<std::mutex> g(gLock);
    if (gClient) return JNI_TRUE;
    gClient = std::make_shared<discordpp::Client>();
    gClient->AddLogCallback(
        [](std::string message, discordpp::LoggingSeverity severity) {
            __android_log_print(severity >= discordpp::LoggingSeverity::Warning ? ANDROID_LOG_WARN : ANDROID_LOG_DEBUG,
                                TAG, "%s", message.c_str());
        },
        discordpp::LoggingSeverity::Warning);
    gClient->SetApplicationId(static_cast<uint64_t>(appId));
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_zetten_ZettenDiscord_nativeSetPresence(
    JNIEnv *env, jclass, jstring details, jstring state, jlong startMillis, jstring largeImage, jstring largeText) {
    std::lock_guard<std::mutex> g(gLock);
    if (!gClient) return;
    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    // Sem login, o Discord do celular não puxa o nome do app e mostra "Game": manda o nome junto
    activity.SetName(str(env, largeText));
    activity.SetDetails(str(env, details));
    activity.SetState(str(env, state));
    discordpp::ActivityTimestamps ts;
    ts.SetStart(static_cast<uint64_t>(startMillis));
    activity.SetTimestamps(ts);
    discordpp::ActivityAssets assets;
    assets.SetLargeImage(str(env, largeImage));
    assets.SetLargeText(str(env, largeText));
    activity.SetAssets(assets);
    gClient->UpdateRichPresence(activity, [](discordpp::ClientResult result) {
        if (result.Successful()) {
            __android_log_print(ANDROID_LOG_INFO, TAG, "status no Discord atualizado");
        } else {
            __android_log_print(ANDROID_LOG_WARN, TAG, "status no Discord falhou: %s", result.ToString().c_str());
        }
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_zetten_ZettenDiscord_nativeClear(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> g(gLock);
    if (gClient) gClient->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_zetten_ZettenDiscord_nativeTick(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> g(gLock);
    if (gClient) discordpp::RunCallbacks();
}
