# Zvec 项目理解与 Android 编译指南

## 1. 项目概述

**Zvec** 是阿里巴巴开源的一个高性能进程内向量数据库，基于 **Proxima**（阿里巴巴经过实战检验的向量搜索引擎）构建。

### 1.1 核心特性

| 特性 | 描述 |
|------|------|
| 🚀 **极速搜索** | 数十亿向量毫秒级检索 |
| 📦 **简单易用** | `pip install zvec` 即可使用，无需服务器 |
| 🔄 **向量类型** | 支持稠密向量和稀疏向量，单次查询支持多向量 |
| 🔍 **混合搜索** | 语义相似性 + 结构化过滤 |
| 💻 **跨平台** | 可运行在笔记本、服务器、CLI工具，甚至边缘设备 |

### 1.2 技术栈

- **语言**: C++17
- **构建系统**: CMake 3.13+
- **向量索引算法**: HNSW, IVF, Flat, Cluster
- **存储引擎**: RocksDB
- **数据格式**: Apache Arrow / Parquet

---

## 2. 项目结构

```
zvec/
├── src/                           # 核心源代码
│   ├── ailego/                   # 基础工具库
│   ├── core/                     # 向量搜索核心
│   │   ├── algorithm/            # 搜索算法
│   │   │   ├── hnsw/            # HNSW 图索引
│   │   │   ├── ivf/             # IVF 倒排索引
│   │   │   ├── flat/            # 暴力搜索
│   │   │   ├── flat_sparse/     # 稀疏向量暴力搜索
│   │   │   └── cluster/         # 聚类算法
│   │   ├── metric/              # 距离度量 (L2, IP, Cosine)
│   │   ├── quantizer/           # 向量量化 (PQ, SQ)
│   │   └── framework/           # 核心框架
│   ├── db/                       # 数据库层
│   │   ├── sqlengine/           # SQL 引擎 (ANTLR4)
│   │   ├── index/               # 索引管理
│   │   └── common/              # 公共组件
│   └── binding/                  # 语言绑定
│       └── python/              # Python 绑定 (pybind11)
│
├── android/                       # Android 平台支持
│   ├── CMakeLists.txt            # Android JNI 构建配置
│   ├── jni/                      # JNI C++ 封装
│   │   └── zvec_jni.cc          # JNI 函数实现
│   └── java/                     # Java API
│       └── org/zvec/
│           ├── Collection.java   # Collection 类
│           ├── SearchResult.java # 搜索结果
│           └── ZvecException.java # 异常类
│
├── thirdparty/                    # 第三方依赖 (git 子模块)
│   ├── rocksdb/                  # RocksDB 存储引擎
│   ├── arrow/                    # Apache Arrow
│   ├── antlr/                    # ANTLR4 SQL 解析器
│   ├── glog/                     # Google 日志库
│   ├── gflags/                   # Google 命令行参数
│   ├── protobuf/                 # Protocol Buffers
│   ├── lz4/                      # LZ4 压缩
│   └── yaml-cpp/                 # YAML 解析
│
├── cmake/                         # CMake 配置文件
│   ├── bazel.cmake               # 类 Bazel 构建宏
│   ├── android.cmake             # Android 交叉编译配置
│   └── option.cmake              # 编译选项
│
├── scripts/                       # 构建脚本
│   └── build_android.sh          # Android 交叉编译脚本
│
├── tests/                         # 测试代码
├── examples/                      # 示例代码
└── python/                        # Python 包
```

---

## 3. 编译环境要求

### 3.1 本地开发环境

| 工具 | 最低版本 | 推荐版本 |
|------|----------|----------|
| CMake | 3.13 | 3.26+ |
| GCC/G++ | 9.0 (C++17) | 11+ |
| Python | 3.10 | 3.12 |
| Make/Ninja | - | Ninja |

### 3.2 Android 交叉编译

| 工具 | 版本要求 | 说明 |
|------|----------|------|
| Android NDK | r21+ | 推荐 r25 |
| CMake | 3.13+ | NDK 自带 CMake 也可用 |
| Android Platform | android-21+ | 最低 API Level 21 |

---

## 4. 编译步骤

### 4.1 初始化项目

```bash
# 克隆项目 (如果尚未克隆)
git clone --recursive https://github.com/alibaba/zvec.git
cd zvec

# 如果忘记 --recursive，初始化子模块
git submodule update --init --recursive
```

### 4.2 本地编译 (Linux x64)

