package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.EvaluatelistinfoDB;

import java.util.List;


public interface EvaluatelistService {
    List<EvaluatelistinfoDB> findAllEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
    int deleteEvaluatelists(Integer eId);
    int addEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
    int editEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB);
}
