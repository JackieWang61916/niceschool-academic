package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.UserService;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Locale;

@Component
class SchoolAccountRegistration {
    private final UserService users;

    SchoolAccountRegistration(UserService users) {
        this.users = users;
    }

    static String formatNumber(String year, int next, int digits) {
        if (year == null || !year.matches("[0-9]{4}")) {
            throw new IllegalArgumentException("年级缺少有效年份");
        }
        String suffix = String.format(Locale.ROOT, "%0" + digits + "d", next);
        if (suffix.length() != digits) {
            throw new IllegalArgumentException("当年可分配编号已用完");
        }
        return year + suffix;
    }

    void create(String roleId, String login, String name, String phone, String password) {
        User user = new User();
        user.setLoginName(login);
        user.setNickName(name);
        user.setTel(phone);
        user.setPassword(password);
        user.setLocked(false);
        user.setAdminUser(true);
        users.saveUser(user, Collections.singleton(roleId));
    }
}
