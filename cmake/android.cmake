# Android 交叉编译配置
# 
# 用法:
#   cmake -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK/build/cmake/android.toolchain.cmake \
#         -DANDROID_ABI=arm64-v8a \
#         -DANDROID_PLATFORM=android-21 \
#         -C cmake/android.cmake \
#         ..
#
# 支持的 ABI:
#   - arm64-v8a (推荐, 64位 ARM)
#   - armeabi-v7a (32位 ARM)

message(STATUS "Loading Android build configuration...")

# ============================================================
# 基础配置
# ============================================================

# 禁用不需要的组件
set(BUILD_PYTHON_BINDINGS OFF CACHE BOOL "Disable Python bindings for Android" FORCE)
set(BUILD_TOOLS OFF CACHE BOOL "Disable tools for Android" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "Disable testing for Android" FORCE)

# 静态链接
set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build static libraries" FORCE)

# ============================================================
# RocksDB Android 配置
# ============================================================

set(WITH_GFLAGS OFF CACHE BOOL "Disable gflags for RocksDB" FORCE)
set(WITH_SNAPPY OFF CACHE BOOL "Disable snappy compression" FORCE)
set(WITH_ZLIB OFF CACHE BOOL "Disable zlib compression" FORCE) 
set(WITH_BZ2 OFF CACHE BOOL "Disable bz2 compression" FORCE)
set(WITH_LZ4 ON CACHE BOOL "Enable lz4 compression" FORCE)
set(WITH_ZSTD OFF CACHE BOOL "Disable zstd compression" FORCE)
set(WITH_TBB OFF CACHE BOOL "Disable TBB" FORCE)
set(WITH_NUMA OFF CACHE BOOL "Disable NUMA" FORCE)
set(WITH_LIBURING OFF CACHE BOOL "Disable io_uring" FORCE)
set(WITH_JEMALLOC OFF CACHE BOOL "Disable jemalloc" FORCE)
set(WITH_TCMALLOC OFF CACHE BOOL "Disable tcmalloc" FORCE)
set(ROCKSDB_BUILD_SHARED OFF CACHE BOOL "Build RocksDB as static library" FORCE)
set(PORTABLE ON CACHE BOOL "Build portable binary" FORCE)
set(FAIL_ON_WARNINGS OFF CACHE BOOL "Don't fail on warnings" FORCE)

# ============================================================
# Apache Arrow 精简配置
# ============================================================

set(ARROW_BUILD_SHARED OFF CACHE BOOL "Build Arrow as static library" FORCE)
set(ARROW_BUILD_STATIC ON CACHE BOOL "Build Arrow static library" FORCE)
set(ARROW_COMPUTE ON CACHE BOOL "Build Arrow compute module" FORCE)
set(ARROW_DATASET ON CACHE BOOL "Build Arrow dataset module" FORCE)
set(ARROW_ACERO ON CACHE BOOL "Build Arrow Acero" FORCE)
set(ARROW_PARQUET ON CACHE BOOL "Build Parquet support" FORCE)

# 禁用不需要的 Arrow 组件
set(ARROW_FLIGHT OFF CACHE BOOL "Disable Arrow Flight" FORCE)
set(ARROW_GANDIVA OFF CACHE BOOL "Disable Arrow Gandiva" FORCE)
set(ARROW_JEMALLOC OFF CACHE BOOL "Disable jemalloc for Arrow" FORCE)
set(ARROW_MIMALLOC OFF CACHE BOOL "Disable mimalloc for Arrow" FORCE)
set(ARROW_S3 OFF CACHE BOOL "Disable S3 support" FORCE)
set(ARROW_GCS OFF CACHE BOOL "Disable GCS support" FORCE)
set(ARROW_AZURE OFF CACHE BOOL "Disable Azure support" FORCE)
set(ARROW_HDFS OFF CACHE BOOL "Disable HDFS support" FORCE)
set(ARROW_ORC OFF CACHE BOOL "Disable ORC support" FORCE)
set(ARROW_WITH_RE2 OFF CACHE BOOL "Disable RE2" FORCE)
set(ARROW_WITH_UTF8PROC OFF CACHE BOOL "Disable utf8proc" FORCE)
set(ARROW_WITH_BROTLI OFF CACHE BOOL "Disable Brotli" FORCE)
set(ARROW_WITH_BZ2 OFF CACHE BOOL "Disable BZ2 for Arrow" FORCE)
set(ARROW_WITH_SNAPPY OFF CACHE BOOL "Disable Snappy for Arrow" FORCE)
set(ARROW_WITH_ZLIB OFF CACHE BOOL "Disable zlib for Arrow" FORCE)
set(ARROW_WITH_ZSTD OFF CACHE BOOL "Disable zstd for Arrow" FORCE)
set(ARROW_WITH_LZ4 ON CACHE BOOL "Enable LZ4 for Arrow" FORCE)
set(ARROW_BUILD_TESTS OFF CACHE BOOL "Disable Arrow tests" FORCE)
set(ARROW_BUILD_BENCHMARKS OFF CACHE BOOL "Disable Arrow benchmarks" FORCE)
set(ARROW_BUILD_UTILITIES OFF CACHE BOOL "Disable Arrow utilities" FORCE)
set(ARROW_BUILD_EXAMPLES OFF CACHE BOOL "Disable Arrow examples" FORCE)
set(ARROW_BUILD_INTEGRATION OFF CACHE BOOL "Disable Arrow integration" FORCE)
set(ARROW_ENABLE_TIMING_TESTS OFF CACHE BOOL "Disable timing tests" FORCE)
set(ARROW_DEPENDENCY_SOURCE BUNDLED CACHE STRING "Build dependencies from source" FORCE)

