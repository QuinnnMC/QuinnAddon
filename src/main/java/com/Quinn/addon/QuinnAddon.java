package com.Quinn.addon;

import com.Quinn.addon.modules.AntiPhase;
import com.Quinn.addon.commands.EnemyCommand;
import com.Quinn.addon.commands.InvSaveCommand;
import com.Quinn.addon.commands.EnemyNotifier;
import meteordevelopment.meteorclient.commands.Commands;
import com.Quinn.addon.modules.AutoAccept;
import com.Quinn.addon.modules.AutoTotemPlus;
import com.Quinn.addon.modules.AutoRegear;
import com.Quinn.addon.modules.AutoWebPlus;
import com.Quinn.addon.modules.BetterTabPlus;
import com.Quinn.addon.themes.QuinnnGuiTheme;
import meteordevelopment.meteorclient.gui.GuiThemes;
import com.Quinn.addon.modules.DeathSounds;
import com.Quinn.addon.modules.InventoryCleaner;
import com.Quinn.addon.modules.LiquidFillerPlus;
import com.Quinn.addon.modules.MassInstaMine;
import com.Quinn.addon.modules.NametagsPlus;
import com.Quinn.addon.modules.SpeedPlusPlus;
import com.Quinn.addon.modules.Speedmine;

import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class QuinnAddon extends MeteorAddon {
    public static final String MOD_ID = "quinnaddon";
    public static final Category CATEGORY =
        new Category("QuinnAddon");


    @Override
    public void onInitialize() {
        Modules modules = Modules.get();
        Commands.add(new EnemyCommand());
        Commands.add(new InvSaveCommand());
        new EnemyNotifier();

        modules.add(new AntiPhase());
        modules.add(new AutoTotemPlus());
        modules.add(new AutoRegear());
        modules.add(new AutoWebPlus());
        modules.add(new BetterTabPlus());
        GuiThemes.add(new QuinnnGuiTheme());
        modules.add(new DeathSounds());
        modules.add(new LiquidFillerPlus());
        modules.add(new MassInstaMine());
        modules.add(new NametagsPlus());
        modules.add(new SpeedPlusPlus());
        modules.add(new Speedmine());
        modules.add(new AutoAccept());
        modules.add(new InventoryCleaner());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.Quinn.addon";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo(
            "quinn",
            "QuinnAddon"
        );
    }
}