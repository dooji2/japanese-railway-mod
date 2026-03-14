package com.dooji.jrm.client.script;

public class AssignmentStatement implements ScriptStatement {
    private final String name;
    private final ScriptExpression expression;

    public AssignmentStatement(String name, ScriptExpression expression) {
        this.name = name;
        this.expression = expression;
    }

    @Override
    public void execute(ScriptExecution execution) {
        execution.setVar(name, expression.evaluate(execution));
    }
}
