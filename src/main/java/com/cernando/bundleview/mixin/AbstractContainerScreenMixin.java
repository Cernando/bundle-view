package com.cernando.bundleview.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

	@Shadow protected Slot hoveredSlot;

	@Unique private Slot activeSlot;
	@Unique private int panelX, panelY, panelCols, panelRows;
	@Unique private static final int CELL = 18;
	@Unique private static final int COLS = 8;

	@Inject(method = "render", at = @At("RETURN"))
	private void bundleview$afterRender(GuiGraphics guiGraphics, int mouseX, int mouseY,
			float partialTick, CallbackInfo ci) {
		if (!(this.getMenu() instanceof InventoryMenu)) { activeSlot = null; return; }

		Slot candidate = hoveredSlot;
		if (candidate != null && isBundle(candidate.getItem())) {
			activeSlot = candidate;
			computePanel(activeSlot);
		} else if (activeSlot != null) {
			boolean overSlot = isMouseOver(mouseX, mouseY, activeSlot.x, activeSlot.y, CELL, CELL);
			boolean overPanel = isMouseOver(mouseX, mouseY, panelX, panelY, panelCols * CELL, panelRows * CELL);
			if (!overSlot && !overPanel) activeSlot = null;
		}
		if (activeSlot == null) return;
		drawPanel(guiGraphics, activeSlot.getItem(), mouseX, mouseY);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void bundleview$onMouseClicked(double mouseX, double mouseY, int button,
			CallbackInfoReturnable<Boolean> cir) {
		if (activeSlot == null || !(this.getMenu() instanceof InventoryMenu)) return;
		if (!isMouseOver(mouseX, mouseY, panelX, panelY, panelCols * CELL, panelRows * CELL)) return;

		int col = (int) ((mouseX - panelX) / CELL);
		int row = (int) ((mouseY - panelY) / CELL);
		int index = row * panelCols + col;

		ItemStack bundle = activeSlot.getItem();
		BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
		if (contents == null) return;
		List<ItemStack> items = new ArrayList<>(contents.items());
		if (index < 0 || index >= items.size()) return;

		boolean takeWholeStack = (button == 1);
		ItemStack clicked = items.get(index);
		ItemStack taken = takeWholeStack ? clicked.copy() : clicked.copyWithCount(1);

		if (!tryPlace(taken)) return;

		if (takeWholeStack || clicked.getCount() == 1) {
			items.remove(index);
		} else {
			items.set(index, clicked.copyWithCount(clicked.getCount() - 1));
		}
		bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(items));
		cir.setReturnValue(true);
	}

	@Unique private boolean isBundle(ItemStack stack) {
		return stack != null && stack.has(DataComponents.BUNDLE_CONTENTS);
	}

	@Unique private void computePanel(Slot slot) {
		int itemCount = getContents(slot.getItem()).size();
		panelCols = COLS;
		panelRows = Math.max(1, (itemCount + COLS - 1) / COLS);
		int width = panelCols * CELL;
		int height = panelRows * CELL;
		int winW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		int winH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
		panelY = (slot.y + CELL + height <= winH) ? slot.y + CELL : Math.max(0, slot.y - height);
		panelX = (slot.x + width <= winW) ? slot.x : Math.max(0, winW - width);
	}

	@Unique private void drawPanel(GuiGraphics guiGraphics, ItemStack bundle, int mouseX, int mouseY) {
		int width = panelCols * CELL;
		int height = panelRows * CELL;
		guiGraphics.fill(panelX - 2, panelY - 2, panelX + width + 2, panelY + height + 2, 0xF0100010);
		List<ItemStack> items = getContents(bundle);
		for (int i = 0; i < items.size(); i++) {
			int cellX = panelX + (i % panelCols) * CELL;
			int cellY = panelY + (i / panelCols) * CELL;
			ItemStack stack = items.get(i);
			guiGraphics.renderItem(stack, cellX, cellY);
			guiGraphics.renderItemDecorations(Minecraft.getInstance().font, stack, cellX, cellY);
			if (isMouseOver(mouseX, mouseY, cellX, cellY, CELL, CELL)) {
				guiGraphics.fill(cellX, cellY, cellX + CELL, cellY + CELL, 0x50FFFFFF);
			}
		}
	}

	@Unique private List<ItemStack> getContents(ItemStack bundle) {
		BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
		return contents == null ? List.of() : contents.items();
	}

	@Unique private boolean tryPlace(ItemStack taken) {
		if (taken == null || taken.isEmpty()) return true;
		var menu = this.getMenu();
		ItemStack carried = menu.getCarried();
		if (carried.isEmpty()) { menu.setCarried(taken); return true; }
		if (ItemStack.isSameItemSameComponents(carried, taken)) {
			int add = Math.min(taken.getCount(), carried.getMaxStackSize() - carried.getCount());
			if (add > 0) { carried.grow(add); taken.shrink(add); }
			return taken.isEmpty();
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) { return mc.player.getInventory().add(taken).isEmpty(); }
		return false;
	}

	@Unique private static boolean isMouseOver(double mouseX, double mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}
  }
