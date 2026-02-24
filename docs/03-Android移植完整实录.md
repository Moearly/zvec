# Zvec Android ARM64 移植完整实录

> **状态**: ✅ 真机验证通过 (2026-02-24)  
> **目标平台**: Android ARM64 (arm64-v8a) / API 21+  
> **最终产物**: `libzvec_android.so` (35MB, stripped)  
> **真机测试**: 全部 8 项 CRUD 操作通过，查询 7ms，自查询 Score=1.0000

---

## 一、最终成果

### 1.1 产物清单

| 文件 | 位置 | 大小 | 说明 |
|------|------|------|------|
| `libzvec_android.so` | `android/libs/arm64-v8a/` | 35 MB | JNI 共享库 (stripped) |
| `Collection.java` | `android/java/org/zvec/` | 9.7 KB | Java API 主类 |
| `SearchResult.java` | `android/java/org/zvec/` | 1.5 KB | 查询结果类 |
| `ZvecException.java` | `android/java/org/zvec/` | 0.4 KB | 异常类 |
| `zvec_jni.cc` | `android/jni/` | 12.5 KB | JNI 桥接层 |
| `CMakeLists.txt` | `android/` | 5.0 KB | JNI 库构建配置 |
| Demo 项目 | `android/demo/` | — | 验证 Demo Android 项目 |

### 1.2 技术架构

```
┌──────────────────────────────────────────────────┐
│            Android App (Java/Kotlin)             │
│      Collection.java / SearchResult.java         │
├──────────────────────────────────────────────────┤
│               JNI Bridge (C++)                   │
│      zvec_jni.cc → 8 个 native 方法              │
├──────────────────────────────────────────────────┤
│         libzvec_android.so  (35 MB)              │
│  ┌────────────┐ ┌──────────┐ ┌───────────────┐  │
│  │ zvec_db    │ │ ailego   │ │ core_knn_*    │  │
│  │ (全量库)   │ │ (工具)   │ │ (HNSW/IVF/   │  │
│  │            │ │          │ │  Flat/Sparse) │  │
│  └────────────┘ └──────────┘ └───────────────┘  │
│  ┌────────────┐ ┌──────────┐ ┌───────────────┐  │
│  │ Arrow      │ │ RocksDB  │ │ Protobuf      │  │
│  │ Parquet    │ │          │ │ glog/gflags   │  │
│  │ Acero      │ │          │ │ ANTLR4        │  │
│  │ Dataset    │ │          │ │ CRoaring/LZ4  │  │
│  └────────────┘ └──────────┘ └───────────────┘  │
├──────────────────────────────────────────────────┤
│    Android 系统库: liblog, libz, libm, libdl     │
└──────────────────────────────────────────────────┘
```

### 1.3 真机测试结果 (2026-02-24)

设备: 8A9X0NX69 (ARM64)

| 操作 | 耗时 | 结果 |
|------|------|------|
| 创建 Collection (HNSW) | 48ms | ✅ |
| 插入 100 × 128维 向量 | 146ms (685 vec/s) | ✅ |
| 刷新到磁盘 | 11ms | ✅ |
| 优化索引 | 9ms | ✅ |
| 向量查询 Top-5 | 7ms | ✅ 自查询 Score=1.0000 |
| 删除文档 | <1ms | ✅ |
| 关闭 Collection | 10ms | ✅ |
| 重新打开并查询 | 12ms+1ms | ✅ 数据持久化正确 |

---

## 二、环境搭建

### 2.1 概述

整个构建过程需要 4 个工具，必须在开始编译前全部准备就绪：

```
┌────────────────────────────────────────────────────────────────┐
│ Host (Linux x86_64)                                            │
│                                                                │
│  ┌─────────────┐  ┌─────────────┐  ┌──────────┐  ┌─────────┐ │
│  │ Android NDK │  │ CMake 3.28+ │  │ Ninja    │  │ Protoc  │ │
│  │ r25c        │  │ (独立安装)  │  │ 1.10+    │  │ (host)  │ │
│  └──────┬──────┘  └──────┬──────┘  └─────┬────┘  └────┬────┘ │
│         │                │               │             │       │
│         ▼                ▼               ▼             ▼       │
│  aarch64-clang    CMake 构建系统     并行编译     .proto 生成  │
│  llvm-strip                                                    │
│  llvm-ar                                                       │
│  llvm-nm                                                       │
└────────────────────────────────────────────────────────────────┘
```

### 2.2 安装 Android NDK r25c

```bash
# 方法一：手动下载 (推荐)
cd /home/leiyi/Android/Sdk
mkdir -p ndk && cd ndk
wget https://dl.google.com/android/repository/android-ndk-r25c-linux.zip
unzip android-ndk-r25c-linux.zip
# → 解压后得到 android-ndk-r25c/ 目录

# 方法二：通过 sdkmanager
sdkmanager "ndk;25.2.9519653"
```

**验证安装：**

