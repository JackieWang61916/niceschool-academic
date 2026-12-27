package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.EvaluateListDB;
import com.nsapi.niceschoolapi.entity.SelEvRecardVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.sql.Date;
import java.util.List;

@Mapper
public interface AppraiseMapper {
    List<SelEvRecardVO> findAllTch(@Param("stuid") String stuid);
    Integer eligibleTeacherId(@Param("stuid") String stuid, @Param("tchid") String tchid);
    Integer lockTeacher(@Param("tid") int tid, @Param("tchid") String tchid);
    List<EvaluateListDB> findAllTM();
    int questionCount();
    int recordCount(@Param("stuid") String stuid, @Param("tchid") String tchid);
    int insertRecord(@Param("stuid") String stuid, @Param("tchid") String tchid, @Param("score") int score);
    int updateTotal(@Param("tid") int tid, @Param("score") int score,
                    @Param("date") Date date, @Param("semester") int semester);
    int insertTotal(@Param("tid") int tid, @Param("score") int score,
                    @Param("date") Date date, @Param("semester") int semester);
    int deleteOneEv(@Param("elid") Integer elid);
    int editOneEv(EvaluateListDB question);
    int addOneEv(EvaluateListDB question);
}
