package com.dooji.jrm.client.script;

public class RotateStatement implements ScriptStatement {
    private final String pattern;
    private final ScriptAxis axis;
    private final ScriptExpression degrees;

    public RotateStatement(String pattern, ScriptAxis axis, ScriptExpression degrees) {
        this.pattern = pattern;
        this.axis = axis;
        this.degrees = degrees;
    }

    @Override
    public void execute(ScriptExecution execution) {
        execution.rotate(pattern, axis, degrees.evaluate(execution).asNumber());
    }
}