# ============================================================
# glog 配置
# ============================================================

set(WITH_GFLAGS OFF CACHE BOOL "Disable gflags for glog" FORCE)
set(WITH_THREADS ON CACHE BOOL "Enable threading for glog" FORCE)
set(WITH_UNWIND OFF CACHE BOOL "Disable libunwind" FORCE)
set(WITH_SYMBOLIZE OFF CACHE BOOL "Disable symbolize" FORCE)

# Android 上不能使用 backtrace (需要 API 33+)
set(HAVE_EXECINFO_H OFF CACHE BOOL "No execinfo.h on Android" FORCE)
set(HAVE_STACKTRACE OFF CACHE BOOL "No stacktrace on Android" FORCE)
add_definitions(-DGLOG_NO_SYMBOLIZE_DETECTION)

# ============================================================
# gflags 配置
# ============================================================

set(GFLAGS_BUILD_STATIC_LIBS ON CACHE BOOL "Build static gflags" FORCE)
set(GFLAGS_BUILD_SHARED_LIBS OFF CACHE BOOL "Disable shared gflags" FORCE)
set(GFLAGS_BUILD_TESTING OFF CACHE BOOL "Disable gflags tests" FORCE)

# ============================================================
# Protobuf 配置
# ============================================================

set(protobuf_BUILD_TESTS OFF CACHE BOOL "Disable protobuf tests" FORCE)
set(protobuf_BUILD_SHARED_LIBS OFF CACHE BOOL "Build static protobuf" FORCE)
set(protobuf_BUILD_PROTOC_BINARIES OFF CACHE BOOL "Disable protoc" FORCE)
set(protobuf_WITH_ZLIB OFF CACHE BOOL "Disable zlib for protobuf" FORCE)

# ============================================================
# ANTLR4 配置
# ============================================================

set(ANTLR4_INSTALL OFF CACHE BOOL "Disable ANTLR4 install" FORCE)
set(WITH_DEMO OFF CACHE BOOL "Disable ANTLR4 demo" FORCE)
set(WITH_LIBCXX OFF CACHE BOOL "Disable libc++ for ANTLR4" FORCE)

# ============================================================
# LZ4 配置
# ============================================================

set(LZ4_BUILD_CLI OFF CACHE BOOL "Disable LZ4 CLI" FORCE)
set(LZ4_BUILD_LEGACY_LZ4C OFF CACHE BOOL "Disable legacy lz4c" FORCE)

# ============================================================
# yaml-cpp 配置
# ============================================================

set(YAML_BUILD_SHARED_LIBS OFF CACHE BOOL "Build static yaml-cpp" FORCE)
set(YAML_CPP_BUILD_TESTS OFF CACHE BOOL "Disable yaml-cpp tests" FORCE)
set(YAML_CPP_BUILD_TOOLS OFF CACHE BOOL "Disable yaml-cpp tools" FORCE)
set(YAML_CPP_BUILD_CONTRIB OFF CACHE BOOL "Disable yaml-cpp contrib" FORCE)

# ============================================================
# GoogleTest 配置 (如果需要测试的话)
# ============================================================

set(gtest_force_shared_crt OFF CACHE BOOL "" FORCE)
set(BUILD_GMOCK OFF CACHE BOOL "" FORCE)
set(INSTALL_GTEST OFF CACHE BOOL "" FORCE)

message(STATUS "Android build configuration loaded successfully")
