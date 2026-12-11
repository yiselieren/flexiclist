#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <memory>
#include <string>
#include <thread>
#include <vector>

#include "whisper.h"

extern "C" {
#include "flite.h"
cst_voice *register_cmu_us_slt(const char *directory);
}

namespace {

struct Recognizer {
    whisper_context *whisper = nullptr;
    whisper_vad_context *vad = nullptr;

    ~Recognizer() {
        if (vad != nullptr) {
            whisper_vad_free(vad);
        }
        if (whisper != nullptr) {
            whisper_free(whisper);
        }
    }
};

std::string javaString(JNIEnv *env, jstring value) {
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) {
        return {};
    }
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

std::vector<float> audioSamples(JNIEnv *env, jshortArray audio, int length) {
    std::vector<jshort> pcm(length);
    env->GetShortArrayRegion(audio, 0, length, pcm.data());
    std::vector<float> samples(length);
    std::transform(pcm.begin(), pcm.end(), samples.begin(), [](jshort sample) {
        return static_cast<float>(sample) / 32768.0f;
    });
    return samples;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_yiselieren_flexiclist_OfflineSpeech_openRecognizer(
        JNIEnv *env, jclass, jstring model_path, jstring vad_path) {
    whisper_log_set([](ggml_log_level level, const char *message, void *) {
        if (level == GGML_LOG_LEVEL_ERROR) {
            __android_log_write(ANDROID_LOG_ERROR, "FlexiCListSpeech", message);
        }
    }, nullptr);
    auto recognizer = std::make_unique<Recognizer>();
    if (model_path != nullptr) {
        auto params = whisper_context_default_params();
        params.use_gpu = false;
        recognizer->whisper = whisper_init_from_file_with_params(javaString(env, model_path).c_str(), params);
        if (recognizer->whisper == nullptr) {
            return 0;
        }
    }
    auto vad_params = whisper_vad_default_context_params();
    vad_params.use_gpu = false;
    vad_params.n_threads = 1;
    recognizer->vad = whisper_vad_init_from_file_with_params(javaString(env, vad_path).c_str(), vad_params);
    if (recognizer->vad == nullptr) {
        return 0;
    }
    return reinterpret_cast<jlong>(recognizer.release());
}

extern "C" JNIEXPORT void JNICALL
Java_com_yiselieren_flexiclist_OfflineSpeech_closeRecognizer(JNIEnv *, jclass, jlong handle) {
    delete reinterpret_cast<Recognizer *>(handle);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_yiselieren_flexiclist_OfflineSpeech_containsSpeech(
        JNIEnv *env, jclass, jlong handle, jshortArray audio) {
    auto *recognizer = reinterpret_cast<Recognizer *>(handle);
    auto samples = audioSamples(env, audio, env->GetArrayLength(audio));
    if (!whisper_vad_detect_speech(recognizer->vad, samples.data(), samples.size())) {
        return false;
    }
    float *probabilities = whisper_vad_probs(recognizer->vad);
    int count = whisper_vad_n_probs(recognizer->vad);
    for (int index = std::max(0, count - 4); index < count; index++) {
        if (probabilities[index] >= 0.65f) {
            return true;
        }
    }
    return false;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_yiselieren_flexiclist_OfflineSpeech_transcribe(
        JNIEnv *env, jclass, jlong handle, jshortArray audio, jint length) {
    auto *recognizer = reinterpret_cast<Recognizer *>(handle);
    auto samples = audioSamples(env, audio, length);
    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = "en";
    params.n_threads = std::clamp(std::thread::hardware_concurrency(), 1u, 4u);
    params.no_context = true;
    params.no_timestamps = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_nst = true;
    params.temperature_inc = 0.0f;
    params.max_tokens = 20;
    params.single_segment = true;
    // The utterance buffer holds under five seconds. Leave headroom for the encoder's padding.
    params.audio_ctx = 400;
    auto *context = recognizer->whisper;
    if (whisper_full(context, params, samples.data(), samples.size()) != 0) {
        return nullptr;
    }
    std::string transcript;
    float log_probability = 0;
    int token_count = 0;
    for (int segment = 0; segment < whisper_full_n_segments(context); segment++) {
        if (whisper_full_get_segment_no_speech_prob(context, segment) > 0.5f) {
            return nullptr;
        }
        transcript += whisper_full_get_segment_text(context, segment);
        for (int token = 0; token < whisper_full_n_tokens(context, segment); token++) {
            auto data = whisper_full_get_token_data(context, segment, token);
            if (data.id < whisper_token_eot(context)) {
                log_probability += data.plog;
                token_count++;
            }
        }
    }
    if (token_count == 0 || token_count >= params.max_tokens
            || log_probability / token_count < std::log(0.40f)) {
        return nullptr;
    }
    auto result = env->NewByteArray(transcript.size());
    if (result != nullptr) {
        env->SetByteArrayRegion(result, 0, transcript.size(),
                                reinterpret_cast<const jbyte *>(transcript.data()));
    }
    return result;
}

extern "C" JNIEXPORT jshortArray JNICALL
Java_com_yiselieren_flexiclist_OfflineSpeech_synthesizeEnglish(JNIEnv *env, jclass, jstring text) {
    static auto *voice = [] {
        flite_init();
        return register_cmu_us_slt(nullptr);
    }();
    std::unique_ptr<cst_wave, decltype(&delete_wave)> wave(
            flite_text_to_wave(javaString(env, text).c_str(), voice), delete_wave);
    if (!wave || wave->num_samples <= 0) {
        return nullptr;
    }
    auto result = env->NewShortArray(wave->num_samples);
    if (result != nullptr) {
        env->SetShortArrayRegion(result, 0, wave->num_samples, wave->samples);
    }
    return result;
}
