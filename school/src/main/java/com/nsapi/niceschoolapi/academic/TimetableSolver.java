package com.nsapi.niceschoolapi.academic;

import com.google.ortools.Loader;
import com.google.ortools.sat.*;
import com.nsapi.niceschoolapi.academic.TeachingPlan.*;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

/** Computes previews outside a write transaction. Publishing always rechecks the live timetable. */
@Component
public class TimetableSolver {
    public record Exclusion(int teacher,int day,int from,int to) {}
    public record Options(int term,List<Integer> taskIds,int days,int first,int last,int seconds,List<Exclusion> excluded) {}
    public record Proposal(String status,List<Placement> placements,List<String> issues,int candidates,
                           long elapsedMs,long penalty,int preferred,int requested,int utilization) {}
    private record Cell(String resource,int day,int period) {}
    private record Daily(int group,int day) {}
    private record Candidate(Task task,Room room,Meeting slot,BoolVar selected) {}
    private static final int MAX_CANDIDATES=18000;
    private final Semaphore capacity=new Semaphore(1);

    public Proposal preview(Options options,List<Task> tasks,List<Room> rooms,List<Block> busy) {
        require(capacity.tryAcquire(),"已有排课任务正在求解，请稍后重试");
        try {
            Loader.loadNativeLibraries();
            return solve(options,tasks,rooms,busy);
        } catch (LinkageError error) {
            throw new WorkflowException("无法加载排课求解器，请检查构建平台及本机运行库");
        } finally { capacity.release(); }
    }

    private Proposal solve(Options o,List<Task> tasks,List<Room> rooms,List<Block> busy) {
        final long started=System.nanoTime();
        require(o.taskIds()!=null && !o.taskIds().isEmpty() && o.taskIds().size()<=40,"每批请选择 1 至 40 个待排任务");
        require(o.days()>=5 && o.days()<=7 && o.first()>0 && o.last()>=o.first() && o.last()<=12
                && o.seconds()>=1 && o.seconds()<=15,"星期、时段或求解时长超出限制");
        var excluded=Optional.ofNullable(o.excluded()).orElse(List.of());
        require(excluded.size()<=150 && excluded.stream().allMatch(x -> x!=null && x.teacher()>0 && x.day()>0
                && x.day()<=7 && x.from()>=1 && x.from()<=x.to() && x.to()<=12),"请核对教师不可排时段");
        var target=tasks.stream().filter(t->o.taskIds().contains(t.id()) && t.request().term()==o.term()
                && t.section()==null).sorted(Comparator.comparingInt(Task::id)).toList();
        require(target.size()==o.taskIds().size(),"任务不在当前学期、已发布或重复选择");
        var model=new CpModel();
        var objective=LinearExpr.newBuilder();
        var collisions=new HashMap<Cell,List<Candidate>>();
        var groups=new HashMap<Daily,List<Candidate>>();
        var variables=new LinkedHashMap<Task,List<Candidate>>();
        var assumptions=new HashMap<Integer,Task>();
        var issues=new ArrayList<String>();
        int size=0;
        for (var task:target) {
            Request q=task.request();
            var suitable=rooms.stream().filter(r->r.enabled() && r.type().equals(q.roomType())
                    && r.capacity()>=q.capacity()).toList();
            if (suitable.isEmpty()) {
                issues.add(label(task)+"缺少至少 "+q.capacity()+" 座的"+q.roomType());
                continue;
            }
            Map<Integer,List<Literal>> dayVars=new HashMap<>();
            List<Candidate> all=new ArrayList<>();
            variables.put(task,all);
            for (int d=1;d<=o.days();d++) for (int p=o.first();p+q.span()-1<=o.last();p++) {
                if (unavailable(q,d,p,excluded)) continue;
                for (var room:suitable) {
                    var slot=new Meeting(d,p,room.name());
                    if (blocked(q,slot,busy)) continue;
                    require(++size<=MAX_CANDIDATES,"可选安排超过 18000 种，请减少选中任务或缩短时段范围");
                    var x=model.newBoolVar("m"+size);
                    var value=new Candidate(task,room,slot,x);
                    all.add(value);
                    dayVars.computeIfAbsent(d,day->new ArrayList<>()).add(x);
                    groups.computeIfAbsent(new Daily(q.classid(),d),k->new ArrayList<>()).add(value);
                    for (int i=0;i<q.span();i++) {
                        for (String resource:List.of("T"+q.tid(),"C"+q.classid(),"R"+room.name()))
                            collisions.computeIfAbsent(new Cell(resource,d,p+i),k->new ArrayList<>()).add(value);
                    }
                    int cost=(q.preferredDay()!=null && d!=q.preferredDay()?25:0) + (d>5?20:0)
                            + (p+q.span()-1>8?15:0) + Math.min(12,(room.capacity()-q.capacity())/10);
                    objective.addTerm(x,cost);
                }
            }
            if (dayVars.size()<q.frequency()) {
                issues.add(label(task)+"仅有 "+dayVars.size()+" 天能安排连续 "+q.span()+" 节课，需要 "+q.frequency()+" 天");
                continue;
            }
            dayVars.values().forEach(model::addAtMostOne);
            var selected=model.newBoolVar("task"+task.id());
            assumptions.put(selected.getIndex(),task);
            model.addAssumption(selected);
            model.addEquality(LinearExpr.sum(all.stream().map(Candidate::selected).toArray(BoolVar[]::new)),q.frequency())
                    .onlyEnforceIf(selected);
        }
        if (!issues.isEmpty()) return failure("INFEASIBLE",issues,size,started);

        for (var candidates:collisions.values()) enforceMeetings(model,candidates);
        balance(model,objective,groups,busy,rooms);
        model.minimize(objective);
        var solver=new CpSolver();
        solver.getParameters().setNumSearchWorkers(1).setRandomSeed(17).setMaxTimeInSeconds(o.seconds());
        var status=solver.solve(model);
        if (status!=CpSolverStatus.OPTIMAL && status!=CpSolverStatus.FEASIBLE) {
            if (status==CpSolverStatus.INFEASIBLE) {
                String conflicts=solver.sufficientAssumptionsForInfeasibility().stream()
                        .map(assumptions::get).filter(Objects::nonNull).map(TimetableSolver::label)
                        .collect(Collectors.joining("、"));
                issues.add("以下任务的教师、教室或班级时段无法同时满足。"+conflicts+" 请扩大时段或增加可用教室。");
            } else issues.add("本次时限内未得到完整课表，请缩小任务范围或提高时限。");
            return failure(status.name(),issues,size,started);
        }

        List<Placement> result=new ArrayList<>();
        int preferred=0,requested=0,seats=0,used=0;
        for (var entry:variables.entrySet()) {
            var task=entry.getKey();
            var q=task.request();
            List<Meeting> meetings=new ArrayList<>();
            for (var v:entry.getValue()) if (solver.booleanValue(v.selected())) {
                meetings.add(v.slot());
                seats+=v.room().capacity();
                used+=q.capacity();
            }
            if (q.preferredDay()!=null) {
                requested++;
                if (meetings.stream().anyMatch(m->m.day()==q.preferredDay())) preferred++;
            }
            result.add(new Placement(task.id(),task.revision(),meetings));
        }
        return new Proposal(status.name(),result,List.of(),size,(System.nanoTime()-started)/1_000_000,
                Math.round(solver.objectiveValue()),preferred,requested,(int)Math.round(100d*used/seats));
    }

