package de.example.pickupfilter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Fuer fremde Server: wirft nur das wieder raus, was gerade neu aufgehoben wurde.
 * Vorhandene Stacks, Kisten und Crafting bleiben unberuehrt.
 */
public final class AutoDrop {
    private static final class Job {
        final ItemStack stack;
        int before, amount, ticks = 100;
        Job(ItemStack stack, int before, int amount) {
            this.stack = stack;
            this.before = before;
            this.amount = amount;
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();
    private static LocalPlayer owner;

    /** Kommt an, bevor das Inventar-Update vom Server da ist. */
    public static void pickedUp(ItemStack stack, int amount) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || stack.isEmpty()
                || (long) player.getInventory().countItem(stack.getItem()) + amount <= Config.cap(stack.getItem())) return;
        for (Job job : JOBS) {
            if (ItemStack.isSameItemSameComponents(job.stack, stack)) {
                job.amount += amount;
                job.ticks = 100;
                return;
            }
        }
        JOBS.add(new Job(stack.copy(), count(player, stack), amount));
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != owner) {
            owner = player;
            JOBS.clear();
        }
        if (player == null || mc.screen != null || player.containerMenu != player.inventoryMenu) return;

        int clicks = 8; // pro Tick begrenzt
        for (Iterator<Job> it = JOBS.iterator(); it.hasNext(); ) {
            Job job = it.next();
            int have = count(player, job.stack);
            job.before = Math.min(job.before, have);
            int excess = player.getInventory().countItem(job.stack.getItem()) - Config.cap(job.stack.getItem());
            int todo = Math.min(excess, Math.min(job.amount, have - job.before));
            for (int slot = 9; slot <= 45; slot++) {
                while (todo > 0 && clicks > 0) {
                    ItemStack s = player.inventoryMenu.getSlot(slot).getItem();
                    if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, job.stack)) break;
                    int n = s.getCount() <= todo ? s.getCount() : 1;
                    mc.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId,
                            slot, n > 1 ? 1 : 0, ClickType.THROW, player);
                    todo -= n;
                    job.amount -= n;
                    clicks--;
                }
            }
            if (job.amount <= 0 || --job.ticks <= 0) it.remove();
        }
    }

    private static int count(LocalPlayer player, ItemStack like) {
        int n = 0;
        for (int slot = 9; slot <= 45; slot++) {
            ItemStack s = player.inventoryMenu.getSlot(slot).getItem();
            if (ItemStack.isSameItemSameComponents(s, like)) n += s.getCount();
        }
        return n;
    }
}
