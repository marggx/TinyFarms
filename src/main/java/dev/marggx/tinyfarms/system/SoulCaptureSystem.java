package dev.marggx.tinyfarms.system;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ActiveSlotInventoryComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import dev.marggx.tinyfarms.soul.Souls;

import javax.annotation.Nonnull;

/** Fills an empty heart container held in the killer's active hotbar or utility slot with the soul of the slain NPC. */
public class SoulCaptureSystem extends DeathSystems.OnDeathSystem {

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(NPCComponent.getComponentType(), Query.not(Player.getComponentType()));
    }

    @Override
    public void onComponentAdded(@Nonnull Ref<EntityStore> ref, @Nonnull DeathComponent component, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (!(component.getDeathInfo() != null && component.getDeathInfo().getSource() instanceof Damage.EntitySource source)) return;
        var killer = source.getRef();
        if (!killer.isValid() || store.getComponent(killer, Player.getComponentType()) == null) return;

        var npc = store.getComponent(ref, NPCComponent.getComponentType());
        if (npc == null || npc.getRole() == null) return;
        var roleName = npc.getRoleName();
        var dropListId = npc.getRole().getDropListId();
        if (roleName == null || roleName.isEmpty() || dropListId == null) return;

        var nameKey = npc.getRole().getNameTranslationKey();
        var model = store.getComponent(ref, ModelComponent.getComponentType());
        var modelId = model == null ? null : model.getModel().getModelAssetId();
        var attachments = model == null ? null : model.getModel().getRandomAttachmentIds();
        var soul = Souls.capture(roleName, dropListId, nameKey, modelId, attachments);
        if (!tryFill(store.getComponent(killer, InventoryComponent.Hotbar.getComponentType()), soul)
                && !tryFill(store.getComponent(killer, InventoryComponent.Utility.getComponentType()), soul)) return;

        var playerRef = store.getComponent(killer, PlayerRef.getComponentType());
        if (playerRef == null) return;
        var creature = nameKey != null ? Message.translation(nameKey) : Message.raw(roleName.replace('_', ' '));
        playerRef.sendMessage(Message.translation("littlefarms.TF_Soul_Container.captured").param("creature", creature));
    }

    private static boolean tryFill(ActiveSlotInventoryComponent inventory, ItemStack soul) {
        if (inventory == null || !Souls.isEmptyContainer(inventory.getActiveItem())) return false;
        inventory.getInventory().setItemStackForSlot((short) inventory.getActiveSlot(), soul);
        return true;
    }
}
