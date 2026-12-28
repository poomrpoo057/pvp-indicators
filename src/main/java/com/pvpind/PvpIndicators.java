package com.pvpind;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;

public class PvpIndicators implements ClientModInitializer {
	// ---- Settings you can tweak ----
	private static final double SLAM_HEIGHT = 5.5;   // blocks above ground that turns the mace yellow
	private static final double MIN_FALL = 1.5;      // vanilla needs more than this for a smash hit
	private static final int TRIDENT_TICKS = 10;     // 10 ticks = 500 ms

	private static final int GREY = 0xB0909090;
	private static final int OUTLINE = 0xE0101010;
	private static final int CYAN = 0xFF35E0D0;
	private static final int CYAN_LIGHT = 0xFFB8FFF6;
	private static final int YELLOW = 0xFFFFD21F;
	private static final int YELLOW_LIGHT = 0xFFFFF3A6;

	private static final String[] TRIDENT = {
		"#...#...#",
		"##..#..##",
		"#...#...#",
		"#...#...#",
		"#########",
		"....#....",
		"....#....",
		"....#....",
		"....#....",
		"....#....",
	};

	private static final String[] MACE = {
		"..#.#.#..",
		".#######.",
		"#########",
		".#######.",
		"..#####..",
		"....#....",
		"....#....",
		"....#....",
		"...###...",
	};

	private long readySince = 0;

	@Override
	public void onInitializeClient() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
				Identifier.fromNamespaceAndPath("pvpindicators", "indicators"), this::render);
	}

	private void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.options.hideGui || player.isSpectator()
				|| !mc.options.getCameraType().isFirstPerson()) {
			readySince = 0;
			return;
		}
		int cx = g.guiWidth() / 2;
		int cy = g.guiHeight() / 2;
		renderTrident(g, mc, player, cx, cy, delta.getGameTimeDeltaPartialTick(false));
		renderMace(g, mc, player, cx, cy);
	}

	private void renderTrident(GuiGraphics g, Minecraft mc, LocalPlayer player, int cx, int cy, float partial) {
		ItemStack using = player.isUsingItem() ? player.getUseItem() : ItemStack.EMPTY;
		boolean charging = using.is(Items.TRIDENT);
		ItemStack trident = charging ? using : held(player, InteractionHand.MAIN_HAND);
		if (!trident.is(Items.TRIDENT)) trident = held(player, InteractionHand.OFF_HAND);
		if (!trident.is(Items.TRIDENT)) {
			readySince = 0;
			return;
		}

		// Riptide only works in water or rain; a nearly broken trident cannot be used
		boolean riptide = EnchantmentHelper.getTridentSpinAttackStrength(trident, player) > 0;
		boolean allowed = !trident.nextDamageWillBreak() && (!riptide || player.isInWaterOrRain());
		boolean ready = charging && allowed && player.getTicksUsingItem() >= TRIDENT_TICKS;

		// Move down if the vanilla attack indicator sits under the crosshair
		int y = cy + 9;
		if (mc.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) y += 10;
		icon(g, TRIDENT, cx - 4, y, ready, CYAN, CYAN_LIGHT);

		if (!charging || !allowed) {
			readySince = 0;
			return;
		}
		String text;
		if (ready) {
			if (readySince == 0) readySince = System.nanoTime();
			text = "+" + (System.nanoTime() - readySince) / 1_000_000 + "ms";
		} else {
			readySince = 0;
			float left = TRIDENT_TICKS - (player.getTicksUsingItem() + partial);
			text = Math.max(1, (int) Math.ceil(left * 50)) + "ms";
		}
		g.drawCenteredString(mc.font, text, cx, y + TRIDENT.length + 3, ready ? CYAN : 0xFFC0C0C0);
	}

	private void renderMace(GuiGraphics g, Minecraft mc, LocalPlayer player, int cx, int cy) {
		ItemStack main = player.getMainHandItem();
		if (!main.is(Items.MACE) && !main.is(ItemTags.AXES)) return;

		boolean falling = !player.onGround() && player.getDeltaMovement().y < 0
				&& player.fallDistance > MIN_FALL && !player.isFallFlying() && !player.isInWater();
		boolean ready = falling && groundWithin(player, SLAM_HEIGHT);

		int y = cy - 9 - MACE.length;
		icon(g, MACE, cx - 4, y, ready, YELLOW, YELLOW_LIGHT);
	}

	private static ItemStack held(LocalPlayer player, InteractionHand hand) {
		return player.getItemInHand(hand);
	}

	/** True if any block collision is within the given distance below the player's hitbox. */
	private static boolean groundWithin(LocalPlayer player, double distance) {
		AABB box = player.getBoundingBox();
		return !player.level().noCollision(player, box.expandTowards(0, -distance, 0));
	}

	/** Draws a pixel icon: a grey hollow outline when idle, filled with color and a dark edge when ready. */
	private static void icon(GuiGraphics g, String[] art, int x, int y, boolean ready, int color, int light) {
		for (int row = -1; row <= art.length; row++) {
			for (int col = -1; col <= art[0].length(); col++) {
				int px = x + col;
				int py = y + row;
				if (solid(art, col, row)) {
					if (ready) g.fill(px, py, px + 1, py + 1, row < 3 ? light : color);
				} else if (solid(art, col - 1, row) || solid(art, col + 1, row)
						|| solid(art, col, row - 1) || solid(art, col, row + 1)) {
					g.fill(px, py, px + 1, py + 1, ready ? OUTLINE : GREY);
				}
			}
		}
	}

	private static boolean solid(String[] art, int col, int row) {
		return row >= 0 && row < art.length && col >= 0 && col < art[row].length() && art[row].charAt(col) == '#';
	}
}
