package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.CourseTypeDB;
import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SelectCourseMapper {
    List<SelectCourseVo> sel(SelectCourseVo filter);
    List<CourseTypeDB> selType();
    List<Integer> selectedCourseIds(String login);
    Integer studentId(String login);
    Integer lockStudentId(Integer sid);
    Integer lockCourse(Integer cid);
    Integer lockOpenEdition(Integer cid);
    List<Integer> lockEnrollments(@Param("sid") Integer sid, @Param("cid") Integer cid);
    boolean hasExam(Integer scid);
    boolean hasDraft(Integer scid);
    int addCourse(@Param("sid") Integer sid, @Param("cid") Integer cid, @Param("tcid") Integer tcid, @Param("term") int term);
    int removeCourse(Integer scid);
    int moveCourse(@Param("scid") Integer scid, @Param("cid") Integer cid, @Param("tcid") Integer tcid);
    boolean canEnroll(@Param("cid") Integer cid, @Param("requireTeacher") boolean requireTeacher);
    int refreshSeatCount(Integer cid);
    int refreshSeatCounts(@Param("ids") List<Integer> ids);
}
