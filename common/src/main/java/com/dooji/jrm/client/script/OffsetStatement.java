package com.dooji.jrm.client.script;

public class OffsetStatement implements ScriptStatement {
    private final String pattern;
    private final ScriptExpression x;
    private final ScriptExpression y;
    private final ScriptExpression z;

    public OffsetStatement(String pattern, ScriptExpression x, ScriptExpression y, ScriptExpression z) {
        this.pattern = pattern;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void execute(ScriptExecution execution) {
        execution.offset(pattern, x.evaluate(execution).asNumber(), y.evaluate(execution).asNumber(), z.evaluate(execution).asNumber());
    }
}
