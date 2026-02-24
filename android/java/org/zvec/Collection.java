/**
 * Zvec - 轻量级向量数据库 Android SDK
 *
 * Copyright 2025-present the zvec project
 * Licensed under the Apache License, Version 2.0
 */
package org.zvec;


import java.io.Closeable;
import java.util.ArrayList;
import java.util.List;

/**
 * Collection 是 Zvec 向量数据库的核心类，用于存储和检索向量数据。
 * 
 * <p>使用示例:
 * <pre>{@code
 * // 创建一个新的 Collection
 * try (Collection collection = Collection.createAndOpen(
 *         context.getFilesDir() + "/my_vectors",
 *         "my_collection",
 *         "embedding",
 *         128)) {
 *     
 *     // 插入向量
 *     float[] vector = new float[128];
 *     // ... 填充向量数据
 *     collection.insert("doc_001", vector);
 *     
 *     // 优化索引
 *     collection.optimize();
 *     
 *     // 查询相似向量
 *     List<SearchResult> results = collection.query(queryVector, 10);
 *     for (SearchResult result : results) {
 *         Log.d("Zvec", "Found: " + result.getId() + ", score: " + result.getScore());
 *     }
 * }
 * }</pre>
 */
public class Collection implements Closeable {
    
    static {
        System.loadLibrary("zvec_android");
    }
    
    private long mNativeHandle;
    private final String mPath;
    private final String mVectorName;
    private volatile boolean mClosed = false;
    
    /**
     * 私有构造函数
     */
    private Collection(long handle, String path, String vectorName) {
        this.mNativeHandle = handle;
        this.mPath = path;
        this.mVectorName = vectorName;
    }
    
    /**
     * 创建并打开一个新的 Collection
     * 
     * @param path 数据库存储路径
     * @param name Collection 名称
     * @param vectorName 向量字段名称
     * @param dimension 向量维度
     * @return Collection 实例
     * @throws ZvecException 如果创建失败
     */

