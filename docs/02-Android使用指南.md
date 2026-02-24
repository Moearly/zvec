# Zvec Android 使用指南

## 一、概述

本文档介绍如何在 Android 应用中集成和使用 Zvec 向量数据库。

### 1.1 前提条件

- Zvec 已成功为 Android ARM64 编译 (参考 `01-Android移植方案.md`)
- 编译产物位于 `build-android-arm64-v8a/lib/` 目录

### 1.2 项目结构

```
zvec/
├── android/
│   ├── CMakeLists.txt          # JNI 库构建配置
│   ├── jni/
│   │   └── zvec_jni.cc         # JNI 桥接层实现
│   └── java/org/zvec/
│       ├── Collection.java     # 主要 API 类
│       ├── SearchResult.java   # 查询结果类
│       └── ZvecException.java  # 异常类
└── build-android-arm64-v8a/
    ├── lib/
    │   ├── libcore_knn_*.so    # 核心 KNN 算法库
    │   └── ...
    └── external/usr/local/lib/
        ├── libarrow.a          # Arrow 静态库
        ├── librocksdb.a        # RocksDB 静态库
        └── ...
```

---

## 二、集成步骤

### 2.1 构建 JNI 库

首先需要将 Zvec 的静态库打包成单一的 JNI 动态库：

```bash
cd zvec/android
mkdir build && cd build

cmake \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-21 \
    -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release \
    ..

cmake --build . -j$(nproc)
```

构建完成后，`libzvec_android.so` 会生成在 `android/libs/arm64-v8a/` 目录。

### 2.2 集成到 Android Studio 项目

#### 方式一：手动复制文件

**步骤 1**: 复制 `.so` 文件

```bash
# 在你的 Android 项目中
mkdir -p app/src/main/jniLibs/arm64-v8a
cp zvec/android/libs/arm64-v8a/libzvec_android.so \
   app/src/main/jniLibs/arm64-v8a/
```

**步骤 2**: 复制 Java 文件

```bash
cp -r zvec/android/java/org app/src/main/java/
```

**步骤 3**: 配置 `app/build.gradle`

```groovy
android {
    defaultConfig {
        ndk {
            abiFilters 'arm64-v8a'
        }
    }
    
    sourceSets {
        main {
            jniLibs.srcDirs = ['src/main/jniLibs']
        }
    }
}
```

#### 方式二：使用 CMake 子项目

**步骤 1**: 在 `app/build.gradle` 中配置:

```groovy
android {
    defaultConfig {
        externalNativeBuild {
            cmake {
                arguments '-DANDROID_STL=c++_static'
            }
        }
        ndk {
            abiFilters 'arm64-v8a'
        }
    }
    
    externalNativeBuild {
        cmake {
            path 'CMakeLists.txt'
        }
    }
}
```

**步骤 2**: 创建 `app/CMakeLists.txt`:

```cmake
cmake_minimum_required(VERSION 3.13)

# 设置 Zvec 路径
set(ZVEC_ROOT "/path/to/zvec")

# 添加 Zvec Android 库
add_subdirectory(${ZVEC_ROOT}/android ${CMAKE_CURRENT_BINARY_DIR}/zvec_android)
```

---

## 三、API 使用指南

### 3.1 基本使用

```java
import org.zvec.Collection;
import org.zvec.SearchResult;
import org.zvec.ZvecException;

public class VectorSearchExample {
    
    public void example(Context context) {
        // 数据库路径 (使用应用私有目录)
        String dbPath = context.getFilesDir() + "/my_vectors";
        
        // 创建或打开 Collection
        try (Collection collection = Collection.createAndOpen(
                dbPath,
                "my_collection",    // Collection 名称
                "embedding",        // 向量字段名
                128)) {             // 向量维度
            
            // 1. 插入向量
            float[] vector1 = new float[128];
            // ... 填充向量数据 (例如从模型推理获取)
            collection.insert("doc_001", vector1);
            
            float[] vector2 = new float[128];
            collection.insert("doc_002", vector2);
            
            // 2. 优化索引 (插入大量数据后调用)
            collection.optimize();
            
            // 3. 向量相似性查询
            float[] queryVector = new float[128];
            // ... 填充查询向量
            List<SearchResult> results = collection.query(queryVector, 10);
            
            for (SearchResult result : results) {
                Log.d("Zvec", "ID: " + result.getId() + 
                      ", Score: " + result.getScore());
            }
            
            // 4. 删除文档
            collection.delete("doc_001");
            
            // 5. 刷新到磁盘
            collection.flush();
            
        } catch (ZvecException e) {
            Log.e("Zvec", "Error: " + e.getMessage());
        }
    }
}
```

### 3.2 Kotlin 使用示例

```kotlin
import org.zvec.Collection
import org.zvec.ZvecException

class VectorSearchManager(private val context: Context) {
    
    private var collection: Collection? = null
    
    fun initialize(dimension: Int = 128) {
        val dbPath = "${context.filesDir}/vector_db"
        collection = Collection.createAndOpen(
            dbPath,
            "embeddings",
            "embedding",
            dimension
        )
    }
    
    fun addVector(id: String, vector: FloatArray) {
        collection?.insert(id, vector)
    }
    
    fun search(queryVector: FloatArray, topK: Int = 10): List<Pair<String, Float>> {
        return collection?.query(queryVector, topK)
            ?.map { it.id to it.score }
            ?: emptyList()
    }
    
    fun optimize() {
        collection?.optimize()
    }
    
    fun close() {
        collection?.close()
        collection = null
    }
}
```

