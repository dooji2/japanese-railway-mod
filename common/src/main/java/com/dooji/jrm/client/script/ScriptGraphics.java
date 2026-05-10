package com.dooji.jrm.client.script;

import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;

public final class ScriptGraphics {
    private Graphics2D graphics;
    private final ScriptDrawSurface surface;

    ScriptGraphics(Graphics2D graphics, ScriptDrawSurface surface) {
        this.graphics = graphics;
        this.surface = surface;
    }

    void setGraphics(Graphics2D graphics) {
        this.graphics = graphics;
    }

    public void setColor(Color color) {
        graphics.setColor(color);
    }

    public Color getColor() {
        return graphics.getColor();
    }

    public void setFont(Font font) {
        graphics.setFont(font);
    }

    public Font getFont() {
        return graphics.getFont();
    }

    public FontMetrics getFontMetrics() {
        return graphics.getFontMetrics();
    }

    public FontMetrics getFontMetrics(Font font) {
        return graphics.getFontMetrics(font);
    }

    public void setBackground(Color color) {
        graphics.setBackground(color);
    }

    public void fillRect(double x, double y, double width, double height) {
        graphics.fillRect((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
        surface.markDirty();
    }

    public void clearRect(double x, double y, double width, double height) {
        graphics.clearRect((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
        surface.markDirty();
    }

    public void clipRect(double x, double y, double width, double height) {
        graphics.clipRect((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
    }

    public Shape getClip() {
        return graphics.getClip();
    }

    public Rectangle getClipBounds() {
        return graphics.getClipBounds();
    }

    public void setClip(Shape clip) {
        graphics.setClip(clip);
    }

    public void setClip(double x, double y, double width, double height) {
        graphics.setClip((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
    }

    public void drawString(String text, double x, double y) {
        graphics.drawString(text == null ? "" : text, (float) x, (float) y);
        surface.markDirty();
    }

    public void drawImage(BufferedImage image, double x, double y) {
        if (image != null) {
            graphics.drawImage(image, (int) Math.round(x), (int) Math.round(y), null);
            surface.markDirty();
        }
    }

    public void drawImage(BufferedImage image, double x, double y, double width, double height, Object observer) {
        if (image != null) {
            graphics.drawImage(image, (int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height), asImageObserver(observer));
            surface.markDirty();
        }
    }

    public void drawImage(BufferedImage image, double dx1, double dy1, double dx2, double dy2, double sx1, double sy1, double sx2, double sy2, Object observer) {
        if (image != null) {
            graphics.drawImage(
                    image,
                    (int) Math.round(dx1),
                    (int) Math.round(dy1),
                    (int) Math.round(dx2),
                    (int) Math.round(dy2),
                    (int) Math.round(sx1),
                    (int) Math.round(sy1),
                    (int) Math.round(sx2),
                    (int) Math.round(sy2),
                    asImageObserver(observer)
            );
            surface.markDirty();
        }
    }

    public void drawRect(double x, double y, double width, double height) {
        graphics.drawRect((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
        surface.markDirty();
    }

    public void fillRoundRect(double x, double y, double width, double height, double arcWidth, double arcHeight) {
        graphics.fillRoundRect(
                (int) Math.round(x),
                (int) Math.round(y),
                (int) Math.round(width),
                (int) Math.round(height),
                (int) Math.round(arcWidth),
                (int) Math.round(arcHeight)
        );
        surface.markDirty();
    }

    public void drawRoundRect(double x, double y, double width, double height, double arcWidth, double arcHeight) {
        graphics.drawRoundRect(
                (int) Math.round(x),
                (int) Math.round(y),
                (int) Math.round(width),
                (int) Math.round(height),
                (int) Math.round(arcWidth),
                (int) Math.round(arcHeight)
        );
        surface.markDirty();
    }

    public void fillOval(double x, double y, double width, double height) {
        graphics.fillOval((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
        surface.markDirty();
    }

    public void drawOval(double x, double y, double width, double height) {
        graphics.drawOval((int) Math.round(x), (int) Math.round(y), (int) Math.round(width), (int) Math.round(height));
        surface.markDirty();
    }

    public void drawArc(double x, double y, double width, double height, double startAngle, double arcAngle) {
        graphics.drawArc(
                (int) Math.round(x),
                (int) Math.round(y),
                (int) Math.round(width),
                (int) Math.round(height),
                (int) Math.round(startAngle),
                (int) Math.round(arcAngle)
        );
        surface.markDirty();
    }

    public void drawLine(double x1, double y1, double x2, double y2) {
        graphics.drawLine((int) Math.round(x1), (int) Math.round(y1), (int) Math.round(x2), (int) Math.round(y2));
        surface.markDirty();
    }

    public void fill(Shape shape) {
        graphics.fill(shape);
        surface.markDirty();
    }

    public void draw(Shape shape) {
        graphics.draw(shape);
        surface.markDirty();
    }

    public void setStroke(Stroke stroke) {
        graphics.setStroke(stroke);
    }

    public Stroke getStroke() {
        return graphics.getStroke();
    }

    public void setComposite(Composite composite) {
        graphics.setComposite(composite);
    }

    public Composite getComposite() {
        return graphics.getComposite();
    }

    public void setPaint(Paint paint) {
        graphics.setPaint(paint);
    }

    public Paint getPaint() {
        return graphics.getPaint();
    }

    public void setRenderingHint(RenderingHints.Key hintKey, Object hintValue) {
        graphics.setRenderingHint(hintKey, hintValue);
    }

    public AffineTransform getTransform() {
        return graphics.getTransform();
    }

    public void setTransform(AffineTransform transform) {
        graphics.setTransform(transform);
    }

    public void transform(AffineTransform transform) {
        graphics.transform(transform);
    }

    public void translate(double x, double y) {
        graphics.translate(x, y);
    }

    public void scale(double x, double y) {
        graphics.scale(x, y);
    }

    private static ImageObserver asImageObserver(Object observer) {
        return observer instanceof ImageObserver imageObserver ? imageObserver : null;
    }
}
