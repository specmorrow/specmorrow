package com.specmorrow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration;
import org.springframework.modulith.Modulithic;

@Modulithic
@SpringBootApplication
public class SpecmorrowApplication {

    public static void main(final String[] args) {
        if (isInit(args)) {
            new SpringApplicationBuilder(
                            DataSourceAutoConfiguration.class, LiquibaseAutoConfiguration.class)
                    .profiles("init")
                    .run(args);
        } else {
            SpringApplication.run(SpecmorrowApplication.class, args);
        }
    }

    static boolean isInit(final String[] args) {
        return args.length == 1 && "init".equals(args[0]);
    }
}
