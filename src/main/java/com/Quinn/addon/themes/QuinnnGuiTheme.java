package com.Quinn.addon.themes;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.utils.AlignmentX;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

/**
 * Quinnn GUI theme.
 *
 * Fixed Quinnn palette:
 * - black for the base UI
 * - dark purple for module cards
 * - magenta/pink for accents
 * - white for primary text
 *
 * Only the Starscript settings remain exposed in the theme settings panel.
 */
public class QuinnnGuiTheme extends MeteorGuiTheme {
    private static final String THEME_NAME = "Quinnn";

    private static final SettingColor BLACK = new SettingColor(7, 4, 10, 255);
    private static final SettingColor DARK_PURPLE = new SettingColor(43, 10, 57, 255);
    private static final SettingColor PURPLE = new SettingColor(128, 42, 180, 255);
    private static final SettingColor MAGENTA = new SettingColor(235, 45, 195, 255);
    private static final SettingColor PINK = new SettingColor(255, 115, 215, 255);
    private static final SettingColor WHITE = new SettingColor(255, 255, 255, 255);
    private static final SettingColor SOFT_WHITE = new SettingColor(225, 215, 230, 255);

    public QuinnnGuiTheme() {
        super();

        setThemeName();

        // General layout.
        scale.set(0.750);
        moduleAlignment.set(AlignmentX.Left);
        categoryIcons.set(false);
        hideHUD.set(false);

        // Fixed Quinnn palette. These settings are removed from the theme UI below.
        accentColor.set(MAGENTA);
        checkboxColor.set(PINK);
        plusColor.set(PINK);
        minusColor.set(MAGENTA);
        favoriteColor.set(PINK);

        textColor.set(WHITE);
        textSecondaryColor.set(SOFT_WHITE);
        textHighlightColor.set(new SettingColor(235, 35, 190, 120));
        titleTextColor.set(WHITE);
        loggedInColor.set(PINK);
        placeholderColor.set(new SettingColor(225, 215, 230, 80));

        // Opaque black background and opaque dark-purple module cards.
        backgroundColor.get().set(BLACK);
        moduleBackground.set(DARK_PURPLE);

        separatorText.set(PINK);
        separatorCenter.set(MAGENTA);
        separatorEdges.set(new SettingColor(122, 35, 170, 255));

        sliderLeft.set(MAGENTA);
        sliderRight.set(PURPLE);

        // Keep only General + Starscript visible in Quinnn's theme settings.
        // The Meteor color controls are intentionally not exposed.
        settings.groups.removeIf(group ->
            !group.name.equals("General") && !group.name.equals("Starscript")
        );
    }

    @Override
    public WWidget module(Module module, String title) {
        return w(new QuinnnRoundedModule(module, title));
    }

    /**
     * GuiTheme.name is final in Meteor, while MeteorGuiTheme hardcodes "Meteor".
     * Replace it so GuiThemes can register Quinnn under its own name.
     */
    private void setThemeName() {
        try {
            var field = GuiTheme.class.getDeclaredField("name");
            field.setAccessible(true);
            field.set(this, THEME_NAME);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to initialize Quinnn GUI theme.", e);
        }
    }
}