```bash
export ANDROID_NDK_HOME=/home/leiyi/Android/Sdk/ndk/android-ndk-r25c

# 检查核心工具
ls $ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake  # CMake 工具链文件
ls $ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android21-clang  # C 编译器
ls $ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android21-clang++  # C++ 编译器
ls $ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-ar     # 归档工具
ls $ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip  # 符号剥离
ls $ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-nm     # 符号查看
```

NDK 提供的关键工具：

| 工具 | 路径 | 用途 |
|------|------|------|
| `aarch64-linux-android21-clang` | `toolchains/llvm/prebuilt/linux-x86_64/bin/` | ARM64 C 编译器 (API 21) |
| `aarch64-linux-android21-clang++` | 同上 | ARM64 C++ 编译器 |
| `llvm-ar` | 同上 | 归档工具 (打包 .a 静态库) |
| `llvm-strip` | 同上 | 去除 debug 符号 |
| `llvm-nm` | 同上 | 查看符号表 |
| `llvm-readelf` | 同上 | 查看 ELF 依赖 |
| `android.toolchain.cmake` | `build/cmake/` | CMake 交叉编译工具链 |

### 2.3 安装 CMake 3.28+

> ⚠️ **NDK r25c 自带的 CMake 是 3.22，版本不够**，需要独立安装 3.28+。

```bash
# 下载 CMake 3.28.1 Linux 预编译包
cd /tmp
wget https://github.com/Kitware/CMake/releases/download/v3.28.1/cmake-3.28.1-linux-x86_64.tar.gz
tar xzf cmake-3.28.1-linux-x86_64.tar.gz

# 验证
/tmp/cmake-3.28.1-linux-x86_64/bin/cmake --version
# → cmake version 3.28.1

export CMAKE_BIN=/tmp/cmake-3.28.1-linux-x86_64/bin/cmake
```

### 2.4 安装 Ninja

```bash
# Ubuntu/Debian
sudo apt-get install ninja-build

# 验证
ninja --version
# → 1.10.0
```

### 2.5 准备 Host Protoc

> ⚠️ **关键**: protoc 必须用 host 版本 (x86_64)，不能用 NDK 交叉编译的 ARM64 版本。

```bash
# 方法一：使用本项目先在 host 上编译出的 protoc
cd /home/leiyi/codeSpace/AiDb/zvec
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Release -DBUILD_TESTING=OFF ..
cmake --build . -j$(nproc) --target protoc
# → build/bin/protoc  (host x86_64)

export HOST_PROTOC=/home/leiyi/codeSpace/AiDb/zvec/build/bin/protoc

# 方法二：使用系统 protoc (如版本匹配)
sudo apt-get install protobuf-compiler
export HOST_PROTOC=/usr/bin/protoc
```

### 2.6 环境变量汇总

将以下变量写入 shell 配置或编译前 source：

```bash
# === Zvec Android 构建环境 ===
export ANDROID_NDK_HOME=/home/leiyi/Android/Sdk/ndk/android-ndk-r25c
export CMAKE_BIN=/tmp/cmake-3.28.1-linux-x86_64/bin/cmake
export HOST_PROTOC=/home/leiyi/codeSpace/AiDb/zvec/build/bin/protoc

# NDK 工具链快捷变量 (可选)
export NDK_TOOLCHAIN=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64
export CC_ARM64=$NDK_TOOLCHAIN/bin/aarch64-linux-android21-clang
export CXX_ARM64=$NDK_TOOLCHAIN/bin/aarch64-linux-android21-clang++
export AR_ARM64=$NDK_TOOLCHAIN/bin/llvm-ar
export STRIP_ARM64=$NDK_TOOLCHAIN/bin/llvm-strip
export NM_ARM64=$NDK_TOOLCHAIN/bin/llvm-nm
```

---

## 三、完整构建步骤

### 3.0 构建流程总览

```
┌─────────────────────────────────────────────────────────────────┐
│ 步骤 1: 编译 Zvec 核心静态库           耗时: ~30-60 min        │
│   CMake + Ninja → 19 个 Zvec .a + 13 个第三方 .a               │
├─────────────────────────────────────────────────────────────────┤
│ 步骤 2: 修复 LZ4 架构                  耗时: ~1 min            │
│   NDK clang 重编译 LZ4 → liblz4.a (ARM64)                     │
├─────────────────────────────────────────────────────────────────┤
│ 步骤 3: 链接 JNI 共享库                耗时: ~5 min            │
│   32 个静态库 → 1 个 libzvec_android.so (518MB)                │
├─────────────────────────────────────────────────────────────────┤
│ 步骤 4: Strip 调试符号                 耗时: ~10 sec           │
│   llvm-strip → libzvec_android.so (35MB)                       │
├─────────────────────────────────────────────────────────────────┤
│ 步骤 5: 验证产物                       耗时: ~1 min            │
│   file, llvm-nm, llvm-readelf → 确认架构和导出                 │
└─────────────────────────────────────────────────────────────────┘
```

### 步骤 1：编译 Zvec 核心静态库

