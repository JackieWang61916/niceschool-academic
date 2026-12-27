package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.EvaluatelistinfoDB;
import com.nsapi.niceschoolapi.mapper.EvaluatelistMapper;
import com.nsapi.niceschoolapi.service.EvaluatelistService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.util.List;


@Service
@Transactional
public class EvaluatelistServiceImpl implements EvaluatelistService {
    @Resource
    private EvaluatelistMapper evaluatelistMapper;
    @Override
    public List<EvaluatelistinfoDB> findAllEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB) {
        return evaluatelistMapper.findAllEvaluatelists(evaluatelistinfoDB);
    }

    @Override
    public int deleteEvaluatelists(Integer eId) {
        return evaluatelistMapper.deleteEvaluatelists(eId);
    }

    @Resource private com.nsapi.niceschoolapi.service.TermService terms;
    @Override
    public int addEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB) {
        var term = terms.forWork();
        Integer expected = evaluatelistinfoDB.getTermId();
        if (!term.survey() || (expected!=null && expected!=term.id())) return 0;
        return evaluatelistMapper.addEvaluatelists(evaluatelistinfoDB);
    }

    @Override
    public int editEvaluatelists(EvaluatelistinfoDB evaluatelistinfoDB) {
        return evaluatelistMapper.editEvaluatelists(evaluatelistinfoDB);
    }
}