```bash
# 创建构建目录
mkdir -p build && cd build

# 配置 CMake
cmake -DCMAKE_BUILD_TYPE=Release ..

# 编译 (使用所有 CPU 核心)
cmake --build . -j$(nproc)
```

### 4.3 Python 绑定编译

```bash
# 安装开发依赖并编译
pip install -e ".[dev]"

# 验证安装
python -c "import zvec; print('Success!')"
```

---

## 5. Android 编译

### 5.1 环境准备

```bash
# 安装 Android NDK (如果尚未安装)
# 方法1: 通过 Android Studio SDK Manager
# 方法2: 命令行下载
wget https://dl.google.com/android/repository/android-ndk-r25c-linux.zip
unzip android-ndk-r25c-linux.zip
export ANDROID_NDK_HOME=$(pwd)/android-ndk-r25c
```

### 5.2 使用构建脚本

```bash
# 设置 NDK 路径
export ANDROID_NDK_HOME=/path/to/android-ndk

# 编译 ARM64 (推荐)
./scripts/build_android.sh arm64-v8a Release

# 编译 ARMv7 (32位设备)
./scripts/build_android.sh armeabi-v7a Release
```

### 5.3 手动编译

```bash
# 创建 Android 构建目录
mkdir -p build-android-arm64-v8a && cd build-android-arm64-v8a

# 配置 CMake
cmake \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    -C ../cmake/android.cmake \
    ..

# 编译
cmake --build . -j$(nproc)
```

### 5.4 构建输出

编译完成后，输出文件位于:

```
output-android/
└── arm64-v8a/
    ├── lib/
    │   ├── libzvec_core.a    # 核心库
    │   ├── libzvec_db.a      # 数据库层
    │   └── libzvec_ailego.a  # 基础库
    └── include/
        └── zvec/             # 头文件
```

---

## 6. Android JNI 集成

### 6.1 构建 JNI 共享库

```bash
cd android

# 构建 JNI 库 (需要先完成 5.2 步骤)
mkdir -p build && cd build

cmake \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    ..

cmake --build .
```

### 6.2 在 Android 项目中使用

```groovy
// app/build.gradle
android {
    sourceSets {
        main {
            jniLibs.srcDirs = ['path/to/zvec/android/libs']
        }
    }
}
```

### 6.3 Java API 示例

```java
import org.zvec.Collection;
import org.zvec.SearchResult;

// 创建并打开 Collection
Collection collection = Collection.createAndOpen(
    getFilesDir().getAbsolutePath() + "/zvec_db",
    "my_collection",
    "embedding",
    128  // 向量维度
);

// 插入向量
float[] vector = new float[128];
// ... 填充向量数据
collection.insert("doc_1", "embedding", vector);

// 查询相似向量
SearchResult[] results = collection.query("embedding", queryVector, 10);
for (SearchResult result : results) {
    Log.d("Zvec", "ID: " + result.getId() + ", Score: " + result.getScore());
}

// 关闭 Collection
collection.close();
```

---

## 7. 常见问题

### Q1: CMake 找不到 NDK 工具链

```bash
# 确保正确设置环境变量
export ANDROID_NDK_HOME=/path/to/ndk
echo $ANDROID_NDK_HOME
ls $ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake
```

### Q2: 第三方库编译失败

```bash
# 确保子模块已正确初始化
git submodule update --init --recursive

# 清理并重新编译
rm -rf build-android-*
./scripts/build_android.sh arm64-v8a Release
```

### Q3: 链接错误 (undefined reference)

检查 `android/CMakeLists.txt` 中的库链接顺序，静态库的依赖顺序很重要。

---

## 8. 参考资源

- [Zvec 官方文档](https://zvec.org/en/docs/)
- [Zvec GitHub](https://github.com/alibaba/zvec)
- [Android NDK CMake 指南](https://developer.android.com/ndk/guides/cmake)
- [Apache Arrow C++ 文档](https://arrow.apache.org/docs/cpp/)

---

## 9. 编译状态

### 9.1 ✅ 本地编译 (Linux x86_64) — 已完成

### 9.2 ✅ Android ARM64 交叉编译 — 已完成

### 9.3 ✅ JNI 库构建 — 已完成 (35MB libzvec_android.so)

### 9.4 ✅ 真机验证 — 已通过 (2026-02-24)

> 详细的构建步骤、遇到的 11 个问题及解决方案、源文件修改清单，请参见：  
> **`03-Android移植完整实录.md`**

---

**文档版本**: 1.1  
**创建日期**: 2026-02-08  
**更新日期**: 2026-02-24