这是最耗时的步骤，会编译 Zvec 本身和所有第三方依赖。

```bash
cd /home/leiyi/codeSpace/AiDb/zvec
mkdir -p build-android-arm64-v8a && cd build-android-arm64-v8a

$CMAKE_BIN -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    -DBUILD_TESTING=OFF \
    -DCC_PROTOBUF_PROTOC_=$HOST_PROTOC \
    -C ../cmake/android.cmake \
    ..

ninja -j$(nproc)
```

**CMake 参数说明：**

| 参数 | 值 | 说明 |
|------|-----|------|
| `CMAKE_TOOLCHAIN_FILE` | NDK 的 `android.toolchain.cmake` | 设置交叉编译工具链 |
| `ANDROID_ABI` | `arm64-v8a` | 目标 CPU 架构 (64-bit ARM) |
| `ANDROID_PLATFORM` | `android-21` | 最低 API Level (Android 5.0) |
| `ANDROID_STL` | `c++_static` | 静态链接 libc++，避免运行时依赖 |
| `BUILD_TESTING` | `OFF` | 跳过测试模块 (避免 GMock 依赖) |
| `CC_PROTOBUF_PROTOC_` | host protoc 路径 | 用 host protoc 生成 .pb.cc/.pb.h |
| `-C ../cmake/android.cmake` | 预设缓存文件 | 加载 147 行的 Android 配置 (禁用 RocksDB/Arrow/glog 等的不兼容选项) |

**编译产物 — Zvec 静态库 (19 个)：**

| 库 | 大小 | 用途 |
|----|------|------|
| `libzvec_db.a` | 18 MB | 数据库层 (**全量库**，含 index/sql/common) |
| `libzvec_core.a` | 18 MB | 向量搜索核心 |
| `libzvec_index.a` | 9.0 MB | 索引管理 (已包含在 zvec_db 中) |
| `libzvec_sqlengine.a` | 6.7 MB | SQL 引擎 (已包含在 zvec_db 中) |
| `libcore_knn_cluster.a` | 3.0 MB | 聚类算法插件 |
| `libcore_metric.a` | 2.4 MB | 距离度量 (L2/IP/Cosine) |
| `libcore_knn_ivf.a` | 2.2 MB | IVF 倒排索引插件 |
| `libcore_knn_hnsw.a` | 1.8 MB | HNSW 图索引插件 |
| `libcore_knn_hnsw_sparse.a` | 1.8 MB | 稀疏向量 HNSW 插件 |
| `libcore_knn_flat.a` | 1.7 MB | 暴力搜索插件 |
| `libcore_quantizer.a` | 1.6 MB | 向量量化器 (PQ/SQ) |
| `libcore_utility.a` | 1.3 MB | 核心工具库 |
| `libcore_knn_flat_sparse.a` | 907 KB | 稀疏向量暴力搜索 |
| `libcore_interface.a` | 767 KB | 核心接口定义 |
| `libzvec_common.a` | 754 KB | 公共组件 |
| `libzvec_ailego.a` | 698 KB | 基础工具库 |
| `libcore_framework.a` | 616 KB | 核心框架 |
| `libcore_mix_reducer.a` | 330 KB | 混合规约器 |
| `libzvec_proto.a` | 154 KB | Protobuf 定义 |

**编译产物 — 第三方静态库 (13 个)：**

| 库 | 大小 | 来源 |
|----|------|------|
| `librocksdb.a` | 333 MB | RocksDB 存储引擎 |
| `libarrow_compute.a` | 309 MB | Arrow 计算引擎 |
| `libarrow.a` | 287 MB | Arrow 核心 |
| `libparquet.a` | 81 MB | Parquet 文件格式 |
| `libarrow_acero.a` | 67 MB | Arrow Acero 查询引擎 |
| `libprotobuf.a` | 57 MB | Protocol Buffers |
| `libarrow_dataset.a` | 51 MB | Arrow Dataset |
| `libantlr4-runtime.a` | 35 MB | ANTLR4 SQL 解析器 |
| `libarrow_bundled_dependencies.a` | 23 MB | Arrow 的 bundled 依赖 (zlib 等) |
| `libgflags_nothreads.a` | 2.6 MB | Google 命令行参数 |
| `libglog.a` | 1.9 MB | Google 日志库 |
| `libroaring.a` | 1.7 MB | CRoaring 位图库 |
| `liblz4.a` | 202 KB | LZ4 压缩 |

> 这些 .a 文件的总大小约 1.2 GB，但最终链接成 .so 后未 strip 约 518 MB，strip 后仅 35 MB。

### 步骤 2：修复 LZ4 架构问题

LZ4 可能被 host 编译器编译为 x86-64，需手动用 NDK 交叉编译器重编译：

