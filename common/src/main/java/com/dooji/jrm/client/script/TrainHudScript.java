package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.script.TrainScriptTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;

import java.awt.geom.AffineTransform;
import java.awt.RenderingHints;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class TrainHudScript {
    private static final Map<TrainEntity, Map<String, Scriptable>> statesByTrain = new WeakHashMap<>();

    public static boolean render(GuiGraphics guiGraphics, TrainEntity train) {
        if (guiGraphics == null || train == null) {
            return false;
        }

        List<TrainScript> scripts = TrainScriptRegistry.getScripts(train.getTrainType(), TrainScriptTarget.HUD);
        if (scripts.isEmpty()) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        int width = Math.max(1, client.getWindow().getGuiScaledWidth());
        int height = Math.max(1, client.getWindow().getGuiScaledHeight());
        int textureWidth = Math.max(width, client.getWindow().getWidth());
        int textureHeight = Math.max(height, client.getWindow().getHeight());
        double guiScale = client.getWindow().getGuiScale();

        ScriptDrawSurface surface = ScriptDrawSurface.get("hud:" + train.getId(), "hud", textureWidth, textureHeight);
        surface.rawGraphics().setTransform(new AffineTransform());
        surface.clear();
        surface.rawGraphics().setTransform(AffineTransform.getScaleInstance(textureWidth / (double) width, textureHeight / (double) height));
        surface.rawGraphics().setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        surface.rawGraphics().setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        TrainModelRegistry.TrainModel trainModel = TrainModelRegistry.get(train.getTrainType());
        ObjModel model = trainModel != null ? trainModel.body() : null;
        ScriptExecution execution = new ScriptExecution(train, null, model, 0.0f);
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            for (TrainScript script : scripts) {
                if (script == null || script.program() == null) {
                    continue;
                }

                Map<String, Scriptable> states = statesByTrain.computeIfAbsent(train, ignored -> new HashMap<>());
                Scriptable state = states.computeIfAbsent(script.scriptId(), ignored -> new NativeObject());
                Scriptable scope = ScriptObjects.createHudScope(context, execution, state, surface, width, height, guiScale);
                script.program().exec(context, scope, scope);
            }
        } catch (RuntimeException exception) {
            Constants.LOGGER.warn("Failed to render HUD script for {}", train.getTrainType(), exception);
            return false;
        } finally {
            Context.exit();
        }

        surface.upload();
        guiGraphics.blit(surface.texture(), 0, 0, width, height, 0, 0, textureWidth, textureHeight, textureWidth, textureHeight);
        return true;
    }
}
