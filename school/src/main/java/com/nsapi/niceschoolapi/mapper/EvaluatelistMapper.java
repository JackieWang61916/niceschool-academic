package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.EvaluatelistinfoDB;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


@Mapper
public interface EvaluatelistMapper {
    List<EvaluatelistinfoDB> findAllEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
    int deleteEvaluatelists(Integer eId);
    int addEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
    int editEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
}
