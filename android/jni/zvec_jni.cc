/**
 * Zvec Android JNI 绑定
 *
 * 提供 Zvec 向量数据库的 Java/Kotlin 接口
 *
 * Copyright 2025-present the zvec project
 * Licensed under the Apache License, Version 2.0
 */

#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <memory>
#include <cstring>

#include <zvec/db/collection.h>
#include <zvec/db/doc.h>
#include <zvec/db/options.h>
#include <zvec/db/schema.h>
#include <zvec/db/status.h>

#include <zvec/db/index_params.h>

#define LOG_TAG "ZvecJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

// ============================================================
// 辅助函数
// ============================================================

static std::string jstring_to_string(JNIEnv* env, jstring jstr) {
    if (jstr == nullptr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

static std::vector<float> jfloatArray_to_vector(JNIEnv* env, jfloatArray jarray) {
    if (jarray == nullptr) return {};
    jsize len = env->GetArrayLength(jarray);
    std::vector<float> result(len);
    env->GetFloatArrayRegion(jarray, 0, len, result.data());
    return result;
}

static void throwException(JNIEnv* env, const char* className, const char* message) {
    jclass exClass = env->FindClass(className);
    if (exClass != nullptr) {
        env->ThrowNew(exClass, message);
    }
}

static void throwZvecException(JNIEnv* env, const char* message) {
    throwException(env, "org/zvec/ZvecException", message);
}

// ============================================================
// Collection 持有者：shared_ptr 存在这里，防止被释放
// ============================================================
struct CollectionHolder {
    zvec::Collection::Ptr ptr;
    std::string vectorFieldName;
};

// ============================================================
// Collection JNI 方法
// ============================================================

extern "C" {

/**
 * 创建并打开一个 Collection
 */
JNIEXPORT jlong JNICALL
Java_org_zvec_Collection_nativeCreateAndOpen(
    JNIEnv* env,
    jclass clazz,
    jstring path,
    jstring name,
    jstring vectorName,
    jint dimension) {

    std::string pathStr = jstring_to_string(env, path);
    std::string nameStr = jstring_to_string(env, name);
    std::string vectorNameStr = jstring_to_string(env, vectorName);

    LOGI("Creating collection at: %s, name: %s, dim: %d",
         pathStr.c_str(), nameStr.c_str(), dimension);

    try {
        // 创建 schema
        zvec::CollectionSchema schema(nameStr);

        // 添加向量字段: 使用 FieldSchema(name, type, dimension, nullable, index_params)
        // 绑定 HNSW 索引参数 (InnerProduct 距离, M=16, ef_construction=200)
        auto hnswParams = std::make_shared<zvec::HnswIndexParams>(
            zvec::MetricType::IP,  // 内积距离 (余弦相似度需先归一化)
            16,                    // M: 每层邻居数, 移动端推荐 8~16
            200                    // ef_construction: 建图精度
        );
        auto vectorField = std::make_shared<zvec::FieldSchema>(
            vectorNameStr,
            zvec::DataType::VECTOR_FP32,
            static_cast<uint32_t>(dimension),
            false,       // not nullable
            hnswParams   // 附加 HNSW 索引参数
        );
        schema.add_field(vectorField);

        // 创建并打开 collection
        zvec::CollectionOptions options;
        auto result = zvec::Collection::CreateAndOpen(pathStr, schema, options);

        if (!result.has_value()) {
            auto& err = result.error();
            LOGE("Failed to create collection: %s", err.message().c_str());
            throwZvecException(env, err.message().c_str());
            return 0;
        }

        // 用 CollectionHolder 持有 shared_ptr
        auto* holder = new CollectionHolder();
        holder->ptr = std::move(result.value());
        holder->vectorFieldName = vectorNameStr;

        LOGI("Collection created successfully, handle: %p", holder);
        return reinterpret_cast<jlong>(holder);

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return 0;
    }
}

/**
 * 打开一个已存在的 Collection
 */
JNIEXPORT jlong JNICALL
Java_org_zvec_Collection_nativeOpen(
    JNIEnv* env,
    jclass clazz,
    jstring path) {

    std::string pathStr = jstring_to_string(env, path);

    LOGI("Opening collection at: %s", pathStr.c_str());

    try {
        zvec::CollectionOptions options;
        auto result = zvec::Collection::Open(pathStr, options);

        if (!result.has_value()) {
            auto& err = result.error();
            LOGE("Failed to open collection: %s", err.message().c_str());
            throwZvecException(env, err.message().c_str());
            return 0;
        }

        auto* holder = new CollectionHolder();
        holder->ptr = std::move(result.value());
        holder->vectorFieldName = "embedding";  // default

        LOGI("Collection opened successfully, handle: %p", holder);
        return reinterpret_cast<jlong>(holder);

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return 0;
    }
}

/**
 * 销毁 Collection
 */
JNIEXPORT void JNICALL
Java_org_zvec_Collection_nativeDestroy(
    JNIEnv* env,
    jclass clazz,
    jlong handle) {

    if (handle == 0) return;

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);
    LOGI("Destroying collection, handle: %p", holder);
    delete holder;
}

/**
 * 插入单个文档
 */
JNIEXPORT jboolean JNICALL
Java_org_zvec_Collection_nativeInsert(
    JNIEnv* env,
    jclass clazz,
    jlong handle,
    jstring docId,
    jstring vectorName,
    jfloatArray vector) {

    if (handle == 0) {
        throwZvecException(env, "Collection is closed");
        return JNI_FALSE;
    }

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);

    std::string docIdStr = jstring_to_string(env, docId);
    std::string vectorNameStr = jstring_to_string(env, vectorName);
    std::vector<float> vectorData = jfloatArray_to_vector(env, vector);

    LOGD("Inserting doc: %s, vector dim: %zu", docIdStr.c_str(), vectorData.size());

    try {
        zvec::Doc doc;
        doc.set_pk(docIdStr);
        // 使用泛型 set<T> 方法设置向量字段
        doc.set(vectorNameStr, std::move(vectorData));

        std::vector<zvec::Doc> docs = { std::move(doc) };
        auto result = holder->ptr->Insert(docs);

        if (!result.has_value()) {
            auto& err = result.error();
            LOGE("Insert failed: %s", err.message().c_str());
            throwZvecException(env, err.message().c_str());
            return JNI_FALSE;
        }

        // result.value() 是 WriteResults (vector<Status>)
        // 检查第一个结果
        const auto& writeResults = result.value();
        if (!writeResults.empty() && !writeResults[0].ok()) {
            LOGE("Insert doc failed: %s", writeResults[0].message().c_str());
            throwZvecException(env, writeResults[0].message().c_str());
            return JNI_FALSE;
        }

        return JNI_TRUE;

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return JNI_FALSE;
    }
}

/**
 * 向量相似性查询
 */
JNIEXPORT jobjectArray JNICALL
Java_org_zvec_Collection_nativeQuery(
    JNIEnv* env,
    jclass clazz,
    jlong handle,
    jstring vectorName,
    jfloatArray queryVector,
    jint topk) {

    if (handle == 0) {
        throwZvecException(env, "Collection is closed");
        return nullptr;
    }

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);

    std::string vectorNameStr = jstring_to_string(env, vectorName);
    std::vector<float> vectorData = jfloatArray_to_vector(env, queryVector);

    LOGD("Query vector dim: %zu, topk: %d", vectorData.size(), topk);

    try {
        // VectorQuery 使用公共成员直接赋值
        zvec::VectorQuery query;
        query.topk_ = topk;
        query.field_name_ = vectorNameStr;
        // query_vector_ 是 string 类型，存储原始字节
        query.query_vector_.assign(
            reinterpret_cast<const char*>(vectorData.data()),
            vectorData.size() * sizeof(float));

        auto result = holder->ptr->Query(query);

        if (!result.has_value()) {
            auto& err = result.error();
            LOGE("Query failed: %s", err.message().c_str());
            throwZvecException(env, err.message().c_str());
            return nullptr;
        }

        const auto& docs = result.value();  // DocPtrList = vector<Doc::Ptr>
        LOGD("Query returned %zu results", docs.size());

        // 创建结果数组
        jclass stringClass = env->FindClass("java/lang/String");
        jobjectArray resultArray = env->NewObjectArray(docs.size(), stringClass, nullptr);

        for (size_t i = 0; i < docs.size(); i++) {
            // 返回 "pk:score" 格式
            std::string resultStr = docs[i]->pk() + ":" +
                                    std::to_string(docs[i]->score());
            jstring jresult = env->NewStringUTF(resultStr.c_str());
            env->SetObjectArrayElement(resultArray, i, jresult);
            env->DeleteLocalRef(jresult);
        }

        return resultArray;

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return nullptr;
    }
}

