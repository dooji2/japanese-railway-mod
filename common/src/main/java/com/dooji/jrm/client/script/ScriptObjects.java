package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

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
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.text.AttributedString;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ScriptObjects {
    private static final Object nullObject = new Object();
    private static final Map<ResourceLocation, Font> fontCache = new HashMap<>();
    private static final Map<ResourceLocation, BufferedImage> imageCache = new HashMap<>();
    private final ScriptExecution execution;
    private final Map<String, Object> objectVars;

    ScriptObjects(ScriptExecution execution, Map<String, Object> objectVars) {
        this.execution = execution;
        this.objectVars = objectVars;
    }

    void initObjects() {
        objectVars.put("null", nullObject);
        objectVars.put("train", (ScriptMemberAccess) execution::getTrainPropertyValue);
        registerBuiltins();
        registerJavaClasses();
    }

    ScriptValue getMemberValue(ScriptValue target, String name) {
        if (target.object() instanceof ScriptMemberAccess scriptMemberAccess) {
            return scriptMemberAccess.getMember(name);
        }

        if (target.object() instanceof Class<?> type) {
            return getClassMemberValue(type, name);
        }

        if (target.object() != null) {
            return getObjectMemberValue(target.object(), name);
        }

        if (target.text() != null && "length".equals(name)) {
            return ScriptValue.number(target.asText().length());
        }

        return ScriptValue.zero();
    }

    ScriptValue callValue(ScriptValue callee, List<ScriptValue> args) {
        if (callee.object() instanceof ScriptCallable scriptCallable) {
            return scriptCallable.call(args);
        }

        if (callee.object() instanceof Class<?> type) {
            return instantiateClass(type, args);
        }

        return ScriptValue.zero();
    }

    private void registerBuiltins() {
        objectVars.put("min", (ScriptCallable) args -> ScriptValue.number(args.size() >= 2 ? Math.min(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0));
        objectVars.put("max", (ScriptCallable) args -> ScriptValue.number(args.size() >= 2 ? Math.max(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0));
        objectVars.put("abs", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.abs(args.get(0).asNumber()) : 0.0));
        objectVars.put("floor", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.floor(args.get(0).asNumber()) : 0.0));
        objectVars.put("ceil", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.ceil(args.get(0).asNumber()) : 0.0));
        objectVars.put("sqrt", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.sqrt(Math.max(0.0, args.get(0).asNumber())) : 0.0));
        objectVars.put("sin", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.sin(args.get(0).asNumber()) : 0.0));
        objectVars.put("cos", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.cos(args.get(0).asNumber()) : 0.0));
        objectVars.put("tan", (ScriptCallable) args -> ScriptValue.number(args.size() >= 1 ? Math.tan(args.get(0).asNumber()) : 0.0));
        objectVars.put("lerp", (ScriptCallable) args -> ScriptValue.number(args.size() >= 3 ? args.get(0).asNumber() + (args.get(1).asNumber() - args.get(0).asNumber()) * args.get(2).asNumber() : 0.0));
        objectVars.put("clamp", (ScriptCallable) args -> ScriptValue.number(args.size() >= 3 ? Mth.clamp(args.get(0).asNumber(), args.get(1).asNumber(), args.get(2).asNumber()) : 0.0));
        objectVars.put("pow", (ScriptCallable) args -> ScriptValue.number(args.size() >= 2 ? Math.pow(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0));
        ScriptCallable drawMaterial = args -> {
            if (args.size() < 3) {
                return ScriptValue.zero();
            }

            return ScriptValue.object(execution.drawMaterial(args.get(0).asText(), (int) Math.round(args.get(1).asNumber()), (int) Math.round(args.get(2).asNumber())));
        };

        objectVars.put("drawMat", drawMaterial);
        ScriptCallable pathData = args -> {
            if (args.size() < 2) {
                return ScriptValue.zero();
            }

            return ScriptValue.object(execution.pathData(args.get(0).asNumber(), args.get(1).asNumber()));
        };
        
        objectVars.put("pathData", pathData);
        objectVars.put("readFont", (ScriptCallable) args -> ScriptValue.object(readFont(args.isEmpty() ? "" : args.get(0).asText())));
        ScriptCallable readImage = args -> ScriptValue.object(copyImage(readImageResource(args.isEmpty() ? "" : args.get(0).asText())));
        objectVars.put("readImg", readImage);
        objectVars.put("log", (ScriptCallable) args -> {
            if (args.isEmpty()) {
                return ScriptValue.zero();
            }

            if (args.size() == 1) {
                execution.log(args.get(0));
            } else {
                execution.log(args.get(0).asText(), args.get(1));
            }

            return ScriptValue.zero();
        });
    }

    private void registerJavaClasses() {
        registerJavaClass(Color.class);
        registerJavaClass(Font.class);
        registerJavaClass(BasicStroke.class);
        registerJavaClass(AlphaComposite.class);
        registerJavaClass(AffineTransform.class);
        registerJavaClass(RenderingHints.class);
        registerJavaClass(AttributedString.class);
        registerJavaClass(TextAttribute.class);
        registerJavaClass(GradientPaint.class);
        registerJavaClass(LinearGradientPaint.class);
        registerJavaClass(RadialGradientPaint.class);
        registerJavaClass(Graphics2D.class);
        registerJavaClass(BufferedImage.class);
        registerJavaClass(Path2D.class);
        registerJavaClass(RoundRectangle2D.class);
        registerJavaClass(Ellipse2D.class);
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

    private void registerJavaClass(Class<?> type) {
        objectVars.put(type.getSimpleName(), type);
    }

    private ScriptValue getClassMemberValue(Class<?> type, String name) {
        for (Class<?> nestedType : type.getClasses()) {
            if (nestedType.getSimpleName().equals(name)) {
                return ScriptValue.object(nestedType);
            }
        }

        Field field = findField(type, name, true);
        if (field != null) {
            try {
                return ScriptValue.of(field.get(null));
            } catch (IllegalAccessException ignoredException) {
                return ScriptValue.zero();
            }
        }

        if (hasMethods(type, name, true)) {
            return ScriptValue.object(new BoundMethod(null, type, name, true));
        }

        Method accessor = findAccessor(type, name, true);
        if (accessor != null) {
            try {
                return ScriptValue.of(accessor.invoke(null));
            } catch (IllegalAccessException | InvocationTargetException ignoredException) {
                return ScriptValue.zero();
            }
        }

        return ScriptValue.zero();
    }

    private ScriptValue getObjectMemberValue(Object target, String name) {
        Field field = findField(target.getClass(), name, false);
        if (field != null) {
            try {
                return ScriptValue.of(field.get(target));
            } catch (IllegalAccessException ignoredException) {
                return ScriptValue.zero();
            }
        }

        if (hasMethods(target.getClass(), name, false)) {
            return ScriptValue.object(new BoundMethod(target, target.getClass(), name, false));
        }

        Method accessor = findAccessor(target.getClass(), name, false);
        if (accessor != null) {
            try {
                return ScriptValue.of(accessor.invoke(target));
            } catch (IllegalAccessException | InvocationTargetException ignoredException) {
                return ScriptValue.zero();
            }
        }

        return ScriptValue.zero();
    }

    private ScriptValue instantiateClass(Class<?> type, List<ScriptValue> args) {
        Constructor<?> bestConstructor = null;
        Object[] bestArgs = null;
        int bestScore = Integer.MAX_VALUE;

        for (Constructor<?> constructor : type.getConstructors()) {
            ConversionResult conversion = convertArguments(constructor.getParameterTypes(), args);
            if (conversion == null || conversion.score >= bestScore) {
                continue;
            }

            bestConstructor = constructor;
            bestArgs = conversion.values;
            bestScore = conversion.score;
        }

        if (bestConstructor == null) {
            return ScriptValue.zero();
        }

        try {
            return ScriptValue.of(bestConstructor.newInstance(bestArgs));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException ignoredException) {
            return ScriptValue.zero();
        }
    }

    private ScriptValue invokeMethod(Object target, Class<?> type, String name, boolean staticOnly, List<ScriptValue> args) {
        Method bestMethod = null;
        Object[] bestArgs = null;
        int bestScore = Integer.MAX_VALUE;

        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name)) {
                continue;
            }

            if (Modifier.isStatic(method.getModifiers()) != staticOnly) {
                continue;
            }

            ConversionResult conversion = convertArguments(method.getParameterTypes(), args);
            if (conversion == null || conversion.score >= bestScore) {
                continue;
            }

            bestMethod = method;
            bestArgs = conversion.values;
            bestScore = conversion.score;
        }

        if (bestMethod == null) {
            return ScriptValue.zero();
        }

        try {
            return ScriptValue.of(bestMethod.invoke(target, bestArgs));
        } catch (IllegalAccessException | InvocationTargetException ignoredException) {
            return ScriptValue.zero();
        }
    }

    private ConversionResult convertArguments(Class<?>[] parameterTypes, List<ScriptValue> args) {
        if (parameterTypes.length != args.size()) {
            return null;
        }

        Object[] converted = new Object[parameterTypes.length];
        int score = 0;
        for (int index = 0; index < parameterTypes.length; index++) {
            ConvertedArgument convertedArgument = convertArgument(parameterTypes[index], args.get(index));
            if (convertedArgument == null) {
                return null;
            }

            converted[index] = convertedArgument.value;
            score += convertedArgument.score;
        }

        return new ConversionResult(converted, score);
    }

    private ConvertedArgument convertArgument(Class<?> type, ScriptValue value) {
        if (value.object() == nullObject && !type.isPrimitive()) {
            return new ConvertedArgument(null, 0);
        }

        if (type == Object.class) {
            if (value.object() == nullObject) {
                return new ConvertedArgument(null, 0);
            }

            if (value.object() != null) {
                return new ConvertedArgument(value.object(), 4);
            }

            if (value.text() != null) {
                return new ConvertedArgument(value.asText(), 4);
            }

            return new ConvertedArgument(value.asNumber(), 4);
        }

        if (value.object() != null) {
            Object object = value.object();
            if (type.isInstance(object)) {
                return new ConvertedArgument(object, 0);
            }

            if (type.isPrimitive()) {
                Class<?> wrapperType = wrapperType(type);
                if (wrapperType != null && wrapperType.isInstance(object)) {
                    return new ConvertedArgument(object, 1);
                }
            }
        }

        if (type == String.class || type == CharSequence.class) {
            return new ConvertedArgument(value.asText(), 1);
        }

        if (type == boolean.class || type == Boolean.class) {
            if (value.object() instanceof Boolean bool) {
                return new ConvertedArgument(bool, 0);
            }

            if (value.text() != null) {
                return new ConvertedArgument(Boolean.parseBoolean(value.asText()), 2);
            }

            return new ConvertedArgument(value.asNumber() > 0.5, 2);
        }

        if (type == int.class || type == Integer.class) {
            return new ConvertedArgument((int) Math.round(value.asNumber()), 1);
        }

        if (type == long.class || type == Long.class) {
            return new ConvertedArgument(Math.round(value.asNumber()), 1);
        }

        if (type == float.class || type == Float.class) {
            return new ConvertedArgument((float) value.asNumber(), 1);
        }

        if (type == double.class || type == Double.class) {
            return new ConvertedArgument(value.asNumber(), 1);
        }

        if (type == short.class || type == Short.class) {
            return new ConvertedArgument((short) Math.round(value.asNumber()), 2);
        }

        if (type == byte.class || type == Byte.class) {
            return new ConvertedArgument((byte) Math.round(value.asNumber()), 2);
        }

        if (type == char.class || type == Character.class) {
            String text = value.asText();
            return text.isEmpty() ? null : new ConvertedArgument(text.charAt(0), 3);
        }

        if (type.isEnum()) {
            String text = value.asText();
            if (text.isBlank()) {
                return null;
            }

            for (Object enumConstant : type.getEnumConstants()) {
                Enum<?> enumValue = (Enum<?>) enumConstant;
                if (enumValue.name().equalsIgnoreCase(text)) {
                    return new ConvertedArgument(enumValue, 2);
                }
            }
        }

        return null;
    }

    private static Field findField(Class<?> type, String name, boolean staticOnly) {
        try {
            Field field = type.getField(name);
            if (Modifier.isStatic(field.getModifiers()) == staticOnly) {
                return field;
            }
        } catch (NoSuchFieldException ignoredException) {
        }

        return null;
    }

    private static boolean hasMethods(Class<?> type, String name, boolean staticOnly) {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && Modifier.isStatic(method.getModifiers()) == staticOnly) {
                return true;
            }
        }

        return false;
    }

    private static Method findAccessor(Class<?> type, String name, boolean staticOnly) {
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        String[] candidates = new String[] {name, "get" + capitalized, "is" + capitalized};
        for (String candidate : candidates) {
            try {
                Method method = type.getMethod(candidate);
                if (Modifier.isStatic(method.getModifiers()) == staticOnly) {
                    return method;
                }
            } catch (NoSuchMethodException ignoredException) {
            }
        }

        return null;
    }

    private static Class<?> wrapperType(Class<?> type) {
        if (type == boolean.class) {
            return Boolean.class;
        }

        if (type == byte.class) {
            return Byte.class;
        }

        if (type == short.class) {
            return Short.class;
        }

        if (type == int.class) {
            return Integer.class;
        }

        if (type == long.class) {
            return Long.class;
        }

        if (type == float.class) {
            return Float.class;
        }

        if (type == double.class) {
            return Double.class;
        }

        if (type == char.class) {
            return Character.class;
        }

        return null;
    }

    private interface ScriptCallable {
        ScriptValue call(List<ScriptValue> args);
    }

    private interface ScriptMemberAccess {
        ScriptValue getMember(String name);
    }

    private final class BoundMethod implements ScriptCallable {
        private final Object target;
        private final Class<?> type;
        private final String name;
        private final boolean staticOnly;

        private BoundMethod(Object target, Class<?> type, String name, boolean staticOnly) {
            this.target = target;
            this.type = type;
            this.name = name;
            this.staticOnly = staticOnly;
        }

        @Override
        public ScriptValue call(List<ScriptValue> args) {
            return invokeMethod(target, type, name, staticOnly, args);
        }
    }

    private record ConvertedArgument(Object value, int score) {}
    private record ConversionResult(Object[] values, int score) {}
}
