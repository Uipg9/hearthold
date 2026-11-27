package dev.brian.hearthold;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.brian.hearthold.core.TaxRate;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /village command tree. Player-only; no permission level needed. */
public final class VillageCommands {
	private VillageCommands() {}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
			dispatcher.register(Commands.literal("village")
				.executes(ctx -> {
					VillageGui.open(ctx.getSource().getPlayerOrException());
					return Command.SINGLE_SUCCESS;
				})
				.then(Commands.literal("found").executes(ctx -> reply(ctx, VillageService::found)))
				.then(Commands.literal("center").executes(ctx -> reply(ctx, p -> VillageService.setCenter(p, p.blockPosition()))))
				.then(Commands.literal("ledger").executes(ctx -> reply(ctx, VillageGui::giveLedger)))
				.then(Commands.literal("rod").executes(ctx -> reply(ctx, VillageGui::giveRod)))
				.then(Commands.literal("tax")
					.then(Commands.argument("rate", StringArgumentType.word())
						.suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"low", "fair", "high"}, b))
						.executes(ctx -> reply(ctx, p -> tax(p, StringArgumentType.getString(ctx, "rate"))))))
				.then(Commands.literal("enroll").executes(ctx -> reply(ctx, VillageGui::enroll)))
				.then(Commands.literal("immigrant").executes(ctx -> reply(ctx, VillageService::buyImmigrant)))
				.then(Commands.literal("dismiss")
					.then(Commands.argument("name", StringArgumentType.greedyString())
						.suggests((ctx, b) -> SharedSuggestionProvider.suggest(citizenNames(ctx.getSource().getPlayer()), b))
						.executes(ctx -> reply(ctx, p -> VillageService.dismiss(p, StringArgumentType.getString(ctx, "name"))))))
				.then(Commands.literal("info").executes(ctx -> reply(ctx, VillageGui::summary)))));
	}

	/** Names of the player's current citizens, for tab completion. */
	private static List<String> citizenNames(ServerPlayer p) {
		if (p == null) return List.of();
		return VillageService.villageOf(p).map(v -> v.citizens.values().stream().map(c -> c.name).toList()).orElse(List.of());
	}

	private static Component tax(ServerPlayer p, String arg) {
		TaxRate rate;
		try {
			rate = TaxRate.valueOf(arg.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return VillageService.error("Unknown tax rate '" + arg + "'. Use low, fair or high.");
		}
		return VillageGui.setTax(p, rate);
	}

	private static int reply(CommandContext<CommandSourceStack> ctx, Function<ServerPlayer, Component> action)
			throws CommandSyntaxException {
		ServerPlayer p = ctx.getSource().getPlayerOrException();
		Component msg = action.apply(p);
		p.sendSystemMessage(msg);
		return VillageGui.isError(msg) ? 0 : Command.SINGLE_SUCCESS;
	}
}
