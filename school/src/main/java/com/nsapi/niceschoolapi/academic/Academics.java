package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Statement;
import java.util.List;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Component
public class Academics {
    private final JdbcTemplate db;

    public Academics(JdbcTemplate db) { this.db = db; }

    public int student(String login) {
        return id("select sid from student where stuid=? and is_del=0", login, "未找到本人学籍");
    }

    public int teacher(String login) {
        return id("select tid from teacher where tchid=? and is_del=0 and tchstate=0", login, "未找到有效教师资料");
    }

    public int id(String sql, Object arg, String message) {
        List<Integer> found = db.queryForList(sql, Integer.class, arg);
        require(found.size()==1, message);
        return found.get(0);
    }

    public int create(String sql, Object... values) {
        var key = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i=0; i<values.length; i++) statement.setObject(i+1, values[i]);
            return statement;
        }, key);
        return key.getKeyList().get(0).values().stream().filter(Number.class::isInstance)
                .map(Number.class::cast).mapToInt(Number::intValue).findFirst()
                .orElseThrow(() -> new WorkflowException("无法获取新记录编号"));
    }

    public static String text(String input, int length, String label) {
        require(input!=null && !input.isBlank() && input.trim().length()<=length, label+"不能为空且不能超过"+length+"字");
        return input.trim();
    }

    public static BigDecimal amount(BigDecimal input, int upper, String label) {
        require(input!=null && input.signum()>=0 && input.compareTo(BigDecimal.valueOf(upper))<=0
                && input.stripTrailingZeros().scale()<=2, label+"范围为 0 至 "+upper+"，最多两位小数");
        return input;
    }

    public record Choice(int id, String name) {}

    public List<Choice> choices(String sql, Object... params) {
        return db.query(sql, (rs,i)->new Choice(rs.getInt(1),rs.getString(2)), params);
    }

    public List<Choice> cohorts() {
        return choices("""
                select g.gid,concat(d.dname,' · ',m.mname,' · ',g.gname) from grade g
                join major m on g.mid=m.mid join department d on d.did=m.did
                where g.is_del=0 and m.is_del=0 and d.is_del=0 order by g.gname desc,m.mname
                """);
    }

    public List<Choice> courses() {
        return choices("""
                select cid,concat(cname,' · ',ccredit,' 学分 · #',cid)
                from course where is_del=0 order by cname,cid
                """);
    }
}
