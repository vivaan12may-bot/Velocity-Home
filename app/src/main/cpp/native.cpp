#include <jni.h>
#include <android/log.h>
#include "llama.h"

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

#define JARVIS_TAG "JARVIS_NATIVE"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, JARVIS_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, JARVIS_TAG, __VA_ARGS__)

using Clock = std::chrono::steady_clock;

static double elapsed_ms(Clock::time_point start) {
    return std::chrono::duration<double, std::milli>(
        Clock::now() - start
    ).count();
}

static std::mutex g_mutex;
static bool g_backend_initialized = false;
static llama_model* g_model = nullptr;
static llama_context* g_context = nullptr;
static std::string g_status = "Native engine ready";

static void unload_locked() {
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }

    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

static std::string from_jstring(JNIEnv* env, jstring value) {
    if (!value) return "";

    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return "";

    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

static std::string token_piece(
    const llama_vocab* vocab,
    llama_token token
) {
    std::vector<char> buffer(256);

    int32_t count = llama_token_to_piece(
        vocab, token, buffer.data(),
        static_cast<int32_t>(buffer.size()), 0, false
    );

    if (count < 0) {
        buffer.resize(static_cast<size_t>(-count) + 16);

        count = llama_token_to_piece(
            vocab, token, buffer.data(),
            static_cast<int32_t>(buffer.size()), 0, false
        );
    }

    if (count <= 0) return "";

    return std::string(buffer.data(), static_cast<size_t>(count));
}

static bool process_chunk(
    llama_context* context,
    const std::vector<llama_token>& tokens,
    int32_t start,
    int32_t count,
    int32_t position,
    bool request_logits
) {
    llama_batch_ext* batch = llama_batch_ext_init(context);
    if (!batch) return false;

    bool valid = true;

    for (int32_t i = 0; i < count; ++i) {
        const int32_t batch_index = llama_batch_ext_add_token(
            batch, 0, tokens[start + i]
        );

        if (batch_index < 0) {
            valid = false;
            break;
        }

        const llama_pos token_position =
            static_cast<llama_pos>(position + i);

        if (!llama_batch_ext_set_pos(
                batch, batch_index, &token_position
        )) {
            valid = false;
            break;
        }

        const bool output_logits =
            request_logits && (i == count - 1);

        if (!llama_batch_ext_set_output_logits(
                batch, batch_index, output_logits
        )) {
            valid = false;
            break;
        }
    }

    if (valid) {
        const int result = llama_process(
            context, LLAMA_PROCESS_TYPE_DECODE, batch
        );
        valid = result >= 0;
    }

    llama_batch_ext_free(batch);
    return valid;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_jarvis_brain_NativeBrain_nativeStatus(
    JNIEnv* env, jobject
) {
    std::lock_guard<std::mutex> lock(g_mutex);

    std::string result = g_status;
    result += (g_model && g_context)
        ? "\nMODEL: LOADED"
        : "\nMODEL: NOT LOADED";

    return env->NewStringUTF(result.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_jarvis_brain_NativeBrain_nativeLoadModel(
    JNIEnv* env,
    jobject,
    jstring model_path,
    jint context_size,
    jint threads
) {
    std::lock_guard<std::mutex> lock(g_mutex);

    const Clock::time_point total_start = Clock::now();

    const std::string path = from_jstring(env, model_path);

    if (path.empty()) {
        g_status = "ERROR: Empty model path";
        return env->NewStringUTF(g_status.c_str());
    }

    unload_locked();

    if (!g_backend_initialized) {
        const Clock::time_point backend_start = Clock::now();

        LOGI("BACKEND_INIT_START");

        llama_backend_init();
        g_backend_initialized = true;

        LOGI(
            "BACKEND_INIT_DONE_MS=%.2f",
            elapsed_ms(backend_start)
        );
    }

    llama_model_params model_params =
        llama_model_default_params();

    model_params.n_gpu_layers = 0;

    LOGI("MODEL_LOAD_START");
    LOGI("MODEL_PATH=%s", path.c_str());

    const Clock::time_point model_start = Clock::now();

    g_model = llama_model_load_from_file(
        path.c_str(), model_params
    );

    LOGI(
        "MODEL_LOAD_DONE_MS=%.2f",
        elapsed_ms(model_start)
    );

    if (!g_model) {
        g_status = "ERROR: GGUF model loading failed";
        LOGE("%s", g_status.c_str());
        return env->NewStringUTF(g_status.c_str());
    }

    llama_context_params context_params =
        llama_context_default_params();

    const int safe_context = std::max(
        256, static_cast<int>(context_size)
    );

    const int safe_threads = std::max(
        1, static_cast<int>(threads)
    );

    context_params.n_ctx = static_cast<uint32_t>(safe_context);
    context_params.n_batch = 512;
    context_params.n_ubatch = 512;
    context_params.n_threads = safe_threads;
    context_params.n_threads_batch = safe_threads;

    LOGI("CONTEXT_INIT_START");
    LOGI("CONTEXT_SIZE=%d", safe_context);
    LOGI("THREADS=%d", safe_threads);
    LOGI("BATCH_SIZE=512");

    const Clock::time_point context_start = Clock::now();

    g_context = llama_init_from_model(
        g_model, context_params
    );

    LOGI(
        "CONTEXT_INIT_DONE_MS=%.2f",
        elapsed_ms(context_start)
    );

    if (!g_context) {
        unload_locked();
        g_status = "ERROR: Context initialization failed";
        LOGE("%s", g_status.c_str());
        return env->NewStringUTF(g_status.c_str());
    }

    g_status = "JARVIS MODEL LOADED";

    LOGI("MODEL_READY");
    LOGI("MODEL_TOTAL_LOAD_MS=%.2f", elapsed_ms(total_start));

    return env->NewStringUTF(g_status.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_jarvis_brain_NativeBrain_nativeGenerate(
    JNIEnv* env,
    jobject,
    jstring prompt_string,
    jint max_tokens,
    jfloat temperature,
    jfloat top_p
) {
    std::lock_guard<std::mutex> lock(g_mutex);

    const Clock::time_point generation_total_start = Clock::now();

    if (!g_model || !g_context) {
        LOGE("GENERATE_ERROR: Model is not loaded");
        return env->NewStringUTF("ERROR: Model is not loaded");
    }

    const std::string prompt = from_jstring(env, prompt_string);

    if (prompt.empty()) {
        LOGE("GENERATE_ERROR: Empty prompt");
        return env->NewStringUTF("ERROR: Empty prompt");
    }

    LOGI("GENERATION_REQUEST_START");
    LOGI("PROMPT_CHARS=%zu", prompt.size());
    LOGI("MAX_TOKENS=%d", static_cast<int>(max_tokens));
    LOGI("TEMPERATURE=%.3f", static_cast<float>(temperature));
    LOGI("TOP_P=%.3f", static_cast<float>(top_p));

    llama_memory_clear(llama_get_memory(g_context), true);

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    if (!vocab) {
        LOGE("GENERATE_ERROR: Vocabulary unavailable");
        return env->NewStringUTF("ERROR: Vocabulary unavailable");
    }

    const int32_t context_capacity =
        static_cast<int32_t>(llama_n_ctx(g_context));

    std::vector<llama_token> tokens(
        std::max(512, static_cast<int32_t>(prompt.size() * 2))
    );

    LOGI("TOKENIZATION_START");

    const Clock::time_point tokenization_start = Clock::now();

    int32_t token_count = llama_tokenize(
        vocab,
        prompt.c_str(),
        static_cast<int32_t>(prompt.size()),
        tokens.data(),
        static_cast<int32_t>(tokens.size()),
        true,
        true
    );

    if (token_count < 0) {
        tokens.resize(static_cast<size_t>(-token_count) + 16);

        token_count = llama_tokenize(
            vocab,
            prompt.c_str(),
            static_cast<int32_t>(prompt.size()),
            tokens.data(),
            static_cast<int32_t>(tokens.size()),
            true,
            false
        );
    }

    LOGI(
        "TOKENIZATION_DONE_MS=%.2f",
        elapsed_ms(tokenization_start)
    );

    if (token_count <= 0) {
        LOGE("GENERATE_ERROR: Tokenization failed");
        return env->NewStringUTF("ERROR: Tokenization failed");
    }

    tokens.resize(static_cast<size_t>(token_count));

    LOGI("PROMPT_TOKENS=%d", token_count);
    LOGI("CONTEXT_CAPACITY=%d", context_capacity);

    if (token_count >= context_capacity) {
        LOGE("GENERATE_ERROR: Prompt exceeds context capacity");
        return env->NewStringUTF("ERROR: Prompt exceeds context capacity");
    }

    int32_t processed = 0;
    const int32_t batch_limit = 512;

    LOGI("PROMPT_EVAL_START");

    const Clock::time_point prompt_eval_start = Clock::now();

    while (processed < token_count) {
        const int32_t chunk = std::min(
            batch_limit, token_count - processed
        );

        const bool final_chunk =
            (processed + chunk == token_count);

        if (!process_chunk(
                g_context,
                tokens,
                processed,
                chunk,
                processed,
                final_chunk
        )) {
            LOGE("GENERATE_ERROR: Prompt evaluation failed");
            return env->NewStringUTF("ERROR: Prompt evaluation failed");
        }

        processed += chunk;
    }

    LOGI(
        "PROMPT_EVAL_DONE_MS=%.2f",
        elapsed_ms(prompt_eval_start)
    );

    llama_sampler_chain_params sampler_params =
        llama_sampler_chain_default_params();

    llama_sampler* sampler =
        llama_sampler_chain_init(sampler_params);

    if (!sampler) {
        LOGE("GENERATE_ERROR: Sampler creation failed");
        return env->NewStringUTF("ERROR: Sampler creation failed");
    }

    llama_sampler_chain_add(
        sampler, llama_sampler_init_top_k(40)
    );

    llama_sampler_chain_add(
        sampler,
        llama_sampler_init_top_p(
            std::clamp(static_cast<float>(top_p), 0.05f, 1.0f),
            1
        )
    );

    llama_sampler_chain_add(
        sampler,
        llama_sampler_init_temp(
            std::clamp(static_cast<float>(temperature), 0.1f, 2.0f)
        )
    );

    llama_sampler_chain_add(
        sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED)
    );

    std::string output;

    const int32_t remaining = context_capacity - token_count;

    const int32_t generation_limit = std::clamp(
        static_cast<int32_t>(max_tokens), 1, remaining
    );

    int32_t position = token_count;
    int32_t generated_tokens = 0;

    LOGI("GENERATION_START");
    LOGI("GENERATION_LIMIT=%d", generation_limit);

    const Clock::time_point token_generation_start = Clock::now();

    for (int32_t step = 0; step < generation_limit; ++step) {
        const llama_token token = llama_sampler_sample(
            sampler, g_context, -1
        );

        llama_sampler_accept(sampler, token);

        if (llama_vocab_is_eog(vocab, token)) {
            LOGI("GENERATION_EOG_AT_STEP=%d", step);
            break;
        }

        output += token_piece(vocab, token);

        std::vector<llama_token> next = { token };

        if (!process_chunk(
                g_context, next, 0, 1, position, true
        )) {
            output += "\n[Inference stopped]";
            LOGE("GENERATE_ERROR: Token processing failed at step=%d", step);
            break;
        }

        ++position;
        ++generated_tokens;

        if (generated_tokens % 8 == 0) {
            LOGI(
                "GENERATION_PROGRESS tokens=%d elapsed_ms=%.2f",
                generated_tokens,
                elapsed_ms(token_generation_start)
            );
        }
    }

    const double generation_ms = elapsed_ms(token_generation_start);

    llama_sampler_free(sampler);

    LOGI("GENERATED_TOKENS=%d", generated_tokens);
    LOGI("GENERATION_DONE_MS=%.2f", generation_ms);
    LOGI("GENERATION_TOTAL_MS=%.2f", elapsed_ms(generation_total_start));

    return env->NewStringUTF(output.c_str());
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_jarvis_brain_NativeBrain_nativeUnloadModel(
    JNIEnv* env,
    jobject
) {
    std::lock_guard<std::mutex> lock(g_mutex);

    unload_locked();
    g_status = "MODEL UNLOADED";

    LOGI("MODEL_UNLOADED");

    return env->NewStringUTF(g_status.c_str());
}
