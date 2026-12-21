package pro.mikey.autoclicker.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Vanilla only processes the use key while no screen is open, so these let the auto clicker drive attacking and item use itself
 * while chat or the pause menu is up.
 */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Invoker("startUseItem")
    void autoclicker$startUseItem();

    @Invoker("startAttack")
    boolean autoclicker$startAttack();

    @Accessor("rightClickDelay")
    int autoclicker$getRightClickDelay();

    @Accessor("missTime")
    int autoclicker$getMissTime();

    @Accessor("missTime")
    void autoclicker$setMissTime(int missTime);
}
