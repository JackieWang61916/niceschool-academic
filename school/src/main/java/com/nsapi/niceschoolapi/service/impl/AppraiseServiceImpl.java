package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.EvaluateListDB;
import com.nsapi.niceschoolapi.entity.SelEvRecardVO;
import com.nsapi.niceschoolapi.mapper.AppraiseMapper;
import com.nsapi.niceschoolapi.service.AppraiseService;
import com.nsapi.niceschoolapi.service.TermService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Service
public class AppraiseServiceImpl implements AppraiseService {
    private final AppraiseMapper mapper;

    private final TermService terms;

    public AppraiseServiceImpl(AppraiseMapper mapper, TermService terms) {
        this.terms = terms;
        this.mapper = mapper;
    }

    @Override
    public List<SelEvRecardVO> findAllTch(String stuid) {
        return mapper.findAllTch(stuid);
    }

    @Override
    public List<EvaluateListDB> findAllTM() {
        return mapper.findAllTM();
    }

    @Override
    public boolean alreadyEvaluated(String stuid, String tchid) {
        return mapper.recordCount(stuid, tchid) > 0;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean submit(String stuid, String tchid, Integer score) {
        return submit(stuid,tchid,score,null);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean submit(String stuid, String tchid, Integer score, Integer termId) {
        if (StringUtils.isBlank(stuid) || StringUtils.isBlank(tchid) || score == null || score % 2 != 0) {
            return false;
        }
        var term = terms.forWork();
        if (!term.survey() || (termId!=null && term.id()!=termId)) return false;
        Integer tid = mapper.eligibleTeacherId(stuid, tchid);
        if (tid == null || mapper.lockTeacher(tid, tchid) == null || alreadyEvaluated(stuid, tchid)) {
            return false;
        }
        int questions = mapper.questionCount();
        if (questions == 0 || score < 2L * questions || score > 10L * questions) {
            return false;
        }
        if (mapper.insertRecord(stuid, tchid, score) != 1) {
            throw new IllegalStateException("教评记录未能保存");
        }

        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        Date date = Date.valueOf(today);
        int month = today.getMonthValue();
        // The existing school calendar uses semester 0 during July and August.
        int semester = month == 1 || month >= 9 ? 1 : (month <= 6 ? 2 : 0);
        int updated = mapper.updateTotal(tid, score, date, semester);
        if (updated > 1) {
            throw new IllegalStateException("本学期存在重复的教师成绩记录");
        }
        if (updated == 0 && mapper.insertTotal(tid, score, date, semester) != 1) {
            throw new IllegalStateException("本学期教师成绩未能保存");
        }
        return true;
    }

    @Override
    public int deleteOneEv(Integer elid) {
        return mapper.deleteOneEv(elid);
    }

    @Override
    public int editOneEv(EvaluateListDB question) {
        return validQuestion(question) ? mapper.editOneEv(question) : 0;
    }

    @Override
    public int addOneEv(EvaluateListDB question) {
        return validQuestion(question) ? mapper.addOneEv(question) : 0;
    }

    private boolean validQuestion(EvaluateListDB question) {
        return question != null && StringUtils.isNotBlank(question.getElcontent())
                && question.getElcontent().length() <= 500;
    }
}
