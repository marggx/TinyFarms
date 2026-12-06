package dev.marggx.tinyfarms.soul;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.codecs.map.MapCodec;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.item.config.ItemDropList;
import com.hypixel.hytale.server.core.asset.type.item.config.metadata.ItemDisplayMetadata;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.item.ItemModule;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The captured soul on a {@link #FILLED_ID} stack: which creature it was and which drop list that creature rolls on death. */
public final class Souls {
    public static final String EMPTY_ID = "TF_Soul_Container_Empty";
    public static final String FILLED_ID = "TF_Soul_Container_Filled";
    public static final String ROLE_KEY = "TinyFarmsSoulRole";
    public static final String DROP_LIST_KEY = "TinyFarmsSoulDropList";
    public static final String MODEL_KEY = "TinyFarmsSoulModel";
    public static final String ATTACHMENTS_KEY = "TinyFarmsSoulAttachments";

    private static final MapCodec<String, HashMap<String, String>> ATTACHMENTS = new MapCodec<>(Codec.STRING, HashMap::new);

    private static final Map<String, List<ItemStack>> WORST_CASE = new ConcurrentHashMap<>();

    private Souls() {}

    public static boolean isEmptyContainer(@Nullable ItemStack stack) {
        return stack != null && EMPTY_ID.equals(stack.getItemId());
    }

    @Nonnull
    public static ItemStack capture(@Nonnull String roleName, @Nonnull String dropListId, @Nullable String nameKey,
                                    @Nullable String modelId, @Nullable Map<String, String> attachments) {
        var stack = new ItemStack(FILLED_ID, 1)
                .withMetadata(ROLE_KEY, Codec.STRING, roleName)
                .withMetadata(DROP_LIST_KEY, Codec.STRING, dropListId);
        if (modelId != null) stack = stack.withMetadata(MODEL_KEY, Codec.STRING, modelId);
        if (attachments != null && !attachments.isEmpty()) stack = stack.withMetadata(ATTACHMENTS_KEY, ATTACHMENTS, new HashMap<>(attachments));
        if (nameKey == null) return stack;
        var name = Message.translation("littlefarms.TF_Soul_Container.filledName").param("creature", Message.translation(nameKey));
        return stack.withMetadata(ItemDisplayMetadata.KEYED_CODEC, new ItemDisplayMetadata(name, null));
    }

    @Nullable
    public static String roleName(@Nullable ItemStack stack) {
        return stack == null ? null : stack.getFromMetadataOrNull(ROLE_KEY, Codec.STRING);
    }

    @Nullable
    public static String dropListId(@Nullable ItemStack stack) {
        return stack == null ? null : stack.getFromMetadataOrNull(DROP_LIST_KEY, Codec.STRING);
    }

    /** The model of the captured creature, or null when the stack has none or the model no longer exists. */
    @Nullable
    public static ModelAsset modelAsset(@Nullable ItemStack stack) {
        var modelId = stack == null ? null : stack.getFromMetadataOrNull(MODEL_KEY, Codec.STRING);
        return modelId == null ? null : ModelAsset.getAssetMap().getAsset(modelId);
    }

    /** The random attachments (the visual variant) of the captured creature. */
    @Nullable
    public static Map<String, String> attachments(@Nullable ItemStack stack) {
        return stack == null ? null : stack.getFromMetadataOrNull(ATTACHMENTS_KEY, ATTACHMENTS);
    }

    /** Whether this stack is a filled container whose drop list still exists. */
    public static boolean hasSoul(@Nullable ItemStack stack) {
        var dropListId = dropListId(stack);
        return dropListId != null && ItemDropList.getAssetMap().getAsset(dropListId) != null;
    }

    /** One roll of the captured creature's drop list. */
    @Nonnull
    public static List<ItemStack> roll(@Nullable ItemStack stack) {
        var dropListId = dropListId(stack);
        return dropListId == null ? List.of() : ItemModule.get().getRandomItemDrops(dropListId);
    }

    /** The most the captured creature's drop list can produce in one roll. */
    @Nonnull
    public static List<ItemStack> worstCase(@Nullable ItemStack stack) {
        var dropListId = dropListId(stack);
        if (dropListId == null) return List.of();
        return WORST_CASE.computeIfAbsent(dropListId, Souls::computeWorstCase);
    }

    @Nonnull
    private static List<ItemStack> computeWorstCase(@Nonnull String dropListId) {
        var dropList = ItemDropList.getAssetMap().getAsset(dropListId);
        if (dropList == null || dropList.getContainer() == null) return List.of();
        var stacks = new java.util.ArrayList<ItemStack>();
        for (var drop : dropList.getContainer().getAllDrops(new java.util.ArrayList<>())) {
            if (drop != null && drop.getItemId() != null && drop.getQuantityMax() > 0) {
                stacks.add(new ItemStack(drop.getItemId(), drop.getQuantityMax(), drop.getMetadata()));
            }
        }
        return List.copyOf(stacks);
    }
}
