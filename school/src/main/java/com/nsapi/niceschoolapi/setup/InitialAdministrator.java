package com.nsapi.niceschoolapi.setup;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

/** Explicit, one-time initialization. Never resets an account on an existing installation. */
@Component
@ConditionalOnProperty(name = "school.bootstrap-admin", havingValue = "true")
public class InitialAdministrator implements ApplicationRunner {
    private final JdbcTemplate db;

    public InitialAdministrator(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        String role = db.queryForObject("select id from sys_role where name=? and del_flag=0 for update",
                String.class, SchoolRoles.ADMIN);
        if (db.queryForObject("select count(*) from sys_user", Long.class) != 0) {
            throw new IllegalStateException("账号表非空，已取消初始化。请关闭 school.bootstrap-admin 后启动。");
        }
        String input = System.getenv("INITIAL_ADMIN_PASSWORD");
        if (input == null || input.isBlank() || input.length() < 12) {
            throw new IllegalStateException("首次初始化需要设置至少 12 位的 INITIAL_ADMIN_PASSWORD");
        }
        char[] password = input.toCharArray();
        try {
            var stored = PasswordStorage.hash(password);
            db.update("insert into sys_user(id,login_name,nick_name,password,salt,locked,del_flag,is_admin,create_date,update_date)"
                    + " values ('initial-admin','admin','教务管理员',?,?,0,0,1,current_timestamp,current_timestamp)",
                    stored.digest(), stored.salt());
            db.update("insert into sys_user_role(user_id, role_id) values ('initial-admin', ?)", role);
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}
