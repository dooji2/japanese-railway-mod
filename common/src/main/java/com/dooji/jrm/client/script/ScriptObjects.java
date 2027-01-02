package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.TrainAtsAckPayload;
import com.dooji.jrm.network.TrainDoorPayload;
import com.dooji.jrm.network.TrainHeadTailLightsPayload;
import com.dooji.jrm.network.TrainInteriorLightsPayload;
import com.dooji.jrm.network.TrainPantographPayload;
import com.dooji.jrm.network.TrainReverserPayload;
import com.dooji.jrm.network.TrainTakeLeadPayload;
import com.dooji.jrm.network.TrainThrottlePayload;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsArrivalData;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsLineData;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainCouplerEnd;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.NativeJavaClass;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScriptObjects {
    private static final Map<ResourceLocation, Font> fontCache = new HashMap<>();
    private static final Map<ResourceLocation, BufferedImage> imageCache = new HashMap<>();
    private static Scriptable sharedBaseScope;

    private ScriptObjects() {
    }

    static Scriptable createScope(Context context, ScriptExecution execution, Scriptable stateObject, boolean controls) {
        Scriptable scope = createChildScope(context);
        stateObject.setParentScope(scope);
        stateObject.setPrototype(ScriptableObject.getObjectPrototype(scope));
        ScriptableObject.putProperty(scope, "state", stateObject);
        ScriptableObject.putProperty(scope, "train", new TrainObject(execution, scope));
        ScriptableObject.putProperty(scope, "input", new InputObject(execution, scope));
        ScriptableObject.putProperty(scope, "part", new PartObject(execution, scope));
        putGlobals(scope, execution.vars());
        putGlobals(scope, execution.stringVars());
        putFunctions(scope, execution, controls);
        return scope;
    }

    static Scriptable createHudScope(Context context, ScriptExecution execution, Scriptable stateObject, ScriptDrawSurface surface, int width, int height, double guiScale) {
        Scriptable scope = createScope(context, execution, stateObject, true);
        ScriptableObject.putProperty(scope, "width", width);
        ScriptableObject.putProperty(scope, "height", height);
        ScriptableObject.putProperty(scope, "gui_scale", guiScale);
        ScriptableObject.putProperty(scope, "surface", Context.javaToJS(surface, scope));
        ScriptableObject.putProperty(scope, "image", Context.javaToJS(surface.image(), scope));
        ScriptableObject.putProperty(scope, "graphics", Context.javaToJS(surface.graphics(), scope));
        ScriptableObject.putProperty(scope, "g", Context.javaToJS(surface.rawGraphics(), scope));
        return scope;
    }

    static Scriptable createPidsScope(Context context, RailwayPidsDisplay display, RailwayPidsArrivalData firstArrival, RailwayPidsArrivalData secondArrival, int platformCount, String directionHeading, RailwayPidsLineData lineData) {
        Scriptable scope = createChildScope(context);
        ScriptableObject.putProperty(scope, "platform_count", platformCount);
        ScriptableObject.putProperty(scope, "platform_number", lineData.platformNumber());
        ScriptableObject.putProperty(scope, "direction_heading", directionHeading);
        ScriptableObject.putProperty(scope, "line_name", lineData.lineName());
        ScriptableObject.putProperty(scope, "line_code", lineData.lineCode());
        ScriptableObject.putProperty(scope, "line_color", lineData.lineColor());
        ScriptableObject.putProperty(scope, "major_stations", context.newArray(scope, lineData.majorStations().toArray()));
        Object[] arrivals = {pidsArrival(context, scope, firstArrival), pidsArrival(context, scope, secondArrival)};
        ScriptableObject.putProperty(scope, "arrivals", context.newArray(scope, arrivals));
        bindFunction(scope, "drawMat", args -> args.length >= 4
                ? Context.javaToJS(display.drawMaterial(stringArg(args, 0), intArg(args, 1), intArg(args, 2), numberArg(args, 3), boolArg(args, 4)), scope)
                : Undefined.instance);
        bindFunction(scope, "readFont", args -> Context.javaToJS(readFont(stringArg(args, 0)), scope));
        bindFunction(scope, "readImg", args -> Context.javaToJS(copyImage(readImageResource(stringArg(args, 0))), scope));
        return scope;
    }

    static Scriptable createTracksideScope(Context context, TracksideScriptRuntime display, Map<String, ?> data, String overlayId) {
        Scriptable scope = createChildScope(context);
        putGlobals(scope, data);
        ScriptableObject.putProperty(scope, "overlay_id", overlayId.isEmpty() ? null : overlayId);
        bindFunction(scope, "drawMat", args -> args.length >= 4
                ? Context.javaToJS(display.drawMaterial(stringArg(args, 0), intArg(args, 1), intArg(args, 2), numberArg(args, 3), boolArg(args, 4)), scope)
                : Undefined.instance);
        bindFunction(scope, "readFont", args -> Context.javaToJS(readFont(stringArg(args, 0)), scope));
        bindFunction(scope, "readImg", args -> Context.javaToJS(copyImage(readImageResource(stringArg(args, 0))), scope));
        bindFunction(scope, "emissiveMat", args -> {
            if (args.length >= 2) {
                boolean fullBright = boolArg(args, 3);
                Integer color = null;
                if (args.length >= 3 && args[2] instanceof Boolean) {
                    fullBright = Context.toBoolean(args[2]);
                } else {
                    color = colorArg(args, 2);
                }

                display.emissiveMaterial(stringArg(args, 0), numberArg(args, 1), color, fullBright);
            }

            return Undefined.instance;
        });
        bindFunction(scope, "rotate", args -> {
            if (args.length >= 3) {
                display.rotate(stringArg(args, 0), ScriptAxis.fromString(stringArg(args, 1)), numberArg(args, 2),
                        new Vec3(numberArg(args, 3), numberArg(args, 4), numberArg(args, 5)));
            }

            return Undefined.instance;
        });
        return scope;
    }

    private static Scriptable pidsArrival(Context context, Scriptable scope, RailwayPidsArrivalData arrivalData) {
        Scriptable arrival = context.newObject(scope);
        ScriptableObject.putProperty(arrival, "destination", arrivalData.destinationName());
        ScriptableObject.putProperty(arrival, "destination_line_code", arrivalData.destinationLineCode());
        ScriptableObject.putProperty(arrival, "destination_station_number", arrivalData.destinationStationNumber());
        ScriptableObject.putProperty(arrival, "destination_line_color", arrivalData.destinationLineColor());
        ScriptableObject.putProperty(arrival, "route_name", arrivalData.routeName());
        ScriptableObject.putProperty(arrival, "platform", arrivalData.platformText());
        ScriptableObject.putProperty(arrival, "service_type", arrivalData.serviceType());
        ScriptableObject.putProperty(arrival, "service_name", arrivalData.serviceName());
        ScriptableObject.putProperty(arrival, "service_background_color", arrivalData.serviceBackgroundColor());
        ScriptableObject.putProperty(arrival, "service_text_color", arrivalData.serviceTextColor());
        ScriptableObject.putProperty(arrival, "estimated_arrival_ticks", (double) arrivalData.estimatedArrivalTicks());
        ScriptableObject.putProperty(arrival, "scheduled_arrival_time_ms", (double) arrivalData.scheduledArrivalTimeMillis());
        ScriptableObject.putProperty(arrival, "scheduled_departure_time_ms", (double) arrivalData.scheduledDepartureTimeMillis());
        return arrival;
    }

    private static Scriptable createChildScope(Context context) {
        Scriptable baseScope = getSharedBaseScope(context);
        NativeObject scope = new NativeObject();
        scope.setParentScope(baseScope);
        scope.setPrototype(ScriptableObject.getObjectPrototype(baseScope));
        return scope;
    }

    private static Scriptable getSharedBaseScope(Context context) {
        if (sharedBaseScope == null) {
            Scriptable scope = context.initSafeStandardObjects();
            putJavaClasses(scope);
            sharedBaseScope = scope;
        }

        return sharedBaseScope;
    }

    static void putGlobals(Scriptable scope, Map<String, ?> values) {
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            ScriptableObject.putProperty(scope, entry.getKey(), entry.getValue());
        }
    }

    private static void putFunctions(Scriptable scope, ScriptExecution execution, boolean controls) {
        bindFunction(scope, "rotate", args -> {
            if (args.length >= 3) {
                execution.rotate(stringArg(args, 0), ScriptAxis.fromString(stringArg(args, 1)), numberArg(args, 2));
            } else if (args.length >= 2) {
                execution.rotate(stringArg(args, 0), numberArg(args, 1));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "offset", args -> {
            if (args.length >= 4) {
                execution.offset(stringArg(args, 0), numberArg(args, 1), numberArg(args, 2), numberArg(args, 3));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "axis", args -> {
            if (args.length >= 7) {
                execution.axis(stringArg(args, 0), numberArg(args, 1), numberArg(args, 2), numberArg(args, 3), numberArg(args, 4), numberArg(args, 5), numberArg(args, 6));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "bone", args -> {
            if (args.length >= 8 && args[2] instanceof NativeArray parts) {
                int partCount = (int) parts.getLength();
                List<String> partNames = new ArrayList<>(partCount);
                for (int partIndex = 0; partIndex < partCount; partIndex++) {
                    partNames.add(Context.toString(ScriptableObject.getProperty(parts, partIndex)));
                }

                execution.bone(stringArg(args, 0), stringArg(args, 1), partNames, numberArg(args, 3), numberArg(args, 4), numberArg(args, 5), ScriptAxis.fromString(stringArg(args, 6)), numberArg(args, 7));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "renderObj", args -> {
            if (args.length >= 2) {
                execution.renderObj(stringArg(args, 0), stringArg(args, 1), numberArg(args, 2), numberArg(args, 3), numberArg(args, 4), numberArg(args, 5), numberArg(args, 6), numberArg(args, 7), args.length >= 9 ? numberArg(args, 8) : 1.0);
            }

            return Undefined.instance;
        });
        bindFunction(scope, "renderCoupledObj", args -> {
            if (args.length < 6) {
                return false;
            }

            TrainCouplerEnd end = switch (stringArg(args, 2)) {
                case "front" -> TrainCouplerEnd.FRONT;
                case "rear" -> TrainCouplerEnd.REAR;
                default -> null;
            };
            if (end == null) {
                return false;
            }

            double x = numberArg(args, 3);
            double y = numberArg(args, 4);
            double z = numberArg(args, 5);
            boolean hasOtherPos = args.length >= 10;
            double otherX = numberArg(args, 7);
            double otherY = numberArg(args, 8);
            double otherZ = numberArg(args, 9);
            return execution.renderCoupledObj(stringArg(args, 0), stringArg(args, 1), end, x, y, z, boolArg(args, 6), hasOtherPos, otherX, otherY, otherZ, boolArg(args, 10));
        });
        bindFunction(scope, "buttonPress", args -> {
            if (args.length >= 8) {
                execution.buttonPress(stringArg(args, 0), ScriptAxis.fromString(stringArg(args, 1)), numberArg(args, 2), numberArg(args, 3), numberArg(args, 4), numberArg(args, 5), numberArg(args, 6), numberArg(args, 7));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "emissive", args -> {
            if (args.length >= 2) {
                boolean fullBright = boolArg(args, 3);
                Integer color = null;
                if (args.length >= 3 && args[2] instanceof Boolean) {
                    fullBright = Context.toBoolean(args[2]);
                } else {
                    color = colorArg(args, 2);
                }

                execution.emissive(stringArg(args, 0), numberArg(args, 1), color, fullBright);
            }

            return Undefined.instance;
        });
        bindFunction(scope, "emissiveMat", args -> {
            if (args.length >= 2) {
                boolean fullBright = boolArg(args, 3);
                Integer color = null;
                if (args.length >= 3 && args[2] instanceof Boolean) {
                    fullBright = Context.toBoolean(args[2]);
                } else {
                    color = colorArg(args, 2);
                }

                execution.emissiveMaterial(stringArg(args, 0), numberArg(args, 1), color, fullBright);
            }

            return Undefined.instance;
        });
        bindFunction(scope, "drawMat", args -> args.length >= 4
                ? Context.javaToJS(execution.drawMaterial(stringArg(args, 0), intArg(args, 1), intArg(args, 2), numberArg(args, 3), boolArg(args, 4)), scope)
                : Undefined.instance);
        bindFunction(scope, "contactWireY", args -> {
            if (args.length < 3) {
                return Undefined.instance;
            }

            Double y = execution.contactWireY(numberArg(args, 0), numberArg(args, 1), numberArg(args, 2));
            if (y == null) {
                return Undefined.instance;
            }

            return y;
        });
        bindFunction(scope, "pathData", args -> args.length >= 2 ? Context.javaToJS(execution.pathData(numberArg(args, 0), numberArg(args, 1)), scope) : Undefined.instance);
        bindFunction(scope, "currentRouteStopName", args -> args.length >= 1 ? execution.currentRouteStopName(intArg(args, 0)) : "");
        bindFunction(scope, "currentRouteStopPlatform", args -> args.length >= 1 ? execution.currentRouteStopPlatform(intArg(args, 0)) : "");
        bindFunction(scope, "routeStopName", args -> args.length >= 1 ? execution.routeStopName(intArg(args, 0)) : "");
        bindFunction(scope, "routeStopPlatform", args -> args.length >= 1 ? execution.routeStopPlatform(intArg(args, 0)) : "");
        bindFunction(scope, "throttle", args -> {
            if (controls && args.length >= 1) {
                Services.PLATFORM.sendToServer(new TrainThrottlePayload(intArg(args, 0)));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "throttleNotch", args -> {
            if (controls && args.length >= 1) {
                Object current = execution.getTrainPropertyValue("throttle_notch");
                if (current instanceof Number number) {
                    int delta = intArg(args, 0) - number.intValue();
                    if (delta != 0) {
                        Services.PLATFORM.sendToServer(new TrainThrottlePayload(delta));
                    }
                }
            }

            return Undefined.instance;
        });
        bindFunction(scope, "reverser", args -> {
            if (controls && args.length >= 1) {
                Services.PLATFORM.sendToServer(new TrainReverserPayload(intArg(args, 0)));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "door", args -> {
            if (controls && args.length >= 1) {
                Services.PLATFORM.sendToServer(new TrainDoorPayload(stringArg(args, 0), false));
            }

            return Undefined.instance;
        });
        bindFunction(scope, "atsAck", args -> {
            if (controls) {
                Services.PLATFORM.sendToServer(new TrainAtsAckPayload());
            }

            return Undefined.instance;
        });
        bindFunction(scope, "interiorLights", args -> {
            if (controls) {
                Services.PLATFORM.sendToServer(new TrainInteriorLightsPayload());
            }

            return Undefined.instance;
        });
        bindFunction(scope, "headTailLights", args -> {
            if (controls) {
                Services.PLATFORM.sendToServer(new TrainHeadTailLightsPayload());
            }

            return Undefined.instance;
        });
        bindFunction(scope, "pantograph", args -> {
            if (controls) {
                Services.PLATFORM.sendToServer(new TrainPantographPayload());
            }

            return Undefined.instance;
        });
        bindFunction(scope, "takeLead", args -> {
            if (controls) {
                Services.PLATFORM.sendToServer(new TrainTakeLeadPayload());
            }

            return Undefined.instance;
        });
        bindFunction(scope, "readFont", args -> Context.javaToJS(readFont(args.length >= 1 ? stringArg(args, 0) : ""), scope));
        bindFunction(scope, "readImg", args -> Context.javaToJS(copyImage(readImageResource(args.length >= 1 ? stringArg(args, 0) : "")), scope));
        bindFunction(scope, "log", args -> {
            if (args.length == 1) {
                execution.log(stringArg(args, 0));
            } else if (args.length >= 2) {
                execution.log(stringArg(args, 0) + " " + stringArg(args, 1));
            }

            return Undefined.instance;
        });
    }

    private static void putJavaClasses(Scriptable scope) {
        bindJavaClass(scope, Color.class);
        bindJavaClass(scope, Font.class);
        bindJavaClass(scope, BasicStroke.class);
        bindJavaClass(scope, AlphaComposite.class);
        bindJavaClass(scope, AffineTransform.class);
        bindJavaClass(scope, RenderingHints.class);
        bindJavaClass(scope, AttributedString.class);
        bindJavaClass(scope, TextAttribute.class);
        bindJavaClass(scope, GradientPaint.class);
        bindJavaClass(scope, LinearGradientPaint.class);
        bindJavaClass(scope, RadialGradientPaint.class);
        bindJavaClass(scope, Graphics2D.class);
        bindJavaClass(scope, BufferedImage.class);
        bindJavaClass(scope, Path2D.class);
        bindJavaClass(scope, RoundRectangle2D.class);
        bindJavaClass(scope, Ellipse2D.class);
    }

    private static void bindJavaClass(Scriptable scope, Class<?> type) {
        ScriptableObject.putProperty(scope, type.getSimpleName(), new NativeJavaClass(scope, type));
    }

    private static void bindFunction(Scriptable scope, String name, ScriptFunctionHandler handler) {
        ScriptableObject.putProperty(scope, name, new ScriptFunction(name, scope, handler));
    }

    private static double numberArg(Object[] args, int index) {
        if (index >= args.length) {
            return 0.0;
        }

        return Context.toNumber(args[index]);
    }

    private static int intArg(Object[] args, int index) {
        return (int) Math.round(numberArg(args, index));
    }

    private static String stringArg(Object[] args, int index) {
        if (index >= args.length) {
            return "";
        }

        return Context.toString(args[index]);
    }

    private static boolean boolArg(Object[] args, int index) {
        return index < args.length && Context.toBoolean(args[index]);
    }

    private static Integer colorArg(Object[] args, int index) {
        if (index >= args.length) {
            return null;
        }

        Object value = args[index];
        if (value instanceof Number number) {
            return number.intValue() & 0xFFFFFF;
        }

        String text = Context.toString(value).trim();
        if (text.isEmpty()) {
            return null;
        }

        return parseHexColor(text);
    }

    private static int parseHexColor(String raw) {
        String value = raw;
        if (value.startsWith("#")) {
            value = value.substring(1);
        } else if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }

        if (value.length() != 6) {
            throw new IllegalArgumentException("Color must be 6 hex digits: " + raw);
        }

        try {
            return Integer.parseInt(value, 16) & 0xFFFFFF;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid hex color: " + raw, exception);
        }
    }

    public static void clearAssetCaches() {
        fontCache.clear();
        imageCache.clear();
    }

    private static Font readFont(String raw) {
        ResourceLocation resource = parseResource(raw);
        if (resource == null) {
            return new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }

        Font cached = fontCache.get(resource);
        if (cached != null) {
            return cached;
        }

        try (InputStream stream = Minecraft.getInstance().getResourceManager().getResourceOrThrow(resource).open()) {
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            fontCache.put(resource, font);
            return font;
        } catch (IOException | FontFormatException exception) {
            Constants.LOGGER.warn("Failed to load script font {}", resource, exception);
            return new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }
    }

    private static BufferedImage readImageResource(String raw) {
        ResourceLocation resource = parseResource(raw);
        if (resource == null) {
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        }

        BufferedImage cached = imageCache.get(resource);
        if (cached != null) {
            return cached;
        }

        try (InputStream stream = Minecraft.getInstance().getResourceManager().getResourceOrThrow(resource).open()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) {
                return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            }

            imageCache.put(resource, image);
            return image;
        } catch (IOException exception) {
            Constants.LOGGER.warn("Failed to load script image {}", resource, exception);
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        }
    }

    private static ResourceLocation parseResource(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }

        if (value.contains(":")) {
            return ResourceLocation.tryParse(value);
        }

        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, value);
    }

    private static BufferedImage copyImage(BufferedImage image) {
        BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = copy.createGraphics();
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return copy;
    }

    private interface ScriptFunctionHandler {
        Object call(Object[] args);
    }

    private static final class ScriptFunction extends BaseFunction {
        private final String name;
        private final ScriptFunctionHandler handler;

        private ScriptFunction(String name, Scriptable scope, ScriptFunctionHandler handler) {
            this.name = name;
            this.handler = handler;
            setParentScope(scope);
            setPrototype(ScriptableObject.getFunctionPrototype(scope));
        }

        @Override
        public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
            return handler.call(args);
        }

        @Override
        public String getFunctionName() {
            return name;
        }
    }

    private static final class TrainObject extends ScriptableObject {
        private final ScriptExecution execution;

        private TrainObject(ScriptExecution execution, Scriptable scope) {
            this.execution = execution;
            setParentScope(scope);
            setPrototype(ScriptableObject.getObjectPrototype(scope));
        }

        @Override
        public String getClassName() {
            return "Train";
        }

        @Override
        public Object get(String name, Scriptable start) {
            Object existing = super.get(name, start);
            if (existing != Scriptable.NOT_FOUND) {
                return existing;
            }

            Object value = execution.getTrainPropertyValue(name);
            if (value == null) {
                return Undefined.instance;
            }

            if (value instanceof Number || value instanceof String || value instanceof Boolean) {
                return value;
            }

            return Context.javaToJS(value, start);
        }
    }

    private static final class PartObject extends ScriptableObject {
        private final ScriptExecution execution;

        private PartObject(ScriptExecution execution, Scriptable scope) {
            this.execution = execution;
            setParentScope(scope);
            setPrototype(ScriptableObject.getObjectPrototype(scope));
        }

        @Override
        public String getClassName() {
            return "Part";
        }

        @Override
        public Object get(String name, Scriptable start) {
            Object existing = super.get(name, start);
            if (existing != Scriptable.NOT_FOUND) {
                return existing;
            }

            return new PartBinding(execution, name, start);
        }
    }

    private static final class InputObject extends ScriptableObject {
        private final ScriptExecution execution;

        private InputObject(ScriptExecution execution, Scriptable scope) {
            this.execution = execution;
            setParentScope(scope);
            setPrototype(ScriptableObject.getObjectPrototype(scope));
        }

        @Override
        public String getClassName() {
            return "Input";
        }

        @Override
        public Object get(String name, Scriptable start) {
            Object existing = super.get(name, start);
            if (existing != Scriptable.NOT_FOUND) {
                return existing;
            }

            Object value = execution.getInputPropertyValue(name);
            if (value == null) {
                return Undefined.instance;
            }

            if (value instanceof Number || value instanceof String || value instanceof Boolean) {
                return value;
            }

            return Context.javaToJS(value, start);
        }
    }

    private static final class PartBinding extends ScriptableObject {
        private final ScriptExecution execution;
        private final String pattern;

        private PartBinding(ScriptExecution execution, String pattern, Scriptable scope) {
            this.execution = execution;
            this.pattern = pattern;
            setParentScope(scope);
            setPrototype(ScriptableObject.getObjectPrototype(scope));
        }

        @Override
        public String getClassName() {
            return "PartBinding";
        }

        @Override
        public void put(String name, Scriptable start, Object value) {
            if ("visible".equals(name)) {
                execution.setPartVisible(pattern, Context.toBoolean(value));
                return;
            }

            super.put(name, start, value);
        }
    }
}
