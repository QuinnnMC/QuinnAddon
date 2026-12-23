package com.Quinn.addon.themes;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.utils.AlignmentX;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;


public class QuinnnRoundedModule extends WPressable implements MeteorWidget {
    private final Module module;
    private final String title;
    private double titleWidth;
    private double animationProgress1;
    private double animationProgress2;

    public QuinnnRoundedModule(Module module, String title) {
        this.module = module;
        this.title = title;
        this.tooltip = module.description;

        if (module.isActive()) {
            animationProgress1 = 1;
            animationProgress2 = 1;
        }
    }

    @Override
    public double pad() {
        return theme().scale(5);
    }

    @Override
    protected void onCalculateSize() {
        double pad = pad();
        if (titleWidth == 0) titleWidth = theme().textWidth(title);
        width = pad + titleWidth + pad;
        height = pad + theme().textHeight() + pad;
    }

    @Override
    protected void onPressed(int button) {
        if (button == GLFW_MOUSE_BUTTON_LEFT) module.toggle();
        else if (button == GLFW_MOUSE_BUTTON_RIGHT) mc.gui.setScreen(theme().moduleScreen(module));
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        MeteorGuiTheme theme = theme();
        double pad = pad();

        animationProgress1 += delta * 4 * ((module.isActive() || mouseOver) ? 1 : -1);
        animationProgress1 = Math.max(0.0, Math.min(1.0, animationProgress1));

        animationProgress2 += delta * 6 * (module.isActive() ? 1 : -1);
        animationProgress2 = Math.max(0.0, Math.min(1.0, animationProgress2));

        // Solid, rounded module surface.
        drawRoundedRect(
            renderer,
            x,
            y,
            width,
            height,
            theme.moduleBackground.get(),
            theme.scale(7)
        );

        // A very subtle hover wash keeps the UI responsive without making
        // inactive modules transparent.
        if (animationProgress1 > 0 && !module.isActive()) {
            drawRoundedRect(
                renderer,
                x,
                y,
                width,
                height,
                new meteordevelopment.meteorclient.utils.render.color.SettingColor(76, 20, 88, 255),
                theme.scale(5)
            );
        }

        // Magenta active rail. Rounded to match the rest of the card.
        if (animationProgress2 > 0) {
            drawRoundedRect(
                renderer,
                x,
                y + theme.scale(2),
                theme.scale(3),
                height - theme.scale(4),
                theme.accentColor.get(),
                theme.scale(1.5)
            );
        }

        double textX = this.x + pad;
        double w = width - pad * 2;

        if (theme.moduleAlignment.get() == AlignmentX.Center) {
            textX += w / 2 - titleWidth / 2;
        } else if (theme.moduleAlignment.get() == AlignmentX.Right) {
            textX += w - titleWidth;
        }

        double textY = y + pad;

        // Quinnn typography: clean, slightly bold-looking text made from a
        // tight shadow/outline pass. This keeps it easy to read while giving
        // the default Meteor font a more polished custom appearance.
        Color textColor = theme.textColor.get();

        if (module.isActive()) {
            textColor = new meteordevelopment.meteorclient.utils.render.color.SettingColor(255, 120, 220, 255);
        } else if (mouseOver) {
            textColor = new meteordevelopment.meteorclient.utils.render.color.SettingColor(250, 175, 235, 255);
        }

        // Soft outline/shadow for a crisp, modern look.
        Color outline = new meteordevelopment.meteorclient.utils.render.color.SettingColor(10, 4, 14, 235);
        double o = theme.scale(0.6);
        renderer.text(title, textX - o, textY, outline, false);
        renderer.text(title, textX + o, textY, outline, false);
        renderer.text(title, textX, textY - o, outline, false);
        renderer.text(title, textX, textY + o, outline, false);
        renderer.text(title, textX, textY, textColor, false);
    }

    /**
     * Draws an opaque rounded rectangle using the GUI renderer's triangle primitive.
     * This avoids textures and keeps the corners smooth at every GUI scale.
     */
    private static void drawRoundedRect(GuiRenderer renderer, double x, double y, double width, double height, Color color, double radius) {
        if (width <= 0 || height <= 0) return;

        radius = Math.min(radius, Math.min(width, height) / 2.0);
        if (radius <= 0.5) {
            renderer.quad(x, y, width, height, color);
            return;
        }

        renderer.quad(x + radius, y, width - radius * 2, height, color);
        renderer.quad(x, y + radius, radius, height - radius * 2, color);
        renderer.quad(x + width - radius, y + radius, radius, height - radius * 2, color);

        final int segments = 12;
        drawCorner(renderer, x + radius, y + radius, radius, Math.PI, Math.PI * 1.5, segments, color);
        drawCorner(renderer, x + width - radius, y + radius, radius, Math.PI * 1.5, Math.PI * 2, segments, color);
        drawCorner(renderer, x + width - radius, y + height - radius, radius, 0, Math.PI * 0.5, segments, color);
        drawCorner(renderer, x + radius, y + height - radius, radius, Math.PI * 0.5, Math.PI, segments, color);
    }

    private static void drawCorner(GuiRenderer renderer, double cx, double cy, double radius, double start, double end, int segments, Color color) {
        double previousX = cx + Math.cos(start) * radius;
        double previousY = cy + Math.sin(start) * radius;

        for (int i = 1; i <= segments; i++) {
            double angle = start + (end - start) * i / segments;
            double nextX = cx + Math.cos(angle) * radius;
            double nextY = cy + Math.sin(angle) * radius;
            renderer.triangle(cx, cy, previousX, previousY, nextX, nextY, color);
            previousX = nextX;
            previousY = nextY;
        }
    }
}
