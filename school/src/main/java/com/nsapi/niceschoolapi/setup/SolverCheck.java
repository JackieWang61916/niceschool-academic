package com.nsapi.niceschoolapi.setup;

import com.google.ortools.Loader;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Deployment probe: also exercises native extraction from an executable Spring Boot jar. */
@Component
@ConditionalOnProperty(name="school.check-solver",havingValue="true")
public class SolverCheck implements ApplicationRunner {
    @Override public void run(ApplicationArguments args) {
        Loader.loadNativeLibraries();
        var model=new CpModel();
        var sample=model.newBoolVar("lecture");
        model.addEquality(sample,1);
        var engine=new CpSolver();
        engine.getParameters().setNumSearchWorkers(1);
        if (engine.solve(model)!=CpSolverStatus.OPTIMAL || !engine.booleanValue(sample))
            throw new IllegalStateException("CP-SAT self-check failed");
        LoggerFactory.getLogger(SolverCheck.class).info("CP-SAT native solver verified");
    }
}
