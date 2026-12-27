package com.nsapi.niceschoolapi.common.exception;

import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.AuthorizationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class AuthorizationErrorHandler {
    @ExceptionHandler(WorkflowException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ResponseEntity rejected(WorkflowException error) {
        return ResponseEntity.failure(error.getMessage());
    }

    @ExceptionHandler(AuthorizationException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ResponseEntity accessDenied() {
        return ResponseEntity.failure("无权执行此操作");
    }
}
