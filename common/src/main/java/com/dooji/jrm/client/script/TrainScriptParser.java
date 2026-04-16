package com.dooji.jrm.client.script;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.Script;

public class TrainScriptParser {
    public static TrainScript parse(String scriptId, String source) {
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            Script program = context.compileString(source == null ? "" : source, scriptId == null ? "script" : scriptId, 1, null);
            return new TrainScript(scriptId, program);
        } finally {
            Context.exit();
        }
    }
}
