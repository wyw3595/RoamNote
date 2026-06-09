package com.convershop.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 缓存失效消息体
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CacheInvalidateMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 需要删除的缓存 key */
    private String cacheKey;
}