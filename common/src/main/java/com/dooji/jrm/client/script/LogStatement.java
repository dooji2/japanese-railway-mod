package com.dooji.jrm.client.script;

public class LogStatement implements ScriptStatement {
    private final String message;
    private final ScriptExpression value;

    public LogStatement(String message, ScriptExpression value) {
        this.message = message;
        this.value = value;
    }

    @Override
    public void execute(ScriptExecution execution) {
        if (message != null && value != null) {
            execution.log(message, value.evaluate(execution));
        } else if (message != null) {
            execution.log(message);
        } else if (value != null) {
            execution.log(value.evaluate(execution));
        }
    }
}
