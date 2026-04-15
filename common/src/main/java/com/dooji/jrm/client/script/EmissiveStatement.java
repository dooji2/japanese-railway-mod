package com.dooji.jrm.client.script;

public class EmissiveStatement implements ScriptStatement {
    private final String pattern;
    private final ScriptExpression value;
    private final Integer color;

    public EmissiveStatement(String pattern, ScriptExpression value, Integer color) {
        this.pattern = pattern;
        this.value = value;
        this.color = color;
    }

    @Override
    public void execute(ScriptExecution execution) {
        execution.emissive(pattern, value.evaluate(execution).asNumber(), color);
    }
}
