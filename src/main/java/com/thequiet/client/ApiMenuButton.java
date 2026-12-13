package com.thequiet.client;

import com.thequiet.TheQuiet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Adds a small "API" button to the top-left of the main menu and the pause menu. */
@Mod.EventBusSubscriber(modid = TheQuiet.MODID, value = Side.CLIENT)
public final class ApiMenuButton {
    private static final int ID = 774101;

    private ApiMenuButton() {}

    @SubscribeEvent
    public static void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.getGui() instanceof GuiMainMenu || event.getGui() instanceof GuiIngameMenu) {
            event.getButtonList().add(new GuiButton(ID, 4, 4, 40, 20, "API"));
        }
    }

    @SubscribeEvent
    public static void onClick(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (event.getButton().id == ID
                && (event.getGui() instanceof GuiMainMenu || event.getGui() instanceof GuiIngameMenu)) {
            Minecraft.getMinecraft().displayGuiScreen(new ApiKeyScreen(event.getGui()));
        }
    }
}
