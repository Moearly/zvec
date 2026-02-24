/**
 * Zvec - 轻量级向量数据库 Android SDK
 *
 * Copyright 2025-present the zvec project
 * Licensed under the Apache License, Version 2.0
 */
package org.zvec;

/**
 * 向量搜索结果
 */
public class SearchResult {
    
    private final String mId;
    private final float mScore;
    
    /**
     * 构造函数
     * 
     * @param id 文档 ID
     * @param score 相似度分数 (越高越相似)
     */
    public SearchResult(String id, float score) {
        this.mId = id;
        this.mScore = score;
    }
    
    /**
     * 获取文档 ID
     */
    public String getId() {
        return mId;
    }
    
    /**
     * 获取相似度分数
     * 
     * <p>分数越高表示与查询向量越相似
     */
    public float getScore() {
        return mScore;
    }
    
    @Override
    public String toString() {
        return "SearchResult{" +
                "id='" + mId + '\'' +
                ", score=" + mScore +
                '}';
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SearchResult that = (SearchResult) o;
        return Float.compare(that.mScore, mScore) == 0 &&
                mId.equals(that.mId);
    }
    
    @Override
    public int hashCode() {
        int result = mId.hashCode();
        result = 31 * result + Float.floatToIntBits(mScore);
        return result;
    }
}
