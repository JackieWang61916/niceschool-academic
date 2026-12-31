package com.nsapi.niceschoolapi.academic;

import com.google.ortools.Loader;
import com.google.ortools.sat.*;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.Semaphore;
import static com.nsapi.niceschoolapi.academic.StudyOptions.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Component
public class PersonalPlanSolver {
    public record Preferences(BigDecimal credits,int daily,boolean noEarly,boolean fridayFree) {
        void validate() {
            require(Academics.amount(credits,100,"目标学分").signum()>0 && daily>=1 && daily<=12,"请核对目标学分和每日节数");
        }
    }
    public record Plan(String title,List<Offer> choices,BigDecimal credits,int mornings,int daysOff,int required) {}
    private record Day(int week,int day) {}
    private final Semaphore permit=new Semaphore(1);

    private static int hundredths(BigDecimal value) { return value.movePointRight(2).intValueExact(); }
    static boolean allowed(Offer offer,Preferences p) {
        return offer.times().stream().noneMatch(m->p.noEarly && m.period()==1 ||
                p.fridayFree && m.day()==5 && m.period()>=6);
    }
    static boolean fits(List<Meeting> occupied,List<Offer> additions,Preferences p) {
        var times=new ArrayList<>(occupied);
        for (var o:additions) {
            if (!allowed(o,p)) return false;
            for (var m:o.times()) {
                if (times.stream().anyMatch(m::overlaps)) return false;
                times.add(m);
            }
        }
        for (int week=1;week<=32;week++) {
            int[] load=new int[8];
            for (var m:times) if (m.occurs(week) && ++load[m.day()]>p.daily) return false;
        }
        return true;
    }

    public List<Plan> solve(Board board,List<Offer> candidates,Preferences preferences) {
        preferences.validate();
        require(candidates.size()<=60,"规划一次最多比较 60 个教学班，请先缩小选课清单");
        require(preferences.credits.min(board.limit()).compareTo(board.current())>0,"目标学分或学期上限已达到");
        require(fits(board.occupied(),List.of(),preferences),"已选课程已超过每日节数，请调整偏好");
        if (candidates.isEmpty()) return List.of();
        require(permit.tryAcquire(),"规划正在计算，请稍后再试");
        try {
            Loader.loadNativeLibraries();
            var result=new ArrayList<Plan>();
            for (int mode=0;mode<3;mode++) {
                var plan=choose(board,candidates,preferences,mode);
                if (plan!=null) result.add(plan);
            }
            return result;
        } catch (LinkageError e) { throw new WorkflowException("本机求解器不可用，请检查部署平台"); }
        finally { permit.release(); }
    }

    private Plan choose(Board board,List<Offer> offers,Preferences p,int mode) {
        var model=new CpModel();
        List<BoolVar> vars=new ArrayList<>();
        var score=LinearExpr.newBuilder();
        var credits=LinearExpr.newBuilder();
        var days=new HashMap<Integer,BoolVar>();
        Map<Day,LinearExprBuilder> load=new HashMap<>();
        var peak=model.newIntVar(0,p.daily,"peak");
        for (var m:board.occupied()) {
            for (int w=m.first();w<=m.last();w++) if (m.occurs(w))
                load.computeIfAbsent(new Day(w,m.day()),k->LinearExpr.newBuilder()).add(1);
            model.addEquality(days.computeIfAbsent(m.day(),k->model.newBoolVar("day"+k)),1);
        }
        for (int i=0;i<offers.size();i++) {
            var o=offers.get(i);
            var x=model.newBoolVar("s"+o.tcid());
            for (int j=0;j<i;j++) if (o.clashes(offers.get(j))) model.addImplication(x,vars.get(j).not());
            vars.add(x);
            int amount=hundredths(o.credits());
            credits.addTerm(x,amount);
            score.addTerm(x,amount*10L+(o.required()?(mode==0?200000:450):o.planned()?120:0));
            if (!allowed(o,p)) model.addEquality(x,0);
            for (var m:o.times()) {
                model.addImplication(x,days.computeIfAbsent(m.day(),k->model.newBoolVar("day"+k)));
                for (int w=m.first();w<=m.last();w++) if (m.occurs(w))
                    load.computeIfAbsent(new Day(w,m.day()),k->LinearExpr.newBuilder()).add(x);
                if (m.period()==1) score.addTerm(x,-60);
            }
        }
        model.addLessOrEqual(credits,hundredths(p.credits.min(board.limit()).subtract(board.current())));
        for (var day:load.values()) model.addGreaterOrEqual(peak,day);
        score.addTerm(peak,mode==1?-350:-5);
        for (var day:days.values()) score.addTerm(day,mode==2?-1300:-10);
        model.addLinearConstraint(LinearExpr.sum(vars.toArray(BoolVar[]::new)),1,20);
        model.maximize(score);
        var solver=new CpSolver();
        solver.getParameters().setNumSearchWorkers(1).setMaxTimeInSeconds(1).setRandomSeed(17);
        var status=solver.solve(model);
        if (status==CpSolverStatus.INFEASIBLE) return null;
        require(status==CpSolverStatus.OPTIMAL || status==CpSolverStatus.FEASIBLE,"本轮未能完成计算，请缩小清单");
        List<Offer> picks=new ArrayList<>();
        for (int i=0;i<offers.size();i++) if (solver.booleanValue(vars.get(i))) picks.add(offers.get(i));
        var all=new ArrayList<>(board.occupied());
        for (var o:picks) all.addAll(o.times());
        return new Plan(List.of("毕业优先","时间均衡","空闲优先").get(mode),picks,
                picks.stream().map(Offer::credits).reduce(board.current(),BigDecimal::add),
                (int)all.stream().filter(m->m.period()==1).count(),
                7-(int)all.stream().map(Meeting::day).distinct().count(),
                (int)picks.stream().filter(Offer::required).count());
    }
}