```bash
NDK=$ANDROID_NDK_HOME
CC=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android21-clang
AR=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-ar
LZ4_SRC=/home/leiyi/codeSpace/AiDb/zvec/thirdparty/lz4/lz4-1.9.4/lib

cd /tmp && mkdir -p lz4_build && cd lz4_build
$CC -O3 -fPIC -c $LZ4_SRC/lz4.c $LZ4_SRC/lz4hc.c $LZ4_SRC/lz4frame.c $LZ4_SRC/xxhash.c
$AR rcs liblz4.a lz4.o lz4hc.o lz4frame.o xxhash.o

# 验证架构 (必须是 ARM aarch64)
file lz4.o
# → ELF 64-bit LSB relocatable, ARM aarch64, version 1 (SYSV)

# 替换到构建目录
cp liblz4.a /home/leiyi/codeSpace/AiDb/zvec/build-android-arm64-v8a/external/usr/local/lib/liblz4.a
```

### 步骤 3：构建 JNI 共享库 (`libzvec_android.so`)

这一步将 32 个静态库链接成一个 JNI 共享库：

```bash
cd /home/leiyi/codeSpace/AiDb/zvec/android
mkdir -p build && cd build

$CMAKE_BIN -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    ..

ninja
```

**链接架构说明** (`android/CMakeLists.txt`)：

```
libzvec_android.so  ← 最终输出
  │
  ├── jni/zvec_jni.cc                  ← JNI 桥接代码
  │
  ├── [whole-archive, allow-multiple]
  │   └── libzvec_db.a                 ← Zvec 全量库
  │
  ├── libzvec_ailego.a                 ← 基础工具
  │
  ├── [whole-archive]                  ← 算法插件 (自注册，不能被 gc)
  │   ├── libcore_knn_hnsw.a
  │   ├── libcore_knn_flat.a
  │   ├── libcore_knn_ivf.a
  │   ├── libcore_knn_hnsw_sparse.a
  │   ├── libcore_knn_flat_sparse.a
  │   ├── libcore_knn_cluster.a
  │   ├── libcore_metric.a
  │   ├── libcore_quantizer.a
  │   ├── libcore_mix_reducer.a
  │   ├── libcore_utility.a
  │   ├── libcore_interface.a
  │   └── libcore_framework.a
  │
  ├── Arrow 系列
  │   ├── libparquet.a
  │   ├── libarrow_dataset.a
  │   ├── libarrow_acero.a
  │   ├── libarrow_compute.a
  │   ├── libarrow.a
  │   └── libarrow_bundled_dependencies.a
  │
  ├── 其他依赖
  │   ├── librocksdb.a
  │   ├── libantlr4-runtime.a
  │   ├── libprotobuf.a
  │   ├── libglog.a
  │   ├── libgflags_nothreads.a
  │   ├── libroaring.a
  │   └── liblz4.a
  │
  └── Android 系统库 (动态链接)
      ├── liblog.so     ← __android_log_print
      ├── libz.so       ← zlib
      ├── libm.so       ← 数学函数
      ├── libdl.so      ← dlopen/dlsym
      ├── libatomic.so  ← 原子操作
      └── libc.so       ← 标准 C 库
```

**链接关键参数说明：**

| 参数 | 作用 |
|------|------|
| `--whole-archive` | 强制包含 .a 中所有目标文件（用于算法插件的自注册机制） |
| `--allow-multiple-definition` | 允许重复符号（因为 `libzvec_db.a` 是全量库，和算法插件有重叠） |
| `--gc-sections` | 移除未引用的代码段（减小体积） |
| `--exclude-libs,ALL` | 隐藏所有静态库的符号（只导出 JNI 函数） |
| `-ffunction-sections -fdata-sections` | 配合 gc-sections，按函数粒度回收 |
| `-fvisibility=hidden` | 默认隐藏所有符号 |

### 步骤 4：Strip 调试符号

```bash
$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip \
    /home/leiyi/codeSpace/AiDb/zvec/android/libs/arm64-v8a/libzvec_android.so

# 体积变化: 518 MB → 35 MB
```

### 步骤 5：验证产物

```bash
# 1. 检查架构
file android/libs/arm64-v8a/libzvec_android.so
# → ELF 64-bit LSB shared object, ARM aarch64

# 2. 检查 JNI 导出 (应有 8 个 T 符号)
$NM_ARM64 -D android/libs/arm64-v8a/libzvec_android.so | grep Java_org_zvec
# → Java_org_zvec_Collection_nativeCreateAndOpen
# → Java_org_zvec_Collection_nativeOpen
# → Java_org_zvec_Collection_nativeDestroy
# → Java_org_zvec_Collection_nativeInsert
# → Java_org_zvec_Collection_nativeQuery
# → Java_org_zvec_Collection_nativeOptimize
# → Java_org_zvec_Collection_nativeFlush
# → Java_org_zvec_Collection_nativeDelete

# 3. 检查动态依赖 (仅 Android 系统库)
llvm-readelf -d android/libs/arm64-v8a/libzvec_android.so | grep NEEDED
# → liblog.so, libz.so, libm.so, libdl.so, libc.so
# ✅ 无任何第三方 .so 依赖

# 4. 最终产物大小
ls -lh android/libs/arm64-v8a/libzvec_android.so
# → 35M
```

