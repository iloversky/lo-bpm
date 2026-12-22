package com.cxt.api.common;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 新增 /api/** 列表接口的统一分页结果。
 *
 * <p>序列化结构：{"list":[...],"total":100,"pageNum":1,"pageSize":10}。
 * 由 PageHelper 的 {@code PageInfo} 转换而来，避免把 PageInfo 的内部字段直接暴露给前端。</p>
 *
 * @param <T> 列表元素类型
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class PageResult<T> implements Serializable {

    /** 序列化版本号 */
    private static final long serialVersionUID = 1L;

    /** 当前页数据列表 */
    private List<T> list = new ArrayList<T>();

    /** 总记录数 */
    private long total;

    /** 当前页码 */
    private int pageNum;

    /** 每页条数 */
    private int pageSize;

    /**
     * 默认构造函数。
     */
    public PageResult() {
    }

    /**
     * 全参构造函数。
     *
     * @param list     当前页数据
     * @param total    总记录数
     * @param pageNum  当前页码
     * @param pageSize 每页条数
     */
    public PageResult(List<T> list, long total, int pageNum, int pageSize) {
        this.list = list == null ? new ArrayList<T>() : list;
        this.total = total;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
    }

    /**
     * 构造空分页结果，用于异常兜底。
     *
     * @param <T> 列表元素类型
     * @return 空分页结果
     */
    public static <T> PageResult<T> empty() {
        return new PageResult<T>(new ArrayList<T>(), 0L, PageParam.DEFAULT_PAGE_NUM, PageParam.DEFAULT_PAGE_SIZE);
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getPageNum() {
        return pageNum;
    }

    public void setPageNum(int pageNum) {
        this.pageNum = pageNum;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }
}