    private static String label(Task task) { return "#"+task.id()+"《"+task.course()+"》"; }
    private static Proposal failure(String status,List<String> problems,int size,long start) {
        return new Proposal(status,List.of(),problems,size,(System.nanoTime()-start)/1_000_000,0,0,0,0);
    }

    private static boolean unavailable(Request q,int day,int period,List<Exclusion> exclusions) {
        return exclusions.stream().anyMatch(e->e.teacher()==q.tid() && e.day()==day
                && period<=e.to() && period+q.span()>e.from());
    }

    private static boolean blocked(Request q,Meeting slot,List<Block> busy) {
        return busy.stream().anyMatch(b->TeachingPlan.hits(q,slot,b)
                && (b.tid()==q.tid() || b.classid()==q.classid() || slot.room().equalsIgnoreCase(b.room())));
    }

    /** Deduplicate weeks with identical occupancy before adding hard resource constraints. */
    private static void enforceMeetings(CpModel model,List<Candidate> candidates) {
        if (candidates.size()<2) return;
        Set<BitSet> distinct=new HashSet<>();
        for (int week=1;week<=32;week++) {
            BitSet mask=new BitSet(candidates.size());
            for (int i=0;i<candidates.size();i++) {
                var q=candidates.get(i).task().request();
                if (week>=q.firstWeek() && week<=q.lastWeek() && (q.parity()==0 || q.parity()%2==week%2)) mask.set(i);
            }
            if (mask.cardinality()>1 && distinct.add(mask))
                model.addAtMostOne(mask.stream().mapToObj(i->candidates.get(i).selected()).toArray(Literal[]::new));
        }
    }

    /** A low daily peak, short first-to-last span and fewer distinct campuses reduce avoidable travel and gaps. */
    private static void balance(CpModel model,LinearExprBuilder score,Map<Daily,List<Candidate>> groups,
                                List<Block> busy,List<Room> rooms) {
        Map<Integer,IntVar> peaks=new HashMap<>();
        Map<String,String> campus=new HashMap<>();
        for (Room room:rooms) campus.put(room.name(),room.campus());
        groups.forEach((key,options)->{
            var peak=peaks.computeIfAbsent(key.group(),g->model.newIntVar(0,1000,"peak"+g));
            var first=model.newIntVar(1,12,"first");
            var last=model.newIntVar(1,12,"last");
            model.addGreaterOrEqual(last,first);
            var total=LinearExpr.newBuilder();
            var used=new HashMap<String,BoolVar>();
            for (var b:busy) if (b.classid()==key.group() && b.day()==key.day()) {
                model.addLessOrEqual(first,b.period());
                model.addGreaterOrEqual(last,b.period());
                total.add(1);
                if (campus.containsKey(b.room()))
                    model.addEquality(used.computeIfAbsent(campus.get(b.room()),c->model.newBoolVar("site")),1);
            }
            for (var v:options) {
                model.addLessOrEqual(first,v.slot().period()).onlyEnforceIf(v.selected());
                model.addGreaterOrEqual(last,v.slot().period()+v.task().request().span()-1).onlyEnforceIf(v.selected());
                total.addTerm(v.selected(),v.task().request().span());
                var site=used.computeIfAbsent(v.room().campus(),c->model.newBoolVar("site"));
                model.addImplication(v.selected(),site);
            }
            model.addGreaterOrEqual(peak,total);
            score.addTerm(last,3).addTerm(first,-3);
            used.values().forEach(v->score.addTerm(v,7));
        });
        peaks.values().forEach(peak->score.addTerm(peak,8));
    }
}
