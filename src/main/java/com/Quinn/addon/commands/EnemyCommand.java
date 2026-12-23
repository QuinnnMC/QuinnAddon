package com.Quinn.addon.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import meteordevelopment.meteorclient.commands.Command;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static com.mojang.brigadier.builder.LiteralArgumentBuilder.literal;
import static com.mojang.brigadier.builder.RequiredArgumentBuilder.argument;

public class EnemyCommand extends Command {
    public EnemyCommand() {
        super("enemy", "Add, remove, or list prioritized enemy players.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(literal("add").then(argument("player", word())
            .suggests((context, suggestions) -> suggestPlayers(context, suggestions))
            .executes(context -> {
                String username = getString(context, "player");
                if (EnemyManager.add(username)) info("Added %s to your enemy list.", username);
                else info("%s is already in your enemy list.", username);
                return SINGLE_SUCCESS;
            })));

        builder.then(literal("remove").then(argument("player", word())
            .suggests((context, suggestions) -> {
                String prefix = suggestions.getRemaining().toLowerCase(Locale.ROOT);
                for (String enemy : EnemyManager.getEnemies()) {
                    if (enemy.startsWith(prefix)) suggestions.suggest(enemy);
                }
                return suggestions.buildFuture();
            })
            .executes(context -> {
                String username = getString(context, "player");
                if (EnemyManager.remove(username)) info("Removed %s from your enemy list.", username);
                else info("%s was not in your enemy list.", username);
                return SINGLE_SUCCESS;
            })));

        builder.then(literal("list").executes(context -> {
            if (EnemyManager.getEnemies().isEmpty()) info("Your enemy list is empty.");
            else info("Enemies: %s", String.join(", ", EnemyManager.getEnemies()));
            return SINGLE_SUCCESS;
        }));
    }

    private CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestPlayers(
        CommandContext<ClientSuggestionProvider> context, SuggestionsBuilder suggestions
    ) {
        if (mc.getConnection() != null) {
            String prefix = suggestions.getRemaining().toLowerCase(Locale.ROOT);
            // Use the server tab-list entries, not loaded/rendered world entities.
            for (PlayerInfo playerInfo : mc.getConnection().getOnlinePlayers()) {
                String name = playerInfo.getProfile().name();
                if (name != null && name.toLowerCase(Locale.ROOT).contains(prefix)) suggestions.suggest(name);
            }
        }
        return suggestions.buildFuture();
    }
}