    public static Collection createAndOpen(
            String path,
            String name,
            String vectorName,
            int dimension) throws ZvecException {
        
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path cannot be null or empty");
        }
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("name cannot be null or empty");
        }
        if (vectorName == null || vectorName.isEmpty()) {
            throw new IllegalArgumentException("vectorName cannot be null or empty");
        }
        if (dimension <= 0) {
            throw new IllegalArgumentException("dimension must be positive");
        }
        
        long handle = nativeCreateAndOpen(path, name, vectorName, dimension);
        if (handle == 0) {
            throw new ZvecException("Failed to create collection");
        }
        
        return new Collection(handle, path, vectorName);
    }
    
    /**
     * 打开一个已存在的 Collection
     * 
     * @param path 数据库存储路径
     * @return Collection 实例
     * @throws ZvecException 如果打开失败
     */

    public static Collection open(String path) throws ZvecException {
        return open(path, "embedding");
    }
    
    /**
     * 打开一个已存在的 Collection
     * 
     * @param path 数据库存储路径
     * @param vectorName 向量字段名称
     * @return Collection 实例
     * @throws ZvecException 如果打开失败
     */

    public static Collection open(String path, String vectorName) 
            throws ZvecException {
        
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path cannot be null or empty");
        }
        
        long handle = nativeOpen(path);
        if (handle == 0) {
            throw new ZvecException("Failed to open collection");
        }
        
        return new Collection(handle, path, vectorName);
    }
    
    /**
     * 插入一个文档
     * 
     * @param id 文档唯一 ID
     * @param vector 向量数据
     * @throws ZvecException 如果插入失败
     */
    public void insert(String id, float[] vector) throws ZvecException {
        checkNotClosed();
        
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("id cannot be null or empty");
        }
        if (vector == null || vector.length == 0) {
            throw new IllegalArgumentException("vector cannot be null or empty");
        }
        
        boolean success = nativeInsert(mNativeHandle, id, mVectorName, vector);
        if (!success) {
            throw new ZvecException("Failed to insert document: " + id);
        }
    }
    
    /**
     * 批量插入文档
     * 
     * @param ids 文档 ID 列表
     * @param vectors 向量数据列表
     * @throws ZvecException 如果插入失败
     */
    public void insertBatch(List<String> ids, List<float[]> vectors) 
            throws ZvecException {
        
        if (ids.size() != vectors.size()) {
            throw new IllegalArgumentException("ids and vectors must have the same size");
        }
        
        for (int i = 0; i < ids.size(); i++) {
            insert(ids.get(i), vectors.get(i));
        }
    }
    
    /**
     * 向量相似性查询
     * 
     * @param queryVector 查询向量
     * @param topk 返回最相似的 k 个结果
     * @return 查询结果列表
     * @throws ZvecException 如果查询失败
     */

    public List<SearchResult> query(float[] queryVector, int topk) 
            throws ZvecException {
        
        checkNotClosed();
        
        if (queryVector == null || queryVector.length == 0) {
            throw new IllegalArgumentException("queryVector cannot be null or empty");
        }
        if (topk <= 0) {
            throw new IllegalArgumentException("topk must be positive");
        }
        
        String[] results = nativeQuery(mNativeHandle, mVectorName, queryVector, topk);
        
        List<SearchResult> searchResults = new ArrayList<>();
        if (results != null) {
            for (String result : results) {
                // 解析结果格式: "id:score"
                String[] parts = result.split(":");
                if (parts.length >= 2) {
                    String id = parts[0];
                    float score = Float.parseFloat(parts[1]);
                    searchResults.add(new SearchResult(id, score));
                }
            }
        }
        
        return searchResults;
    }
    
    /**
     * 删除文档
     * 
     * @param id 文档 ID
     * @throws ZvecException 如果删除失败
     */
    public void delete(String id) throws ZvecException {
        checkNotClosed();
        
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("id cannot be null or empty");
        }
        
        boolean success = nativeDelete(mNativeHandle, id);
        if (!success) {
            throw new ZvecException("Failed to delete document: " + id);
        }
    }
    
    /**
     * 优化 Collection (构建/更新索引)
     * 
     * <p>插入大量数据后调用此方法可以提高查询性能
     * 
     * @throws ZvecException 如果优化失败
     */
    public void optimize() throws ZvecException {
        checkNotClosed();
        
        boolean success = nativeOptimize(mNativeHandle);
        if (!success) {
            throw new ZvecException("Failed to optimize collection");
        }
    }
    
    /**
     * 将数据刷新到磁盘
     * 
     * @throws ZvecException 如果刷新失败
     */
    public void flush() throws ZvecException {
        checkNotClosed();
        
        boolean success = nativeFlush(mNativeHandle);
        if (!success) {
            throw new ZvecException("Failed to flush collection");
        }
    }
    
    /**
     * 获取数据库路径
     */
    
    public String getPath() {
        return mPath;
    }
    
    /**
     * 检查 Collection 是否已关闭
     */
    public boolean isClosed() {
        return mClosed;
    }
    
    /**
     * 关闭 Collection 并释放资源
     */
    @Override
    public void close() {
        if (!mClosed) {
            synchronized (this) {
                if (!mClosed) {
                    mClosed = true;
                    if (mNativeHandle != 0) {
                        nativeDestroy(mNativeHandle);
                        mNativeHandle = 0;
                    }
                }
            }
        }
    }
    
    @Override
    protected void finalize() throws Throwable {
        try {
            close();
        } finally {
            super.finalize();
        }
    }
    
    private void checkNotClosed() {
        if (mClosed) {
            throw new IllegalStateException("Collection is closed");
        }
    }
    
    // ============================================================
    // Native 方法声明
    // ============================================================
    
    private static native long nativeCreateAndOpen(
            String path, String name, String vectorName, int dimension);
    
    private static native long nativeOpen(String path);
    
    private static native void nativeDestroy(long handle);
    
    private static native boolean nativeInsert(
            long handle, String docId, String vectorName, float[] vector);
    
    private static native String[] nativeQuery(
            long handle, String vectorName, float[] queryVector, int topk);
    
    private static native boolean nativeOptimize(long handle);
    
    private static native boolean nativeFlush(long handle);
    
    private static native boolean nativeDelete(long handle, String docId);
}
