package com.dooji.jrm.client.script;

public class PartPropertyStatement implements ScriptStatement {
    private final String partName;
    private final String propertyName;
    private final ScriptExpression value;

    public PartPropertyStatement(String partName, String propertyName, ScriptExpression value) {
        this.partName = partName;
        this.propertyName = propertyName;
        this.value = value;
    }

    @Override
    public void execute(ScriptExecution execution) {
        if ("visible".equals(propertyName)) {
            execution.setPartVisible(partName, value.evaluate(execution).asNumber() > 0.5);
        }
    }
}
