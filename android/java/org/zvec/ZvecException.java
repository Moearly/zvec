/**
 * Zvec - 轻量级向量数据库 Android SDK
 *
 * Copyright 2025-present the zvec project
 * Licensed under the Apache License, Version 2.0
 */
package org.zvec;

/**
 * Zvec 异常类
 * 
 * <p>当 Zvec 操作失败时抛出此异常
 */
public class ZvecException extends Exception {
    
    /**
     * 构造函数
     * 
     * @param message 错误信息
     */
    public ZvecException(String message) {
        super(message);
    }
    
    /**
     * 构造函数
     * 
     * @param message 错误信息
     * @param cause 原因
     */
    public ZvecException(String message, Throwable cause) {
        super(message, cause);
    }
}