/**
 * 优化 Collection (构建索引)
 */
JNIEXPORT jboolean JNICALL
Java_org_zvec_Collection_nativeOptimize(
    JNIEnv* env,
    jclass clazz,
    jlong handle) {

    if (handle == 0) {
        throwZvecException(env, "Collection is closed");
        return JNI_FALSE;
    }

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);

    LOGI("Optimizing collection...");

    try {
        zvec::OptimizeOptions options;
        auto status = holder->ptr->Optimize(options);

        if (!status.ok()) {
            LOGE("Optimize failed: %s", status.message().c_str());
            throwZvecException(env, status.message().c_str());
            return JNI_FALSE;
        }

        LOGI("Optimize completed successfully");
        return JNI_TRUE;

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return JNI_FALSE;
    }
}

/**
 * 刷新 Collection 到磁盘
 */
JNIEXPORT jboolean JNICALL
Java_org_zvec_Collection_nativeFlush(
    JNIEnv* env,
    jclass clazz,
    jlong handle) {

    if (handle == 0) {
        throwZvecException(env, "Collection is closed");
        return JNI_FALSE;
    }

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);

    try {
        auto status = holder->ptr->Flush();

        if (!status.ok()) {
            LOGE("Flush failed: %s", status.message().c_str());
            throwZvecException(env, status.message().c_str());
            return JNI_FALSE;
        }

        return JNI_TRUE;

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return JNI_FALSE;
    }
}

/**
 * 删除文档
 */
JNIEXPORT jboolean JNICALL
Java_org_zvec_Collection_nativeDelete(
    JNIEnv* env,
    jclass clazz,
    jlong handle,
    jstring docId) {

    if (handle == 0) {
        throwZvecException(env, "Collection is closed");
        return JNI_FALSE;
    }

    auto* holder = reinterpret_cast<CollectionHolder*>(handle);
    std::string docIdStr = jstring_to_string(env, docId);

    try {
        std::vector<std::string> pks = { docIdStr };
        auto result = holder->ptr->Delete(pks);

        if (!result.has_value()) {
            auto& err = result.error();
            LOGE("Delete failed: %s", err.message().c_str());
            throwZvecException(env, err.message().c_str());
            return JNI_FALSE;
        }

        return JNI_TRUE;

    } catch (const std::exception& e) {
        LOGE("Exception: %s", e.what());
        throwZvecException(env, e.what());
        return JNI_FALSE;
    }
}

} // extern "C"
