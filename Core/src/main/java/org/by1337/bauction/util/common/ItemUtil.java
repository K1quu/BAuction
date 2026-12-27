package org.by1337.bauction.util.common;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.EnumSet;
import java.util.zip.GZIPInputStream;

public class ItemUtil {
    private static final EnumSet<Material> SHULKERS;
    private static final NamespacedKey BACKPACK_CONTENTS_KEY = new NamespacedKey("hotminecustomitems", "storage-contents");
    private static final NamespacedKey BACKPACK_NON_EMPTY_KEY = new NamespacedKey("hotminecustomitems", "storage-non-empty");
    private static final NamespacedKey BACKPACK_ID_KEY = new NamespacedKey("hotminecustomitems", "storage-id");

    public static boolean isShulker(@Nullable ItemStack itemStack) {
        return itemStack != null && isShulker(itemStack.getType());
    }

    public static boolean isShulker(@Nullable Material material) {
        return material != null && SHULKERS.contains(material);
    }

    public static boolean isNonEmptyShulker(@Nullable ItemStack itemStack) {
        if (!isShulker(itemStack)) {
            return false;
        }
        ItemMeta meta = itemStack.getItemMeta();
        if (meta instanceof BlockStateMeta blockStateMeta) {
            BlockState state = blockStateMeta.getBlockState();
            if (state instanceof ShulkerBox shulkerBox) {
                for (ItemStack content : shulkerBox.getInventory().getContents()) {
                    if (content != null && !content.getType().isAir()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean isNonEmptyBackpack(@Nullable ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return false;
        }
        ItemMeta meta = itemStack.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Byte nonEmptyFlag = pdc.get(BACKPACK_NON_EMPTY_KEY, PersistentDataType.BYTE);
        if (nonEmptyFlag != null) {
            return nonEmptyFlag != 0;
        }
        if (pdc.has(BACKPACK_ID_KEY, PersistentDataType.STRING)) {
            // SQL-backed backpack without explicit empty marker: treat as non-empty to prevent item loss/dupes
            return true;
        }
        if (!pdc.has(BACKPACK_CONTENTS_KEY, PersistentDataType.BYTE_ARRAY)) {
            return false;
        }
        byte[] bytes = pdc.get(BACKPACK_CONTENTS_KEY, PersistentDataType.BYTE_ARRAY);
        if (bytes == null || bytes.length == 0) {
            return false;
        }
        try {
            boolean gzip = bytes.length >= 2 && bytes[0] == 0x1F && bytes[1] == (byte) 0x8B;
            try (DataInputStream dis = new DataInputStream(
                    gzip ? new GZIPInputStream(new ByteArrayInputStream(bytes)) : new ByteArrayInputStream(bytes))) {
                int size = dis.readInt();
                if (size >= 0 && size <= 540) {
                    for (int i = 0; i < size; i++) {
                        int length = dis.readInt();
                        if (length > 0) {
                            return true;
                        }
                    }
                    return false;
                }
            }
        } catch (Throwable ignored) {
            // Fall through to legacy BukkitObjectInputStream check below.
        }
        try (BukkitObjectInputStream ois = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            int size = ois.readInt();
            for (int i = 0; i < size; i++) {
                Object obj = ois.readObject();
                if (obj instanceof ItemStack content && !content.getType().isAir()) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // If backpack PDC cannot be parsed safely, treat as non-empty to prevent item loss/dupes
            return true;
        }
        return false;
    }

    public static boolean hasStoredItems(@Nullable ItemStack itemStack) {
        return isNonEmptyShulker(itemStack) || isNonEmptyBackpack(itemStack);
    }

    static {
        SHULKERS = EnumSet.noneOf(Material.class);
        for (Material value : Material.values()) {
            if (value.isBlock() && value.name().endsWith("SHULKER_BOX")) {
                SHULKERS.add(value);
            }
        }
    }
}
