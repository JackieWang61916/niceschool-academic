package com.nsapi.niceschoolapi.common.config;

public final class SchoolRoles {
    public static final String ADMIN = "管理员";
    public static final String TEACHER = "教师";
    public static final String STUDENT = "学生";

    public static boolean isBuiltIn(String name) {
        return ADMIN.equals(name) || TEACHER.equals(name) || STUDENT.equals(name);
    }

    private SchoolRoles() {}
}