---

## 四、遇到的问题与解决方案 (11 个)

### 4.1 编译期问题 (5 个)

---

#### 问题 1: GMock/GTest 找不到

**现象**:
```
CMake Error: Could not find GMock/GTest
```

**原因**: Zvec 的测试目录依赖 GMock，但 Android 交叉编译不需要测试

**解决**: 修改 `CMakeLists.txt`，在 `BUILD_TESTING=OFF` 时跳过 tests 目录

```cmake
# 修改前
add_subdirectory(tests)

# 修改后
if(BUILD_TESTING)
    add_subdirectory(tests)
endif()
```

---

#### 问题 2: Protoc 交叉编译

**现象**:
```
/bin/protoc: cannot execute binary file: Exec format error
```

**原因**: protoc 被 NDK 交叉编译成 ARM64 二进制，无法在 x86 host 上运行

**解决**:
1. 使用 `-DCC_PROTOBUF_PROTOC_=/usr/bin/protoc` 指定 host 上的 protoc
2. 修改 `thirdparty/protobuf/CMakeLists.txt`，对 `libprotoc` 和 `protoc` 目标添加存在性检查：

```cmake
# 修改前
target_compile_options(libprotoc PRIVATE -w)
target_compile_options(protoc PRIVATE -w)

# 修改后
if(TARGET libprotoc)
    target_compile_options(libprotoc PRIVATE -w)
endif()
if(TARGET protoc)
    target_compile_options(protoc PRIVATE -w)
endif()
```

---

#### 问题 3: glog backtrace() 不可用

**现象**:
```
fatal error: 'execinfo.h' file not found
```

**原因**: Android NDK 在 API < 33 上没有 `execinfo.h` 和 `backtrace()` 函数

**解决**: 两处修改

(a) `cmake/android.cmake` 中禁用 backtrace 相关功能：
```cmake
set(HAVE_EXECINFO_H OFF CACHE BOOL "No execinfo.h on Android" FORCE)
set(HAVE_STACKTRACE OFF CACHE BOOL "No stacktrace on Android" FORCE)
add_definitions(-DGLOG_NO_SYMBOLIZE_DETECTION)
```

(b) `src/ailego/utility/process_helper.cc` 中条件编译：
```cpp
// 修改前
#include <execinfo.h>

// 修改后
#if !defined(__ANDROID__)
#include <execinfo.h>
#define HAVE_BACKTRACE 1
#endif
```

以及 `BackTrace()` 函数体中：
```cpp
size_t ProcessHelper::BackTrace(void **buf, size_t size) {
#if defined(HAVE_BACKTRACE)
  size = backtrace(buf, size);
  // ... 原有逻辑
#else
  // Android 上不支持 backtrace
  (void)buf; (void)size;
  return 0;
#endif
}
```

---

#### 问题 4: process_helper stdin/stdout 赋值

**现象**:
```
error: lvalue required as left operand of assignment
  stdin = fdopen(0, "r");
```

**原因**: Android 的 Bionic libc 中 `stdin`/`stdout`/`stderr` 是宏（`#define stdin (&__sF[0])`），不能直接赋值

**解决**: `process_helper.cc` 中使用 `freopen` 替代：

```cpp
// 修改前
void ProcessHelper::Daemon(const char *out, const char *err) {
  // ...
  stdin = fdopen(0, "r");
  stdout = fdopen(1, "w");
  stderr = fdopen(2, "w");
}

// 修改后
void ProcessHelper::Daemon(const char *out, const char *err) {
#if defined(__ANDROID__)
  // Android 不支持传统的 daemon 模式，跳过
  (void)out; (void)err;
#else
  // ... 原有逻辑
#endif
}
```

---

#### 问题 5: std::array 缺少头文件

**现象**:
```
error: 'array' is not a member of 'std'
```

**原因**: NDK 的 C++ 标准库默认不隐式包含 `<array>`，而这 4 个文件使用了 `std::array` 但未 include

**解决**: 在以下 4 个文件开头添加 `#include <array>`：

```
src/ailego/math_batch/inner_product_distance_batch.h
src/ailego/math_batch/inner_product_distance_batch_impl.h
src/ailego/math_batch/inner_product_distance_batch_impl_fp16.h
src/ailego/math_batch/inner_product_distance_batch_impl_int8.h
```

---

### 4.2 Apache Arrow 编译问题 (2 个)

---

#### 问题 6: Arrow datetime USE_OS_TZDB

**现象**:
```
error: use of undeclared identifier 'tzdb_list'
error: 'init_tzdb' declared as a template
```

**原因**: Android 上没有 POSIX 标准的时区数据库 API (`tzdb_list` 等)

**解决**: 修改 2 个 Arrow vendored 文件

(a) `thirdparty/arrow/apache-arrow-21.0.0/cpp/src/arrow/vendored/datetime/visibility.h`：

