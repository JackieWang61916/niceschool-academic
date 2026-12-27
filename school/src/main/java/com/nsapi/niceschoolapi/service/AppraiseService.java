package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.EvaluateListDB;
import com.nsapi.niceschoolapi.entity.SelEvRecardVO;

import java.util.List;

public interface AppraiseService {
    List<SelEvRecardVO> findAllTch(String stuid);
    List<EvaluateListDB> findAllTM();
    boolean alreadyEvaluated(String stuid, String tchid);
    boolean submit(String stuid, String tchid, Integer score);
    boolean submit(String stuid, String tchid, Integer score, Integer termId);
    int deleteOneEv(Integer elid);
    int editOneEv(EvaluateListDB question);
    int addOneEv(EvaluateListDB question);
}
