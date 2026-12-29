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
    @Resource private SelectCourseMapper selectCourseMapper;
    @Resource private org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate db;

    //查询开设课程
    @Override
    public List<SelectCourseVo> sel(SelectCourseVo selectCourseVo) {
        List<SelectCourseVo> page=selectCourseMapper.sel(selectCourseVo);
        if (page.isEmpty()) return page;
        var times=new java.util.HashMap<Integer, List<SelectCourseVo.Meeting>>();
        db.query("""
                select tcid,wid,schid,room,first_week,last_week,parity from academic_slot
                where tcid in (:ids) and task_id is not null and is_del=0 order by wid,schid
                """,java.util.Map.of("ids",page.stream().map(SelectCourseVo::getTcid).toList()),r->{
            times.computeIfAbsent(r.getInt(1), k -> new java.util.ArrayList<>()).add(
                    new SelectCourseVo.Meeting(r.getInt(2),r.getInt(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7)));
        });
        page.forEach(row->row.setMeetings(times.getOrDefault(row.getTcid(), List.of())));
        return page;
    }
//查询课程类型
    @Override
    public List<CourseTypeDB> selType() {
        return selectCourseMapper.selType();
    }
}