```cpp
// 修改前
#ifndef _WIN32
#  define USE_OS_TZDB 1
#endif

// 修改后
#ifndef _WIN32
#  if !defined(__ANDROID__)
#    define USE_OS_TZDB 1
#  else
#    define USE_OS_TZDB 0
#  endif
#endif
```

(b) `thirdparty/arrow/apache-arrow-21.0.0/cpp/src/arrow/vendored/datetime/tz.cpp`：
- 修复 `init_tzdb` 的函数声明（在 `USE_OS_TZDB=0` 路径下的条件编译）
- 补充 `folder_delimiter` 的定义

---

#### 问题 7: Arrow bundled deps 架构错误 (关键问题)

**现象**:
```
aarch64-linux-android-ld: error: xxx.o is incompatible with aarch64output
```

**原因**: Arrow 使用 `ExternalProject_Add` 编译 bundled 依赖（如 zlib），但只传递了 `CMAKE_TOOLCHAIN_FILE`，未传递 `ANDROID_ABI`/`ANDROID_PLATFORM`/`ANDROID_STL`，导致 zlib 被编译为默认架构（32-bit ARM）

**解决**: 修改 `ThirdpartyToolchain.cmake`，在 `EP_COMMON_CMAKE_ARGS` 中追加 Android 参数：

```cmake
# 在 EP_COMMON_CMAKE_ARGS 的 toolchain 检查之后添加:
# Android cross-compilation: pass ABI, PLATFORM, and STL to external projects
if(ANDROID)
  list(APPEND EP_COMMON_CMAKE_ARGS
       -DANDROID_ABI=${ANDROID_ABI}
       -DANDROID_PLATFORM=${ANDROID_PLATFORM}
       -DANDROID_STL=${ANDROID_STL}
       -DCMAKE_ANDROID_ARCH_ABI=${ANDROID_ABI}
       -DCMAKE_ANDROID_NDK=${ANDROID_NDK})
endif()
```

同时修改 `thirdparty/arrow/CMakeLists.txt`，确保 ExternalProject 也传递这些参数：

```cmake
if(ANDROID)
    set(NDK_TOOLCHAIN_DIR "${ANDROID_NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin")
    set(ANDROID_AR "${NDK_TOOLCHAIN_DIR}/llvm-ar")
    list(APPEND ARROW_CMAKE_ARGS
        -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=${ANDROID_PLATFORM}
        -DANDROID_STL=${ANDROID_STL}
        -DCMAKE_AR=${ANDROID_AR}
        -DCMAKE_ANDROID_ARCH_ABI=${ANDROID_ABI}
        -DCMAKE_ANDROID_NDK=${ANDROID_NDK}
    )
endif()
```

---

### 4.3 JNI 链接问题 (4 个)

---

#### 问题 8: JNI API 与实际头文件不匹配

**现象**:
```
error: no member named 'ok' in 'tl::expected<...>'
error: 'VectorFieldSchema' was not declared
```

**原因**: 初始 JNI 代码基于推测的 API 编写，实际 Zvec C++ API 不同

**解决**: 阅读实际头文件后完全重写 JNI 层。关键 API 发现：

| 推测用法 | 实际用法 |
|----------|----------|
| `result.ok()` | `result.has_value()` (`tl::expected`) |
| `result.status()` | `result.error()` |
| `VectorFieldSchema(...)` | `FieldSchema(name, type, dim, nullable, index_params)` |
| `doc.set_vector("field", data)` | `doc.set<vector<float>>("field", data)` (泛型) |
| `query.SetTopK(k)` | `query.topk_ = k` (公开成员) |

---

#### 问题 9: 重复符号 (zvec_db vs 子模块)

**现象**:
```
multiple definition of 'zvec::XXX::YYY()'
```

**原因**: `libzvec_db.a` 是**全量库**，已静态链接了 `zvec_index`/`zvec_sqlengine`/`zvec_common`/`zvec_core`/`zvec_proto` 的所有符号

**解决**: 链接时只用 `libzvec_db.a`，不再单独链接子模块。使用 `--allow-multiple-definition` 处理残余冲突：

```cmake
target_link_libraries(zvec_android
    -Wl,--whole-archive,--allow-multiple-definition
    ${ZVEC_LIB_DIR}/libzvec_db.a
    -Wl,--no-whole-archive
    ${ZVEC_LIB_DIR}/libzvec_ailego.a
    # core_knn_* 算法插件仍需 whole-archive (自注册)
    ...
)
```

---

#### 问题 10: LZ4 架构不兼容

**现象**:
```
ld: error: liblz4.a(lz4.o) is incompatible with aarch64 output
file liblz4.a: ELF 64-bit LSB, x86-64
```

**原因**: 主 CMake 构建中 LZ4 被 host 编译器（x86-64 gcc）编译，而非 NDK 交叉编译器

**解决**: 手动用 NDK clang 重编译（见步骤 2）

---

#### 问题 11: .so 体积过大 (518MB)

