package com.nsapi.niceschoolapi;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.engine.VelocityTemplateEngine;
import java.nio.file.Path;
import java.util.Objects;

/** Generates reference sources in target without replacing the maintained business classes. */
public class MysqlGenerator {
    public static void main(String[] args) {
        String url = System.getenv().getOrDefault("DB_URL", "jdbc:mysql://localhost:3306/niceschool_academic");
        String username = System.getenv().getOrDefault("DB_USERNAME", "root");
        String password = Objects.requireNonNull(System.getenv("DB_PASSWORD"), "请设置 DB_PASSWORD");
        FastAutoGenerator.create(url, username, password)
                .globalConfig(builder -> builder.author("cusn-cmh").disableOpenDir()
                        .outputDir(Path.of("target", "generator-preview").toAbsolutePath().toString()))
                .packageConfig(builder -> builder.parent("com.nsapi.niceschoolapi"))
                .strategyConfig(builder -> builder.addInclude("sys_role", "sys_user")
                        .serviceBuilder().formatServiceFileName("%sService"))
                .templateEngine(new VelocityTemplateEngine())
                .execute();
    }
}
