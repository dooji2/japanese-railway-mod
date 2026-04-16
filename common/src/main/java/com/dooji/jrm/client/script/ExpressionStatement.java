package com.dooji.jrm.client.script;

public class ExpressionStatement implements ScriptStatement {
    private final ScriptExpression expression;

    public ExpressionStatement(ScriptExpression expression) {
        this.expression = expression;
    }

    @Override
    public void execute(ScriptExecution execution) {
        expression.evaluate(execution);
    }
}