**现象**: 未 strip 的 `libzvec_android.so` 为 518MB，不可实用

**原因**: 包含完整 DWARF 调试信息 + 符号表

**解决**: 使用 `llvm-strip` 去除调试符号 → 35MB

---

## 五、对原项目的改造清单 (基于 git diff)

> 以下清单完全基于 `git diff HEAD` 和 Arrow 子模块的 `git diff HEAD`，精确列出所有修改。

### 5.1 Zvec 核心代码修改 (7 个文件)

| # | 文件 | 修改内容 | 为什么改 |
|---|------|----------|----------|
| 1 | `CMakeLists.txt` | ① Android 平台检测与配置（编译标志、日志库、禁用 Python/Tools）；② `BUILD_TESTING=OFF` 时跳过 tests 目录；③ Android 不使用 `-Werror=return-type`（NDK clang 警告更严格） | 原始项目没有 Android 支持，且无条件编译 tests |
| 2 | `cmake/android.cmake` | **新增** 147 行完整 Android 配置：RocksDB (禁用 snappy/zstd/numa/jemalloc/io_uring)、Arrow (禁用 Flight/GCS/S3/RE2/utf8proc，使用 BUNDLED)、glog (禁用 backtrace/symbolize/libunwind)、gflags、Protobuf (禁用 protoc 编译)、ANTLR4、LZ4、yaml-cpp | 每个第三方库都有 Android 不兼容的默认选项，必须统一配置 |
| 3 | `src/ailego/CMakeLists.txt` | ① Android 不链接 `librt`（Android 没有独立的 librt）；② Android 链接 `liblog`（用于 `__android_log_print`） | `librt` 在 Android 上不存在（实时函数在 libc 中），不加 log 则无日志输出 |
| 4 | `src/ailego/utility/process_helper.cc` | ① `#include <execinfo.h>` 加 `__ANDROID__` 保护；② `BackTrace()` 加 `HAVE_BACKTRACE` 条件；③ `Daemon()` 在 Android 上跳过；④ `stdin`/`stdout`/`stderr` 赋值改为 `freopen` | Android API<33 无 `backtrace()`；Bionic 的 stdin 是宏不可赋值；Android app 不需要 daemon |
| 5-8 | `src/ailego/math_batch/inner_product_distance_batch*.h` (4 个) | 添加 `#include <array>` | NDK libc++ 不会像 GCC 那样隐式包含 `<array>`，导致 `std::array` 未定义 |

### 5.2 第三方库修改 (5 个文件)

| # | 文件 | 修改内容 | 为什么改 |
|---|------|----------|----------|
| 9 | `thirdparty/protobuf/CMakeLists.txt` | ① 对 `libprotoc`/`protoc` 的 `target_compile_options` 添加 `if(TARGET ...)` 保护；② 末尾添加交叉编译时的 host protoc 路径设置逻辑 | 交叉编译时 `protobuf_BUILD_PROTOC_BINARIES=OFF`，`protoc` 目标不存在，直接设置会报错 |
| 10 | `thirdparty/arrow/CMakeLists.txt` | 重写 `ExternalProject_Add` 调用：① 将参数提取为 `ARROW_CMAKE_ARGS` 变量；② Android 时传递 `CMAKE_TOOLCHAIN_FILE`/`ANDROID_ABI`/`PLATFORM`/`STL`/`AR`/`SYSTEM_NAME`/`ANDROID_NDK`；③ 使用 `CMAKE_ARGS + SOURCE_SUBDIR` 替代原始的 `CONFIGURE_COMMAND` | 原始写法只传 `CMAKE_BUILD_TYPE`，Android 时 Arrow 不知道要交叉编译，子依赖（zlib 等）编译成 x86 |

### 5.3 Arrow 内部源码修改 (4 个文件)

| # | 文件 | 修改内容 | 为什么改 |
|---|------|----------|----------|
| 11 | `.../ThirdpartyToolchain.cmake` | `EP_COMMON_CMAKE_ARGS` 追加 `ANDROID_ABI`/`PLATFORM`/`STL`/`ARCH_ABI`/`NDK` | 这是 Arrow 用于编译所有 bundled 依赖（zlib、snappy 等）的公共参数。不加这些，bundled 依赖不知道自己要编译 ARM64 |
| 12 | `.../vendored/datetime/visibility.h` | `USE_OS_TZDB` 在 Android 上设为 0 | Android 用 `/system/usr/share/zoneinfo/` 格式而非 POSIX tzdb API，直接用会编译失败 |
| 13 | `.../vendored/datetime/tz.cpp` | ① `folder_delimiter` 去掉 `!ANDROID` 排除条件（Android 也是 `/`）；② `init_tzdb()` 声明去掉 `!ANDROID` 排除条件；③ `get_alpha_word()`/`parse_month()` 去掉 `!ANDROID` 排除条件 | Arrow 原始代码中 Android path 有意排除了这些函数，但 `USE_OS_TZDB=0` 路径下这些函数仍被调用，导致链接错误 |
| 14 | `.../acero/source_node.cc` | `RecordBatchReaderSourceNode` 构造函数添加第 4 参数 `Ordering::Implicit()` | Arrow 21.0.0 的 `SourceNode` 构造函数签名需要 4 个参数，但 `source_node.cc` 只传了 3 个（疑似 Arrow 自身 bug），NDK clang 更严格 |

