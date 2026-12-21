package pro.mikey.autoclicker;

import com.google.common.base.Suppliers;
import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLKeycode;
import pro.mikey.autoclicker.mixin.MinecraftAccessor;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Supplier;

public class AutoClicker {
    public static final String MOD_ID = "autoclicker";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    private static final KeyMapping.Category KEYBIND_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "keybinding-title"));
    public static final KeyMapping openConfig =
            new KeyMapping("keybinding.open-gui", SDLKeycode.SDLK_O, KEYBIND_CATEGORY);
    public static final KeyMapping toggleHolding =
            new KeyMapping("keybinding.toggle-hold", SDLKeycode.SDLK_I, KEYBIND_CATEGORY);

    private static final Supplier<Pair<Path, Path>> CONFIG_PATHS = Suppliers.memoize(() -> {
        Path configDir = Paths.get(Minecraft.getInstance().gameDirectory.getPath() + "/config");
        Path configFile = Paths.get(configDir + "/auto-clicker-fabric.json");
        return Pair.of(configDir, configFile);
    });

    public static Holding.AttackHolding leftHolding;
    public static Holding rightHolding;
    public static Holding jumpHolding;
    public static Config.HudConfig hudConfig;
    private static AutoClicker INSTANCE;
    private boolean isActive = false;
    private Config config = new Config(
            new Config.LeftMouseConfig(false, false, 0, false, false, false),
            new Config.RightMouseConfig(false, false, 0),
            new Config.JumpConfig(false, false, 0),
            new Config.HudConfig(true, "top-left")
    );

    public AutoClicker() {
        INSTANCE = this;
    }

    public static AutoClicker getInstance() {
        return INSTANCE;
    }

    public void onInitialize() {
        LOGGER.info("Auto Clicker Initialised");
    }

    public void clientReady(Minecraft client) {
        var configPaths = CONFIG_PATHS.get();
        if (!Files.exists(configPaths.value())) {
            try {
                Files.createDirectories(configPaths.key());
                Files.createFile(configPaths.value());
            } catch (IOException e) {
                e.printStackTrace();
            }

            this.saveConfig();
        } else {
            try {
                FileReader json = new FileReader(configPaths.value().toFile());
                Config config = new Gson().fromJson(json, Config.class);
                json.close();
                if (config != null && config.getHudConfig() != null) {
                    this.config = config;
                }
            } catch (Exception e){
                e.printStackTrace();
                this.saveConfig();
            }
        }

        leftHolding = new Holding.AttackHolding(client.options.keyAttack, this.config.getLeftClick());
        rightHolding = new Holding(client.options.keyUse, this.config.getRightClick());
        jumpHolding = new Holding(client.options.keyJump, this.config.getJump());
        hudConfig = this.config.getHudConfig();
    }

    public void saveConfig() {
        var configPaths = CONFIG_PATHS.get();
        try {
            FileWriter writer = new FileWriter(configPaths.value().toFile());

            new Gson().toJson(this.config, writer);
            writer.flush();
            writer.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void renderGameOverlayEvent(GuiGraphicsExtractor context) {

        if ((!leftHolding.isActive() && !rightHolding.isActive() && !jumpHolding.isActive()) || !this.isActive || !config.getHudConfig().isEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();

        if (leftHolding.isActive()) {
            Component text = Language.HUD_HOLDING.getText(I18n.get(leftHolding.getKey().getName()));
            int y = getHudY() + (15 * 0);
            int x = getHudX(text);
            context.text(client.font, text.getVisualOrderText(), x, y, 0xFFffffff);
        }

        if (rightHolding.isActive()) {
            Component text = Language.HUD_HOLDING.getText(I18n.get(rightHolding.getKey().getName()));
            int y = getHudY() + (15 * 1);
            int x = getHudX(text);
            context.text(client.font, text.getVisualOrderText(), x, y, 0xFFffffff);
        }

        if (jumpHolding.isActive()) {
            Component text = Language.HUD_HOLDING.getText(I18n.get(jumpHolding.getKey().getName()));
            int y = getHudY() + (15 * 2);
            int x = getHudX(text);
            context.text(client.font, text.getVisualOrderText(), x, y, 0xFFffffff);
        }
    }

    public int getHudX(Component text){
        Minecraft client = Minecraft.getInstance();

        String location = this.config.getHudConfig().getLocation();
        return switch (location) {
            case "top-left", "bottom-left" -> 10;
            case "top-right", "bottom-right" -> (Minecraft.getInstance().getWindow().getGuiScaledWidth()) - 10 - client.font.width(text);
            default -> 10;
        };
    }
    public int getHudY(){
        String location = this.config.getHudConfig().getLocation();
        return switch (location) {
            case "top-left", "top-right" -> 10;
            case "bottom-left", "bottom-right" -> (Minecraft.getInstance().getWindow().getGuiScaledHeight()) - 50;
            default -> 10;
        };
    }

    public void clientTickEvent(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if(!mc.player.isAlive()) this.isActive = false;

        if (this.isActive) {
            if (leftHolding.isActive()) {
                this.handleActiveHolding(mc, leftHolding);
            }

            if (rightHolding.isActive()) {
                this.handleActiveHolding(mc, rightHolding);
                this.useItemBehindScreen(mc);
            }

            if (jumpHolding.isActive()) {
                this.handleActiveHolding(mc, jumpHolding);
            }
        }

        this.keyInputEvent(mc);
    }

    private void handleActiveHolding(Minecraft mc, Holding key) {
        assert mc.player != null;
        if (!key.isActive()) {
            return;
        }

        if (key.isSpamming()) {
            // How to handle the click if it's done by spamming
            if (key.getSpeed() > 0) {
                key.getKey().setDown(key.tickSpam());
                if (key.getKey().isDown()) {
                    this.performClick(mc, key);
                }
            } else {
                // Handle the click if it's done normally
                key.getKey().setDown(!key.getKey().isDown());
                if (key.getKey().isDown()) {
                    this.performClick(mc, key);
                }
            }

            return;
        }

        // Normal holding or cool down behaviour
        // respect cool down
        if (key.isRespectCooldown()) {
            // Don't do anything if they're not looking at something
            if (key instanceof Holding.AttackHolding && ((Holding.AttackHolding) key).isMobMode() && !this.isPlayerLookingAtMob(mc)) {
                if (key.getKey().isDown()) {
                    key.getKey().setDown(false);
                }
                return;
            }

            if (mc.player.getAttackStrengthScale(0) == 1.0F) {
                key.getKey().setDown(true);
                this.performClick(mc, key);
            } else {
                key.getKey().setDown(false);
            }
        } else {
            // Hold the click
            key.getKey().setDown(true);
        }
    }

    private void performClick(Minecraft mc, Holding key) {
        // Only the attack key needs a real click; use is repeated by vanilla while the key is held
        if (key.getKey() != leftHolding.getKey()) {
            return;
        }

        if (isShielding(mc.player)) {
            // Vanilla drops attack clicks while an item is in use, so attack directly if the user opted out of respecting shields
            if (!config.getLeftClick().isRespectShield()) {
                this.attackLookedAtEntity(mc);
            }
            return;
        }

        if (mc.gui.screen() != null) {
            // Never queue clicks while a screen is open: vanilla replays every queued click at once when it closes
            if (this.canClickBehindScreen(mc)) {
                this.attackBehindScreen(mc);
            }
            return;
        }

        // setDown() only marks the key as held, which never runs Minecraft#startAttack. Queue a real click so vanilla
        // handles it next tick exactly like a mouse press: swing packet, entity attack or block hit. Servers rely on
        // the swing packet to detect left clicks in the air (e.g. custom item abilities).
        KeyMapping.click(InputConstants.getKey(key.getKey().saveString()));
    }

    private void attackLookedAtEntity(Minecraft mc) {
        HitResult rayTrace = mc.hitResult;
        if (rayTrace instanceof EntityHitResult && mc.gameMode != null && mc.player != null) {
            mc.gameMode.attack(mc.player, ((EntityHitResult) rayTrace).getEntity());
            mc.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        }
    }

    /**
     * Clicking keeps working in chat (including AdvancedChat's) and the pause menu (opened when tabbing out with "Pause on Lost Focus"), but not
     * in inventories or other menus, and never while a singleplayer game is actually paused.
     */
    private boolean canClickBehindScreen(Minecraft mc) {
        Screen screen = mc.gui.screen();
        return (isChatScreen(screen) || screen instanceof PauseScreen) && !mc.isPaused() && mc.gameMode != null;
    }

    /**
     * Vanilla chat, or a chat mod's replacement for it. AdvancedChat swaps in its own AdvancedChatScreen, which is not a
     * ChatScreen, so match it by name to avoid depending on the mod.
     */
    private static boolean isChatScreen(@Nullable Screen screen) {
        for (Class<?> type = screen == null ? null : screen.getClass(); type != null && type != Screen.class; type = type.getSuperclass()) {
            if (type == ChatScreen.class) {
                return true;
            }

            String name = type.getName();
            if (name.endsWith(".AdvancedChatScreen") && name.contains(".advancedchatcore.")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vanilla skips Minecraft#handleKeybinds while a screen is open, so the held use key does nothing in chat or the
     * pause menu. Mirror its use-key handling here: release an in-use item once the key goes up, otherwise use again.
     */
    private void useItemBehindScreen(Minecraft mc) {
        if (mc.gui.screen() == null || !this.canClickBehindScreen(mc)) {
            return;
        }

        boolean keyDown = rightHolding.getKey().isDown();
        if (mc.player.isUsingItem()) {
            // Items with a use duration (bows, food, shields, many custom items) stay "in use" until released
            if (!keyDown) {
                mc.gameMode.releaseUsingItem(mc.player);
            }
            return;
        }

        MinecraftAccessor accessor = (MinecraftAccessor) mc;
        if (keyDown && accessor.autoclicker$getRightClickDelay() == 0) {
            accessor.autoclicker$startUseItem();
        }
    }

    /**
     * Vanilla pins missTime to 10000 every tick a screen is open, which blocks Minecraft#startAttack. Lift it just for
     * this click, then put it back so vanilla's own state is untouched.
     */
    private void attackBehindScreen(Minecraft mc) {
        if (mc.player.isUsingItem()) {
            return;
        }

        MinecraftAccessor accessor = (MinecraftAccessor) mc;
        int missTime = accessor.autoclicker$getMissTime();
        accessor.autoclicker$setMissTime(0);
        accessor.autoclicker$startAttack();
        accessor.autoclicker$setMissTime(missTime);
    }

    private boolean isShielding(LocalPlayer player) {
        if (player.isUsingItem()) {
            return player.getUseItem().getItem() instanceof ShieldItem;
        }
        return false;
    }

    private boolean isPlayerLookingAtMob(Minecraft mc) {
        HitResult rayTrace = mc.hitResult;
        return rayTrace instanceof EntityHitResult && ((EntityHitResult) rayTrace).getEntity() instanceof LivingEntity livingEntity && livingEntity.isAlive() && livingEntity.isAttackable();
    }

    private void keyInputEvent(Minecraft mc) {
        assert mc.player != null;
        while (toggleHolding.consumeClick()) {
            this.isActive = !this.isActive;
            mc.player.sendOverlayMessage(
                    (this.isActive ? Language.MSG_HOLDING_KEYS : Language.MSG_RELEASED_KEYS)
                    .getText()
                            .withStyle(this.isActive ? ChatFormatting.GREEN : ChatFormatting.RED)
                    );

            if (!this.isActive) {
                if(leftHolding.isActive()) leftHolding.getKey().setDown(false);
                if(rightHolding.isActive()) rightHolding.getKey().setDown(false);
                if(jumpHolding.isActive()) jumpHolding.getKey().setDown(false);
            }
        }

        while (openConfig.consumeClick()) {
            mc.gui.setScreen(getConfigScreen(null));
        }
    }

    public OptionsScreen getConfigScreen(@Nullable Screen parent) {
        return new OptionsScreen(parent);
    }
}