### 3.3 与机器学习模型集成

结合 TensorFlow Lite 或 ONNX Runtime 使用：

```java
// 使用 TensorFlow Lite 生成嵌入向量
public class EmbeddingManager {
    private Interpreter tfliteInterpreter;
    private Collection collection;
    
    public void processAndStore(String docId, String text) {
        // 1. 文本转向量 (使用 TFLite 模型)
        float[] embedding = runEmbeddingModel(text);
        
        // 2. 存储到 Zvec
        collection.insert(docId, embedding);
    }
    
    public List<SearchResult> semanticSearch(String query, int topK) {
        // 1. 查询文本转向量
        float[] queryEmbedding = runEmbeddingModel(query);
        
        // 2. 向量相似性搜索
        return collection.query(queryEmbedding, topK);
    }
    
    private float[] runEmbeddingModel(String text) {
        // TFLite 推理...
        float[][] output = new float[1][128];
        tfliteInterpreter.run(inputBuffer, output);
        return output[0];
    }
}
```

---

## 四、最佳实践

### 4.1 性能优化

```java
// 1. 批量插入后再优化，而不是每次插入后优化
for (int i = 0; i < 10000; i++) {
    collection.insert("doc_" + i, vectors[i]);
}
collection.optimize();  // 一次性优化

// 2. 使用合适的向量维度
// 较小的维度 (64-256) 在移动端性能更好

// 3. 控制 topK 大小
// 较小的 topK 查询更快
List<SearchResult> results = collection.query(query, 10);
```

### 4.2 内存管理

```java
// 使用 try-with-resources 自动关闭
try (Collection collection = Collection.open(dbPath)) {
    // 使用 collection
} // 自动调用 close()

// 或手动管理
Collection collection = Collection.open(dbPath);
try {
    // 使用 collection
} finally {
    collection.close();
}
```

### 4.3 线程安全

```java
// Collection 操作不是线程安全的，需要在调用方同步
private final Object lock = new Object();
private Collection collection;

public void insert(String id, float[] vector) {
    synchronized (lock) {
        collection.insert(id, vector);
    }
}

public List<SearchResult> query(float[] vector, int topK) {
    synchronized (lock) {
        return collection.query(vector, topK);
    }
}
```

### 4.4 错误处理

```java
try {
    collection.insert(docId, vector);
} catch (ZvecException e) {
    // 处理 Zvec 特定错误
    Log.e("Zvec", "Zvec error: " + e.getMessage());
} catch (IllegalArgumentException e) {
    // 处理参数错误
    Log.e("Zvec", "Invalid argument: " + e.getMessage());
} catch (IllegalStateException e) {
    // 处理状态错误 (如 Collection 已关闭)
    Log.e("Zvec", "State error: " + e.getMessage());
}
```

---

## 五、常见问题

### 5.1 UnsatisfiedLinkError

**问题**: 启动应用时出现 `UnsatisfiedLinkError`

**解决方案**:
1. 确认 `.so` 文件在正确的 jniLibs 路径下
2. 确认 ABI 匹配 (arm64-v8a)
3. 检查是否所有依赖库都已打包

### 5.2 库体积过大

**问题**: `libzvec_android.so` 体积超过 100MB

**解决方案**:
```bash
# 使用 strip 移除调试符号
$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip \
    android/libs/arm64-v8a/libzvec_android.so
```

### 5.3 内存不足

**问题**: 大量向量查询时出现 OOM

**解决方案**:
- 减少单次批量操作的数据量
- 在 AndroidManifest.xml 中启用 largeHeap:
  ```xml
  <application android:largeHeap="true" ... >
  ```

---

## 六、调试技巧

### 6.1 查看 Native 日志

```bash
# 过滤 Zvec JNI 日志
adb logcat -s ZvecJNI:D
```

### 6.2 使用 ADB 测试

```bash
# 将测试二进制文件推送到设备
adb push build-android-arm64-v8a/bin/zvec_test /data/local/tmp/

# 运行测试
adb shell /data/local/tmp/zvec_test
```

---

## 七、完整示例项目结构

```
MyApp/
├── app/
│   ├── src/main/
│   │   ├── java/
│   │   │   ├── com/example/myapp/
│   │   │   │   └── MainActivity.java
│   │   │   └── org/zvec/
│   │   │       ├── Collection.java
│   │   │       ├── SearchResult.java
│   │   │       └── ZvecException.java
│   │   ├── jniLibs/
│   │   │   └── arm64-v8a/
│   │   │       └── libzvec_android.so
│   │   └── AndroidManifest.xml
│   └── build.gradle
└── build.gradle
```

---

**文档版本**: 1.0  
**创建日期**: 2026-02-09  
**作者**: AI Assistant
