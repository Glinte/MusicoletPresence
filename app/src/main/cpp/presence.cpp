// Thin JNI wrapper over the Discord Social SDK. All calls come from one Java thread.
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <android/log.h>
#include <jni.h>

#include <memory>
#include <string>

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "MusicoletPresence", __VA_ARGS__)

static std::shared_ptr<discordpp::Client> client;

static std::string str(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Details/State must be 2-128 chars.
static std::string field(std::string s) {
    if (s.size() > 128) s.resize(128);
    while (s.size() < 2) s += ' ';
    return s;
}

extern "C" {

JNIEXPORT void JNICALL
Java_dev_musicoletpresence_Presence_nativeInit(JNIEnv *, jclass, jlong appId) {
    if (client) return;
    client = std::make_shared<discordpp::Client>();
    client->SetApplicationId(static_cast<uint64_t>(appId));
}

JNIEXPORT void JNICALL
Java_dev_musicoletpresence_Presence_nativeUpdate(JNIEnv *env, jclass, jstring title, jstring artist,
                                                 jstring album, jstring cover, jlong startMs,
                                                 jlong endMs) {
    if (!client) return;
    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Listening);
    activity.SetName("Musicolet"); // otherwise Discord shows "Game"
    activity.SetStatusDisplayType(discordpp::StatusDisplayTypes::Details);
    activity.SetDetails(field(str(env, title)));
    activity.SetState(field(str(env, artist)));

    // Large image: the looked-up cover URL, else an art asset named "musicolet"
    // (blank if the Discord application has no such asset).
    std::string coverUrl = str(env, cover);
    std::string albumName = str(env, album);
    discordpp::ActivityAssets assets;
    assets.SetLargeImage(coverUrl.empty() ? std::string("musicolet") : coverUrl);
    if (!albumName.empty()) assets.SetLargeText(field(albumName));
    activity.SetAssets(assets);

    if (startMs > 0) {
        discordpp::ActivityTimestamps ts;
        ts.SetStart(static_cast<uint64_t>(startMs));
        if (endMs > startMs) ts.SetEnd(static_cast<uint64_t>(endMs));
        activity.SetTimestamps(ts);
    }

    client->UpdateRichPresence(std::move(activity), [](discordpp::ClientResult result) {
        if (result.Successful()) LOG("presence updated");
        else LOG("presence failed: %s", result.Error().c_str());
    });
}

JNIEXPORT void JNICALL
Java_dev_musicoletpresence_Presence_nativeClear(JNIEnv *, jclass) {
    if (client) client->ClearRichPresence();
}

JNIEXPORT void JNICALL
Java_dev_musicoletpresence_Presence_nativeRunCallbacks(JNIEnv *, jclass) {
    discordpp::RunCallbacks();
}

}
