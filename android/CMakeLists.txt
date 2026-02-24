# Zvec Android JNI CMakeLists.txt
#
# 将所有 Zvec 静态库打包成单一的 libzvec_android.so
# 用法:
#   cd android && mkdir build && cd build
#   cmake -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
#         -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-21 \
#         -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release ..
#   cmake --build . -j$(nproc)
#

cmake_minimum_required(VERSION 3.13)
project(zvec_android_jni)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ============================================================
# 路径配置
# ============================================================

# Android 日志库
find_library(ANDROID_LOG_LIB log)

# Zvec 构建产物路径 (自动匹配 build-android-arm64-v8a 目录)
set(ZVEC_BUILD_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../build-android-${ANDROID_ABI}"
    CACHE PATH "Path to Zvec build directory")
set(ZVEC_LIB_DIR "${ZVEC_BUILD_DIR}/lib")
set(ZVEC_EXTERNAL_LIB_DIR "${ZVEC_BUILD_DIR}/external/usr/local/lib")
set(ZVEC_EXTERNAL_INC_DIR "${ZVEC_BUILD_DIR}/external/usr/local/include")

# 检查构建产物是否存在
if(NOT EXISTS "${ZVEC_LIB_DIR}/libzvec_db.a")
    message(FATAL_ERROR
        "Zvec 静态库未找到: ${ZVEC_LIB_DIR}/libzvec_db.a\n"
        "请先编译 Zvec:\n"
        "  cd ${CMAKE_CURRENT_SOURCE_DIR}/.. && mkdir -p build-android-${ANDROID_ABI} && cd build-android-${ANDROID_ABI}\n"
        "  cmake -G Ninja -DCMAKE_TOOLCHAIN_FILE=\$NDK/build/cmake/android.toolchain.cmake \\\n"
        "        -DANDROID_ABI=${ANDROID_ABI} -DANDROID_PLATFORM=android-21 \\\n"
        "        -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release ..\n"
        "  ninja -j\$(nproc)")
endif()

# ============================================================
# 包含目录
# ============================================================

set(ZVEC_SRC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../src")

include_directories(
    ${ZVEC_SRC_DIR}/include
    ${ZVEC_SRC_DIR}
    ${ZVEC_EXTERNAL_INC_DIR}
)

# ============================================================
# JNI 共享库
# ============================================================

add_library(zvec_android SHARED jni/zvec_jni.cc)

# ============================================================
# 链接所有静态库成单一 .so
# ============================================================

# 链接顺序很重要! 高层模块在前，底层依赖在后
# 注: zvec_db 是全量库，已包含 zvec_index/sqlengine/common/core/proto
target_link_libraries(zvec_android

    # === Zvec 全量库 + 基础层 ===
    -Wl,--whole-archive,--allow-multiple-definition
    ${ZVEC_LIB_DIR}/libzvec_db.a
    -Wl,--no-whole-archive

    ${ZVEC_LIB_DIR}/libzvec_ailego.a

    # === 核心算法库 (插件, 需 whole-archive 保留自注册) ===
    -Wl,--whole-archive
    ${ZVEC_LIB_DIR}/libcore_knn_hnsw.a
    ${ZVEC_LIB_DIR}/libcore_knn_flat.a
    ${ZVEC_LIB_DIR}/libcore_knn_ivf.a
    ${ZVEC_LIB_DIR}/libcore_knn_hnsw_sparse.a
    ${ZVEC_LIB_DIR}/libcore_knn_flat_sparse.a
    ${ZVEC_LIB_DIR}/libcore_knn_cluster.a
    ${ZVEC_LIB_DIR}/libcore_metric.a
    ${ZVEC_LIB_DIR}/libcore_quantizer.a
    ${ZVEC_LIB_DIR}/libcore_mix_reducer.a
    ${ZVEC_LIB_DIR}/libcore_utility.a
    ${ZVEC_LIB_DIR}/libcore_interface.a
    ${ZVEC_LIB_DIR}/libcore_framework.a
    -Wl,--no-whole-archive

    # === 第三方依赖 (静态链接, 依赖顺序) ===
    # Arrow 系列
    ${ZVEC_EXTERNAL_LIB_DIR}/libparquet.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libarrow_dataset.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libarrow_acero.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libarrow_compute.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libarrow.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libarrow_bundled_dependencies.a

    # 存储引擎
    ${ZVEC_EXTERNAL_LIB_DIR}/librocksdb.a

    # 其他依赖
    ${ZVEC_EXTERNAL_LIB_DIR}/libantlr4-runtime.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libprotobuf.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libglog.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libgflags_nothreads.a
    ${ZVEC_EXTERNAL_LIB_DIR}/libroaring.a
    ${ZVEC_EXTERNAL_LIB_DIR}/liblz4.a

    # === Android 系统库 ===
    ${ANDROID_LOG_LIB}
    z               # zlib (NDK 自带)
    atomic
    m
    dl
)

# ============================================================
# 优化设置
# ============================================================

# Release 时自动 strip 调试符号
set_target_properties(zvec_android PROPERTIES
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_CURRENT_SOURCE_DIR}/libs/${ANDROID_ABI}"
    # 链接时优化 (减少体积, 移除未使用符号)
    LINK_FLAGS "-Wl,--gc-sections -Wl,--exclude-libs,ALL"
)

# 编译优化
target_compile_options(zvec_android PRIVATE
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
)

# ============================================================
# 安装
# ============================================================

install(TARGETS zvec_android LIBRARY DESTINATION libs/${ANDROID_ABI})
