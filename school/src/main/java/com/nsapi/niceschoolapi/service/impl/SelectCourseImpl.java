package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.CourseTypeDB;
import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.SelectCourseService;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.List;


@Service
public class SelectCourseImpl implements SelectCourseService {
@Resource
private SelectCourseMapper selectCourseMapper;

    //查询开设课程
    @Override
    public List<SelectCourseVo> sel(SelectCourseVo selectCourseVo) {
        return selectCourseMapper.sel(selectCourseVo);
    }
//查询课程类型
    @Override
    public List<CourseTypeDB> selType() {
        return selectCourseMapper.selType();
    }
}
