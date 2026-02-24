# Zvec Android 移植方案

## 一、项目概述

**Zvec** 是阿里巴巴开源的轻量级、高性能、进程内向量数据库，基于 Proxima 引擎构建。官网 (https://zvec.org) 声称该项目"Runs Anywhere"，包括边缘设备 (edge devices)，这表明其设计上具备移植到 Android 平台的可行性。

### 1.1 当前平台支持

| 平台 | 架构 | 状态 |
|------|------|------|
| Linux | x86_64 | ✅ 官方支持 |
| Linux | ARM64 | ✅ 官方支持 (源码编译) |
| macOS | ARM64 | ✅ 官方支持 |
| macOS | x86_64 | ✅ 官方支持 (源码编译) |
| **Android** | **ARM64/ARM32** | ❌ **需要移植** |

### 1.2 移植目标

- **目标平台**: Android ARM64 (arm64-v8a), ARM32 (armeabi-v7a)
- **最低 API Level**: Android 21 (Lollipop, 5.0)
- **产出形式**: 静态库 (.a) 或动态库 (.so) + JNI 绑定

---

## 二、依赖分析

### 2.1 Zvec 核心依赖

Zvec 项目依赖以下第三方库，需要分别评估其 Android 支持情况：

| 依赖库 | 版本 | Android 支持 | 备注 |
|--------|------|-------------|------|
| **RocksDB** | 8.1.1 | ✅ 原生支持 | CMakeLists.txt 中包含 `OS_ANDROID` 定义 |
| **glog** | 0.5.0 | ✅ 原生支持 | CMakeLists.txt 第604行: `if (ANDROID)` |
| **gflags** | 2.2.2 | ✅ 支持 | 纯 C++ 库，CMake 交叉编译 |
| **Protobuf** | 3.21.12 | ✅ 支持 | 官方支持 Android |
| **LZ4** | 1.9.4 | ✅ 支持 | 纯 C 库，易于交叉编译 |
| **Apache Arrow** | 21.0.0 | ⚠️ 需配置 | 需要禁用部分组件 |
| **ANTLR4 Runtime** | - | ✅ 支持 | C++ Runtime 支持 |
| **CRoaring** | 2.0.4 | ✅ 支持 | 纯 C 库 |
| **yaml-cpp** | 0.6.3 | ✅ 支持 | 纯 C++ 库 |
| **sparsehash** | 2.0.4 | ✅ 支持 | Header-only |
| **magic_enum** | 0.9.7 | ✅ 支持 | Header-only |

### 2.2 依赖风险评估

#### 高风险依赖
- **Apache Arrow**: 体积大、依赖复杂，需精简组件

#### 中风险依赖
- **RocksDB**: 需要配置 Android 专用编译选项

#### 低风险依赖
- 其他纯 C/C++ 库，交叉编译即可

---

## 三、移植方案

### 3.1 方案概述

```
┌─────────────────────────────────────────────────────────────┐
│                    Android Application                       │
│                         (Java/Kotlin)                        │
├─────────────────────────────────────────────────────────────┤
│                        JNI Bridge                            │
│                    (zvec_android_jni.so)                     │
├─────────────────────────────────────────────────────────────┤
│                     Zvec Native Library                      │
│   ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────────────┐   │
│   │zvec_db  │ │zvec_core│ │zvec_    │ │ Third-party     │   │
│   │         │ │         │ │ailego   │ │ Dependencies    │   │
│   └─────────┘ └─────────┘ └─────────┘ └─────────────────┘   │
└─────────────────────────────────────────────────────────────┘
                              ↓
                    Android NDK Toolchain
                    (arm64-v8a / armeabi-v7a)
```

### 3.2 技术路线

#### Phase 1: 环境搭建
1. 安装 Android NDK (推荐 r25 或更高版本)
2. 配置 CMake 工具链文件
3. 设置交叉编译环境变量

#### Phase 2: 依赖库编译
1. 编译 Header-only 库 (无需编译)
2. 编译基础依赖 (LZ4, gflags, yaml-cpp)
3. 编译核心依赖 (Protobuf, glog, RocksDB)
4. 编译 Apache Arrow (精简配置)
5. 编译 ANTLR4 Runtime, CRoaring

#### Phase 3: Zvec 核心编译
1. 编译 zvec_ailego
2. 编译 zvec_core
3. 编译 zvec_db

#### Phase 4: JNI 绑定
1. 设计 Java API
2. 实现 JNI 桥接层
3. 打包 AAR

---

## 四、实施步骤

### 4.1 环境准备

```bash
# 设置 Android NDK 路径
export ANDROID_NDK_HOME=/path/to/android-ndk-r25c
export ANDROID_PLATFORM=android-21

# 设置目标架构
export ANDROID_ABI=arm64-v8a  # 或 armeabi-v7a

# CMake 工具链文件
export CMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake
```

### 4.2 创建 Android 交叉编译配置

创建文件 `cmake/android.cmake`:

```cmake
# Android 交叉编译配置
# 用法: cmake -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
#             -DANDROID_ABI=arm64-v8a \
#             -DANDROID_PLATFORM=android-21 \
#             -C cmake/android.cmake ..

# 禁用不需要的组件
set(BUILD_PYTHON_BINDINGS OFF CACHE BOOL "" FORCE)
set(BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)

# RocksDB Android 配置
set(WITH_GFLAGS OFF CACHE BOOL "" FORCE)
set(WITH_SNAPPY OFF CACHE BOOL "" FORCE)
set(WITH_ZLIB OFF CACHE BOOL "" FORCE)
set(WITH_BZ2 OFF CACHE BOOL "" FORCE)
set(WITH_ZSTD OFF CACHE BOOL "" FORCE)
set(WITH_TBB OFF CACHE BOOL "" FORCE)
set(WITH_NUMA OFF CACHE BOOL "" FORCE)
set(WITH_LIBURING OFF CACHE BOOL "" FORCE)
set(ROCKSDB_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(PORTABLE ON CACHE BOOL "" FORCE)
set(FAIL_ON_WARNINGS OFF CACHE BOOL "" FORCE)

# Arrow 精简配置
set(ARROW_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(ARROW_BUILD_STATIC ON CACHE BOOL "" FORCE)
set(ARROW_COMPUTE ON CACHE BOOL "" FORCE)
set(ARROW_DATASET ON CACHE BOOL "" FORCE)
set(ARROW_ACERO ON CACHE BOOL "" FORCE)
set(PARQUET_BUILD_EXECUTABLES OFF CACHE BOOL "" FORCE)
set(ARROW_FLIGHT OFF CACHE BOOL "" FORCE)
set(ARROW_GANDIVA OFF CACHE BOOL "" FORCE)
set(ARROW_JEMALLOC OFF CACHE BOOL "" FORCE)
set(ARROW_MIMALLOC OFF CACHE BOOL "" FORCE)
set(ARROW_S3 OFF CACHE BOOL "" FORCE)
set(ARROW_GCS OFF CACHE BOOL "" FORCE)
set(ARROW_AZURE OFF CACHE BOOL "" FORCE)
set(ARROW_HDFS OFF CACHE BOOL "" FORCE)
set(ARROW_ORC OFF CACHE BOOL "" FORCE)
set(ARROW_WITH_RE2 OFF CACHE BOOL "" FORCE)
set(ARROW_WITH_UTF8PROC OFF CACHE BOOL "" FORCE)
set(ARROW_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(ARROW_BUILD_BENCHMARKS OFF CACHE BOOL "" FORCE)
set(ARROW_BUILD_UTILITIES OFF CACHE BOOL "" FORCE)

# glog 配置
set(WITH_GFLAGS OFF CACHE BOOL "" FORCE)
set(WITH_THREADS ON CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

# Protobuf 配置
set(protobuf_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(protobuf_BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
```

### 4.3 编译脚本

创建 `scripts/build_android.sh`:

```bash
#!/bin/bash
set -e

# 配置
ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-"/path/to/ndk"}
ANDROID_ABI=${ANDROID_ABI:-"arm64-v8a"}
ANDROID_PLATFORM=${ANDROID_PLATFORM:-"android-21"}
BUILD_TYPE=${BUILD_TYPE:-"Release"}

# 项目路径
PROJECT_ROOT=$(cd "$(dirname "$0")/.." && pwd)
BUILD_DIR="${PROJECT_ROOT}/build-android-${ANDROID_ABI}"

echo "========================================"
echo "Building Zvec for Android"
echo "========================================"
echo "NDK: ${ANDROID_NDK_HOME}"
echo "ABI: ${ANDROID_ABI}"
echo "Platform: ${ANDROID_PLATFORM}"
echo "Build Type: ${BUILD_TYPE}"
echo "Build Dir: ${BUILD_DIR}"
echo "========================================"

# 创建构建目录
mkdir -p "${BUILD_DIR}"
cd "${BUILD_DIR}"

# 配置 CMake
cmake \
    -DCMAKE_TOOLCHAIN_FILE="${ANDROID_NDK_HOME}/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="${ANDROID_ABI}" \
    -DANDROID_PLATFORM="${ANDROID_PLATFORM}" \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE="${BUILD_TYPE}" \
    -DBUILD_PYTHON_BINDINGS=OFF \
    -DBUILD_TOOLS=OFF \
    -DBUILD_TESTING=OFF \
    -C "${PROJECT_ROOT}/cmake/android.cmake" \
    "${PROJECT_ROOT}"

# 编译
cmake --build . -j$(nproc)

echo "========================================"
echo "Build completed!"
echo "Libraries: ${BUILD_DIR}/lib"
echo "========================================"
```

### 4.4 修改主 CMakeLists.txt

需要对 `CMakeLists.txt` 添加 Android 支持：

```cmake
# 在项目开始处添加 Android 检测
if(ANDROID)
    message(STATUS "Building for Android: ${ANDROID_ABI}")
    
    # Android 特定设置
    set(CMAKE_POSITION_INDEPENDENT_CODE ON)
    
    # 禁用不兼容的链接选项
    set(CMAKE_EXE_LINKER_FLAGS "${CMAKE_EXE_LINKER_FLAGS} -Wl,--no-as-needed")
    set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,--no-as-needed")
    
    # Android 日志库
    find_library(ANDROID_LOG_LIB log)
endif()
```

### 4.5 处理 ailego 模块

修改 `src/ailego/CMakeLists.txt` 以支持 Android：

```cmake
if(ANDROID)
    # Android 不需要 librt
    set(LIB_RT "")
    # 添加 Android 日志库
    list(APPEND EXTRA_LIBS ${ANDROID_LOG_LIB})
endif()
```

---

## 五、JNI 绑定设计

### 5.1 Java API 设计

```java
package org.zvec;

public class Collection implements AutoCloseable {
    private long nativeHandle;
    
    // 创建并打开 Collection
    public static Collection createAndOpen(String path, CollectionSchema schema) {
        // JNI 调用
    }
    
    // 打开已有 Collection
    public static Collection open(String path) {
        // JNI 调用
    }
    
    // 插入文档
    public WriteResults insert(List<Doc> docs) {
        // JNI 调用
    }
    
    // 向量查询
    public List<Doc> query(VectorQuery query, int topk) {
        // JNI 调用
    }
    
    @Override
    public void close() {
        if (nativeHandle != 0) {
            nativeDestroy(nativeHandle);
            nativeHandle = 0;
        }
    }
    
    private static native long nativeCreateAndOpen(String path, ...);
    private static native void nativeDestroy(long handle);
    // ... 其他 native 方法
}
```

### 5.2 JNI 实现

创建 `android/jni/zvec_jni.cc`:

```cpp
#include <jni.h>
#include <zvec/db/collection.h>

extern "C" {

JNIEXPORT jlong JNICALL
Java_org_zvec_Collection_nativeCreateAndOpen(
    JNIEnv* env, 
    jclass clazz,
    jstring path,
    jobject schema) {
    
    const char* pathStr = env->GetStringUTFChars(path, nullptr);
    
    // 创建 Collection
    auto result = zvec::Collection::CreateAndOpen(
        pathStr, 
        // 转换 schema...
    );
    
    env->ReleaseStringUTFChars(path, pathStr);
    
    if (!result.ok()) {
        // 抛出 Java 异常
        return 0;
    }
    
    // 返回 native 指针
    return reinterpret_cast<jlong>(result.value().release());
}

// ... 其他 JNI 方法

}
```

---

## 六、潜在问题与解决方案

### 6.1 Apache Arrow 体积问题

**问题**: Arrow 库体积较大，可能导致 APK 过大

**解决方案**:
1. 精简 Arrow 组件，只编译必需模块
2. 使用 LTO (Link Time Optimization)
3. 使用 strip 去除调试符号
4. 考虑替换为更轻量的替代方案

### 6.2 C++ STL 兼容性

**问题**: NDK 提供多种 STL 实现

**解决方案**:
- 统一使用 `c++_static` (静态链接 libc++)
- 避免边界处传递 STL 对象

### 6.3 浮点运算精度

**问题**: ARM 和 x86 浮点运算可能有细微差异

**解决方案**:
- 使用 NEON SIMD 优化 ARM 向量运算
- 添加精度容差测试

### 6.4 内存限制

**问题**: Android 设备内存有限

**解决方案**:
- 实现内存使用监控
- 添加内存映射 (mmap) 支持
- 优化索引结构减少内存占用

---

## 七、验证测试

### 7.1 单元测试

```bash
# 在 Android 模拟器或设备上运行测试
adb push build-android-arm64-v8a/bin/zvec_test /data/local/tmp/
adb shell /data/local/tmp/zvec_test
```

### 7.2 性能测试

测试项目：
- 索引构建时间
- 查询延迟 (QPS)
- 内存使用峰值
- 电池消耗

### 7.3 兼容性测试

- 最低 API Level 21
- 各 ABI: arm64-v8a, armeabi-v7a
- 不同 Android 版本 (5.0 - 14.0)

---

## 八、时间估算

| 阶段 | 任务 | 预计时间 |
|------|------|----------|
| Phase 1 | 环境搭建 | 1 天 |
| Phase 2 | 依赖库编译 | 3-5 天 |
| Phase 3 | Zvec 核心编译 | 2-3 天 |
| Phase 4 | JNI 绑定开发 | 3-5 天 |
| Phase 5 | 测试与调优 | 3-5 天 |
| **总计** | | **12-19 天** |

---

## 九、备选方案

如果直接移植遇到困难，可考虑以下备选方案：

### 9.1 精简版移植

只移植 `zvec_core` 模块，不包含完整的数据库功能：
- 保留向量索引和搜索功能
- 移除 SQL 引擎 (ANTLR4, Arrow)
- 移除持久化层 (RocksDB)

### 9.2 使用类似项目

考虑已有 Android 支持的向量数据库：
- **usearch** (ultralytics): 轻量级，原生 Android 支持
- **hnswlib**: 纯 C++ header-only，易于移植
- **FAISS**: Facebook 项目，有社区 Android 构建

### 9.3 服务端架构

将 Zvec 部署在服务端，Android 客户端通过 REST/gRPC 访问：
- 降低客户端复杂度
- 利用服务端算力
- 需要网络连接

---

## 十、总结

Zvec 移植到 Android 平台从技术上是可行的，主要挑战在于：

1. **依赖复杂**: 需要逐一编译多个第三方库
2. **Arrow 体积**: 需要精简或考虑替代方案
3. **JNI 开发**: 需要设计合理的 Java API

建议先从 **精简版移植** 开始，验证核心功能在 Android 上的可行性，再逐步添加完整功能。

---

## 十一、编译进展记录 (2026-02-09)

### ✅ 编译状态：成功完成

**编译平台**: Android ARM64 (arm64-v8a) / API Level 21

### 11.1 已解决的问题

| 问题 | 解决方案 | 涉及文件 |
|------|----------|----------|
| GMock 找不到 | 在 `BUILD_TESTING=OFF` 时跳过 tests 目录 | `CMakeLists.txt` |
| Protoc 交叉编译 | 使用 host protoc，添加目标存在检查 | `thirdparty/protobuf/CMakeLists.txt` |
| glog backtrace 不可用 | 禁用 `HAVE_EXECINFO_H`，添加 Android 检查 | `cmake/android.cmake` |
| process_helper backtrace | 添加 `HAVE_BACKTRACE` 条件编译 | `src/ailego/utility/process_helper.cc` |
| process_helper stdin/stdout | Android 上使用 `freopen` 替代直接赋值 | `src/ailego/utility/process_helper.cc` |
| std::array 未包含 | 添加 `<array>` 头文件 | `src/ailego/math_batch/*.h` |
| Arrow 不传递工具链 | 添加 Android 工具链参数到 ExternalProject | `thirdparty/arrow/CMakeLists.txt` |
| Arrow datetime 时区问题 | 禁用 `USE_OS_TZDB`，修复 `init_tzdb` 声明 | `visibility.h`, `tz.cpp` |
| Arrow bundled deps 架构错误 | 添加 `ANDROID_ABI/PLATFORM/STL` 到 `EP_COMMON_CMAKE_ARGS` | `ThirdpartyToolchain.cmake` |

### 11.2 编译产物

编译成功后生成的共享库位于 `build-android-arm64-v8a/lib/`:

```
libcore_knn_flat.so        (167 MB) - 暴力平面索引
libcore_knn_hnsw.so        (167 MB) - HNSW 索引
libcore_knn_ivf.so         (162 MB) - IVF 倒排索引
libcore_knn_flat_sparse.so (167 MB) - 稀疏向量平面索引
libcore_knn_hnsw_sparse.so (167 MB) - 稀疏向量 HNSW 索引
libcore_knn_cluster.so     (7 MB)   - 聚类算法
libcore_metric.so          (7 MB)   - 距离度量
libcore_quantizer.so       (6 MB)   - 量化器
libcore_mix_reducer.so     (5 MB)   - 混合规约器
libcore_utility.so         (168 MB) - 工具库
```

### 11.3 下一步：JNI 集成

详细使用指南请参考 **`02-Android使用指南.md`**

### 11.4 编译命令参考

```bash
# 环境准备
export ANDROID_NDK_HOME=/path/to/android-ndk-r25c
export CMAKE_BIN=/path/to/cmake-3.28+/bin/cmake

# 配置
cd zvec && mkdir -p build-android-arm64-v8a && cd build-android-arm64-v8a
$CMAKE_BIN -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    -DBUILD_TESTING=OFF \
    -DCC_PROTOBUF_PROTOC_=/path/to/host/protoc \
    -C ../cmake/android.cmake \
    ..

# 编译
ninja -j$(nproc)
```

### 11.5 已修改的源文件列表

1. **CMakeLists.txt** - 条件包含 tests 目录
2. **cmake/android.cmake** - 添加 glog backtrace 禁用
3. **thirdparty/protobuf/CMakeLists.txt** - 交叉编译支持
4. **thirdparty/arrow/CMakeLists.txt** - 传递 Android 工具链
5. **src/ailego/utility/process_helper.cc** - Android 兼容性
6. **src/ailego/math_batch/inner_product_distance_batch*.h** - 添加 array 头文件

---

## 十二、JNI 库构建

### ✅ 构建状态：成功完成

**日期**: 2026-02-11

### 12.1 JNI 构建方案

将所有 Zvec 静态库打包成单一的 `libzvec_android.so`：

```
┌──────────────────────────────────────────┐
│        libzvec_android.so (35 MB)        │
├──────────────────────────────────────────┤
│  JNI 层 (zvec_jni.cc)                   │
├──────────────────────────────────────────┤
│  zvec_db (全量库, 含 index/sql/common)   │
│  zvec_ailego (基础工具)                   │
│  core_knn_* (向量索引算法插件)            │
├──────────────────────────────────────────┤
│  Arrow + Parquet + Acero + Dataset       │
│  RocksDB + LZ4 + Protobuf               │
│  glog + gflags + ANTLR4 + CRoaring      │
├──────────────────────────────────────────┤
│  Android 系统库: log, z, m, dl, atomic   │
└──────────────────────────────────────────┘
```

### 12.2 构建中解决的问题

| 问题 | 原因 | 解决方案 |
|------|------|----------|
| JNI API 与实际不匹配 | 旧 JNI 使用了不存在的 API (如 `VectorFieldSchema`, `.ok()`) | 基于实际头文件 (`collection.h`, `doc.h`, `status.h`) 重写 JNI 层 |
| zvec_db 与 zvec_index/zvec_sqlengine/zvec_common 重复符号 | `libzvec_db.a` 是全量库，已静态链接所有子模块 | 只链接 `libzvec_db.a`，移除子模块库，使用 `--allow-multiple-definition` |
| liblz4.a 架构不兼容 (x86-64) | LZ4 在主构建中被 host 编译器编译而非 NDK 交叉编译 | 手动用 NDK clang 重新编译 LZ4 源码为 ARM64 |
| .so 体积过大 (518 MB) | 包含完整调试信息 | 使用 `llvm-strip` 去除调试符号，降至 35 MB |

### 12.3 最终产物

```
android/libs/arm64-v8a/libzvec_android.so  (35 MB, stripped)
```

- **架构**: ARM aarch64 (arm64-v8a)
- **动态依赖**: liblog.so, libz.so, libm.so, libdl.so, libc.so（均为 Android 系统库）
- **导出 JNI 方法**: 8 个

| JNI 方法 | 功能 |
|----------|------|
| `nativeCreateAndOpen` | 创建并打开 Collection |
| `nativeOpen` | 打开已有 Collection |
| `nativeDestroy` | 释放 Collection 资源 |
| `nativeInsert` | 插入向量文档 |
| `nativeQuery` | 向量相似性查询 |
| `nativeOptimize` | 优化索引 |
| `nativeFlush` | 刷新数据到磁盘 |
| `nativeDelete` | 删除文档 |

### 12.4 JNI 构建命令

```bash
# 1. 确保 Zvec ARM64 静态库已编译完成
# 2. 修复 LZ4 架构问题 (如已正确编译可跳过)
NDK=/path/to/android-ndk-r25c
CC=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android21-clang
AR=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-ar
LZ4_SRC=thirdparty/lz4/lz4-1.9.4/lib

$CC -O3 -fPIC -c $LZ4_SRC/lz4.c $LZ4_SRC/lz4hc.c $LZ4_SRC/lz4frame.c $LZ4_SRC/xxhash.c
$AR rcs liblz4.a lz4.o lz4hc.o lz4frame.o xxhash.o
cp liblz4.a build-android-arm64-v8a/external/usr/local/lib/

# 3. 构建 JNI 共享库
cd android && mkdir -p build && cd build
cmake -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release ..
ninja

# 4. Strip 调试符号
$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip \
    android/libs/arm64-v8a/libzvec_android.so
```

### 12.5 关键设计决策

1. **`Result<T>` = `tl::expected<T, Status>`**: 使用 `.has_value()` / `.error()` 而非 `.ok()` / `.status()`
2. **`Doc` 泛型 set**: `doc.set<std::vector<float>>("field", data)` 而非 `doc.set_vector()`
3. **`VectorQuery` 公开成员**: 直接赋值 `query.topk_`、`query.field_name_` 等
4. **CollectionHolder**: 使用持有者模式在 JNI 层维护 `shared_ptr<Collection>` 的生命周期
5. **全量库链接**: `libzvec_db.a` 已包含所有子模块，避免额外链接 `zvec_index`、`zvec_sqlengine`、`zvec_common` 等

---

**文档版本**: 1.2  
**创建日期**: 2026-02-05  
**更新日期**: 2026-02-11  
**作者**: AI Assistant
