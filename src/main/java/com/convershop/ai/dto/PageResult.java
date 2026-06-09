package com.convershop.ai.dto;

import lombok.Data;

/**
 * 分页结果
 */
@Data
public class PageResult<T> {
    private java.util.List<T> records;
    private long total;
    private int page;
    private int size;

    public PageResult() {}

    public PageResult(java.util.List<T> records, long total, int page, int size) {
        this.records = records;
        this.total = total;
        this.page = page;
        this.size = size;
    }
}
