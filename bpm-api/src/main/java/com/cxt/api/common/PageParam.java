package com.cxt.api.common;

import java.io.Serializable;

/**
 * 分页查询参数，供新增 /api/** 列表接口统一使用。
 *
 * <p>默认值与边界集中定义在此，避免各接口的魔法值。校验通过后调用
 * {@link #normalize()} 得到可直接传给 PageHelper 的规范参数。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public class PageParam implements Serializable {

    /** 序列化版本号 */
    private static final long serialVersionUID = 1L;

    /** 默认页码 */
    public static final int DEFAULT_PAGE_NUM = 1;

    /** 默认每页条数 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 每页最大条数，防止一次性拉取过多数据 */
    public static final int MAX_PAGE_SIZE = 200;

    /** 页码 */
    private Integer pageNum;

    /** 每页条数 */
    private Integer pageSize;

    /**
     * 默认构造函数，使用默认分页值。
     */
    public PageParam() {
        this.pageNum = DEFAULT_PAGE_NUM;
        this.pageSize = DEFAULT_PAGE_SIZE;
    }

    /**
     * 全参构造函数。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     */
    public PageParam(Integer pageNum, Integer pageSize) {
        this.pageNum = pageNum;
        this.pageSize = pageSize;
    }

    /**
     * 校验分页参数是否合法：页码与每页条数均须大于 0，且每页条数不超过上限。
     *
     * @return 合法返回 true，否则返回 false
     */
    public boolean isValid() {
        if (this.pageNum == null || this.pageSize == null) {
            return false;
        }
        if (this.pageNum < DEFAULT_PAGE_NUM || this.pageSize < DEFAULT_PAGE_NUM) {
            return false;
        }
        return this.pageSize <= MAX_PAGE_SIZE;
    }

    /**
     * 归一化：null 值取默认值，非法值不修正（调用方应先校验）。
     *
     * @return 归一化后的当前对象，便于链式调用
     */
    public PageParam normalize() {
        if (this.pageNum == null) {
            this.pageNum = DEFAULT_PAGE_NUM;
        }
        if (this.pageSize == null) {
            this.pageSize = DEFAULT_PAGE_SIZE;
        }
        return this;
    }

    /**
     * 获取页码。
     *
     * @return 页码
     */
    public Integer getPageNum() {
        return pageNum;
    }

    /**
     * 设置页码。
     *
     * @param pageNum 页码
     */
    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    /**
     * 获取每页条数。
     *
     * @return 每页条数
     */
    public Integer getPageSize() {
        return pageSize;
    }

    /**
     * 设置每页条数。
     *
     * @param pageSize 每页条数
     */
    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    @Override
    public String toString() {
        return "PageParam{pageNum=" + pageNum + ", pageSize=" + pageSize + "}";
    }
}
