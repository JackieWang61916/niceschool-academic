package com.nsapi.niceschoolapi.common.base;

import com.github.pagehelper.PageInfo;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class PageData<T> {

    private Integer code = 0;
    private Long count;
    private List<T> data;
    private String msg = "";
    private String nextCursor;
    private Boolean hasMore;

    public static <T> PageData<T> fromRows(List<T> rows) {
        PageInfo<T> page = new PageInfo<>(rows);
        PageData<T> result = new PageData<>();
        result.setCount(page.getTotal());
        result.setData(page.getList());
        return result;
    }

    public Integer getCode() {
        return code;
    }


    public void setCode(Integer code) {
        this.code = code;
    }

    public Long getCount() {
        return count;
    }

    public void setCount(Long count) {
        this.count = count;
    }

    public List<T> getData() {
        return data;
    }

    public void setData(List<T> data) {
        this.data = data;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public String getNextCursor() {
        return nextCursor;
    }

    public void setNextCursor(String nextCursor) {
        this.nextCursor = nextCursor;
    }

    public Boolean getHasMore() {
        return hasMore;
    }

    public void setHasMore(Boolean hasMore) {
        this.hasMore = hasMore;
    }

    public static <T> PageData<T> fromCursor(java.util.List<T> rows, String nextCursor, boolean hasMore) {
        PageData<T> result = new PageData<>();
        result.setCount(null);
        result.setData(rows);
        result.setNextCursor(nextCursor);
        result.setHasMore(hasMore);
        return result;
    }
}
