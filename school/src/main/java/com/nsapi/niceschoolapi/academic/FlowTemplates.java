package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class FlowTemplates {
    public record Stage(String role,boolean all,int hours,String condition) {}
    public record Definition(String kind,int version,List<Stage> steps) {}
    public static final Set<String> TEACHING=Set.of("MOVE","CANCEL_LESSON","MAKEUP","ROOM");
    public static final Set<String> PERMITS=Set.of("SPECIAL","CROSS","EXTRA");
    public static final Set<String> CLASSIC=Set.of("TRANSFER","SUSPEND","RESUME","WAIVER","DEFER");
    private static final Map<String,List<String>> DEFAULTS=Map.ofEntries(
            Map.entry("TRANSFER",List.of("FACULTY","RECEIVING","REGISTRAR")),
            Map.entry("SUSPEND",List.of("ADVISER","FACULTY","REGISTRAR")),
            Map.entry("RESUME",List.of("FACULTY","REGISTRAR")),
            Map.entry("WAIVER",List.of("INSTRUCTOR","FACULTY","REGISTRAR")),
            Map.entry("DEFER",List.of("FACULTY","REGISTRAR")),
            Map.entry("GRADE",List.of("INSTRUCTOR","FACULTY","REGISTRAR")),
            Map.entry("SPECIAL",List.of("FACULTY","REGISTRAR")),
            Map.entry("CROSS",List.of("FACULTY","REGISTRAR")),
            Map.entry("EXTRA",List.of("FACULTY","REGISTRAR")),
            Map.entry("RECONSIDER",List.of("FACULTY","REGISTRAR")),
            Map.entry("DELAY",List.of("FACULTY","REGISTRAR")),
            Map.entry("ROOM",List.of("REGISTRAR")),
            Map.entry("CANCEL_LESSON",List.of("REGISTRAR")),
            Map.entry("MOVE",List.of("REGISTRAR")),
            Map.entry("MAKEUP",List.of("REGISTRAR")));
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final TermService terms;
    public FlowTemplates(JdbcTemplate db,ObjectMapper json,TermService terms) {
        this.db=db;this.json=json;this.terms=terms;
    }

    String encode(Object value) {
        try {return json.writeValueAsString(value);}
        catch (JsonProcessingException e) {throw new IllegalStateException("流程数据编码失败",e);}
    }

    <T> T decode(String raw,Class<T> type) {
        try {return json.readValue(raw,type);}
        catch (JsonProcessingException e) {throw new IllegalStateException("流程记录无法读取",e);}
    }

    public static List<String> original(String kind) { return DEFAULTS.get(kind); }
    public static boolean supported(String kind) {return kind!=null && DEFAULTS.containsKey(kind);}

    public Definition current(String kind) {
        require(supported(kind),"未知事项");
        var found=db.queryForList("select steps_json from wf_template where kind=? order by version desc limit 1",
                String.class,kind);
        return found.isEmpty()?new Definition(kind,0,original(kind).stream()
                .map(role->new Stage(role,false,48,"ALWAYS")).toList()):decode(found.get(0),Definition.class);
    }

    public List<Definition> list() {
        return DEFAULTS.keySet().stream().sorted().map(this::current).toList();
    }

    @Transactional
    public void publish(Definition template,String actor) {
        terms.forChange();
        String kind=template.kind();
        require(template.version()==current(kind).version(),"流程已被修改，请刷新");
        var stages=template.steps();
        require(stages!=null && !stages.isEmpty() && stages.size()<=5,"请选择 1 至 5 个节点");
        Set<String> used=new HashSet<>();
        for (var step:stages) {
            require(step!=null && step.role()!=null && used.add(step.role()) && step.hours()>=1 && step.hours()<=720
                    && step.condition()!=null && Set.of("ALWAYS","HIGH_CREDIT","CROSS_DEPT").contains(step.condition()),"节点重复或时限、条件不正确");
            require(Set.of("REGISTRAR","FACULTY","ADVISER").contains(step.role())
                    || original(kind).contains(step.role()),"审批角色不适用");
            if (CLASSIC.contains(kind)) require(!step.all() && step.hours()==48 && step.condition().equals("ALWAYS"),
                    "原学籍流程仅支持顺序节点");
            if (TEACHING.contains(kind)) require(!kind.equals("ROOM") || step.role().equals("REGISTRAR"),"借用教室由教务处审批");
            if (!step.condition().equals("ALWAYS")) require(PERMITS.contains(kind),"条件分支仅用于选课申请");
        }
        var required=stages.stream().filter(step->step.condition().equals("ALWAYS")).map(Stage::role).toList();
        require(required.containsAll(original(kind)) && stages.get(stages.size()-1).role().equals("REGISTRAR"),
                "不能移除必要审批，教务处必须终审");
        if ("GRADE".equals(kind)) require(stages.get(0).role().equals("INSTRUCTOR"),"成绩复查须先由任课教师确认");
        if ("TRANSFER".equals(kind)) require(required.indexOf("FACULTY")<required.indexOf("RECEIVING"),"转专业须先由原学院审核");
        int version=template.version()+1;
        db.update("insert into wf_template(kind,version,steps_json,author) values(?,?,?,?)",kind,version,
                encode(new Definition(kind,version,stages)),actor);
    }
}
