package com.nsapi.niceschoolapi.academic;

import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@EnableScheduling
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="school.workflow-reminders",matchIfMissing=true)
public class WorkflowReminders {
    private final WorkflowService service;
    public WorkflowReminders(WorkflowService service) { this.service=service; }

    @Scheduled(fixedDelay=300000,initialDelay=60000)
    public void check() { service.overdue(); }
}
