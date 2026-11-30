package com.example.core.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class WorkflowLock {

    private final JdbcTemplate jdbc;

    public WorkflowLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockRegistration() {
        lock("ORDER_REGISTRATION");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockBilling() {
        lock("BILLING");
    }

    private void lock(String name) {
        jdbc.queryForObject("select name from workflow_locks where name = ? for update", String.class, name);
    }
}
