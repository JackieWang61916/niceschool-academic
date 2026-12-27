package com.nsapi.niceschoolapi.common.exception;

/** A business rule that should be shown to the operator and rolls back the transaction. */
public class WorkflowException extends RuntimeException {
    public WorkflowException(String message) { super(message); }
    public static void require(boolean satisfied, String message) {
        if (!satisfied) throw new WorkflowException(message);
    }
}