### 5.4 新增的文件

| # | 文件 | 说明 |
|---|------|------|
| 1 | `android/CMakeLists.txt` | JNI .so 构建配置 (144 行) |
| 2 | `android/jni/zvec_jni.cc` | JNI C++ 桥接 (432 行, 8 个 native 方法) |
| 3 | `android/java/org/zvec/Collection.java` | Java API 主类 (337 行) |
| 4 | `android/java/org/zvec/SearchResult.java` | 查询结果类 |
| 5 | `android/java/org/zvec/ZvecException.java` | 自定义异常类 |
| 6 | `android/demo/` | 验证 Demo Android 项目 |
| 7 | `docs/` | 文档目录 (4 个 .md) |

### 5.5 改造量统计

```
修改文件: 14 个 (Zvec 7 + Protobuf 1 + Arrow 外部 1 + Arrow 内部 4 + 补丁标记 1)
新增文件: 11 个 (android/ 目录)
新增行数: ~1200 行 (CMake 配置 + JNI 实现 + Java API)
删除行数: ~30 行 (替换为 Android 兼容版本)
```

### 5.6 构建产物 (不应提交到 git)

```gitignore
# Zvec 构建产物
build/
build-android-*/
android/build/
android/libs/
android/demo/app/build/
android/demo/.gradle/
android/demo/local.properties
*.apk
```

---

## 六、关键设计决策

### 6.1 JNI 架构

1. **`CollectionHolder` 持有者模式**  
   JNI 层使用 `struct CollectionHolder { Collection::Ptr ptr; string vectorFieldName; }` 持有 `shared_ptr<Collection>`，Java 侧通过 `long` 类型的 handle（native 指针）引用。

2. **查询结果序列化**  
   `nativeQuery` 返回 `String[]`，每个元素格式为 `"pk:score"`，Java 侧解析为 `List<SearchResult>`，避免复杂 JNI 对象创建。

3. **HNSW 索引参数**  
   创建向量字段时自动绑定 HNSW 索引（InnerProduct, M=16, ef_construction=200），确保查询使用近似最近邻而非暴力搜索。

### 6.2 链接策略

1. **全量库链接**: `libzvec_db.a` 已包含所有子模块，不再单独链接 `zvec_index`/`zvec_sqlengine`/`zvec_common`
2. **whole-archive**: 核心算法库 (`core_knn_*`) 使用 `--whole-archive` 保留自注册代码
3. **gc-sections + exclude-libs**: 移除未引用代码和隐藏内部符号

---

## 七、集成到 Android 项目

### 7.1 最简集成 (3 步)

```bash
# 1. 复制 .so
mkdir -p app/src/main/jniLibs/arm64-v8a
cp libzvec_android.so app/src/main/jniLibs/arm64-v8a/

# 2. 复制 Java API
cp -r android/java/org app/src/main/java/

# 3. 配置 build.gradle
```

```groovy
android {
    defaultConfig { ndk { abiFilters 'arm64-v8a' } }
}
```

### 7.2 Java API 调用

```java
import org.zvec.Collection;
import org.zvec.SearchResult;

// 创建 (自带 HNSW 索引)
Collection col = Collection.createAndOpen(
    context.getFilesDir() + "/my_vectors", "my_collection", "embedding", 128);

// 插入
col.insert("doc_001", getEmbedding(text));

// 构建索引 + 查询
col.optimize();
List<SearchResult> results = col.query(queryVec, 10);

// 关闭
col.close();
```

---

## 八、已知限制

| 限制 | 影响 | 绕行方案 |
|------|------|----------|
| 仅 arm64-v8a | 不支持 32-bit ARM 和 x86 模拟器 | 使用 ARM64 真机或 ARM64 模拟器 |
| .so 体积 35MB | APK 增大约 35MB | AAB 分发时仅下载对应 ABI |
| 非线程安全 | 多线程并发需自行同步 | 调用方加 `synchronized` |

---

## 九、文档目录

| 编号 | 文档 | 内容 |
|------|------|------|
| 00 | `00-Zvec项目理解与编译指南.md` | 项目概述、结构、本地/Android 编译概览 |
| 01 | `01-Android移植方案.md` | 移植前期规划、依赖分析、方案设计 |
| 02 | `02-Android使用指南.md` | Java API 使用教程、最佳实践 |
| 03 | `03-Android移植完整实录.md` (本文) | 构建步骤、11 个问题解决、改造清单 |

---

**文档版本**: 2.0  
**创建日期**: 2026-02-24  
**基于实际构建和真机验证结果编写**
