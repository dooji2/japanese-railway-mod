package com.dooji.jrm.client.script;

import java.util.List;

public record TrainScript(String scriptId, List<ScriptStatement> statements) {}
