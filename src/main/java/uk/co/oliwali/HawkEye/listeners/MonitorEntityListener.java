package uk.co.oliwali.HawkEye.listeners;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.painting.PaintingBreakByEntityEvent;
import org.bukkit.event.painting.PaintingBreakEvent;
import org.bukkit.event.painting.PaintingBreakEvent.RemoveCause;
import org.bukkit.event.painting.PaintingPlaceEvent;
import org.bukkit.inventory.ItemStack;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEvent;
import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.database.DataManager;
import uk.co.oliwali.HawkEye.entry.BlockEntry;
import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.util.Config;
import uk.co.oliwali.HawkEye.util.ExplosionOriginTracker;
import uk.co.oliwali.HawkEye.util.FireOriginTracker;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Entity listener class for HawkEye
 * Contains system for managing player deaths
 * @author oliverw92
 */
public class MonitorEntityListener extends HawkEyeListener {

	private static final long DAMAGE_ATTRIBUTION_MAX_AGE_MS = 20000L;
	private static final int DAMAGE_ATTRIBUTION_MAX_ENTRIES = 2048;
	private final Map<Integer, DamageAttribution> lastDamageByVictim = new HashMap<Integer, DamageAttribution>();

	public MonitorEntityListener(HawkEye HawkEye) {
		super(HawkEye);
	}

	@HawkEvent(dataType = {DataType.PVP_DEATH, DataType.MOB_DEATH, DataType.OTHER_DEATH, DataType.ENTITY_KILL})
	public void onEntityDamage(EntityDamageEvent event) {
		if (!(event instanceof EntityDamageByEntityEvent))
			return;
		Entity victim = event.getEntity();
		DamageAttribution attribution = resolveDamageAttribution(((EntityDamageByEntityEvent) event).getDamager());
		if (victim == null || attribution == null)
			return;
		rememberDamageAttribution(victim, attribution);
	}

	/**
	 * Uses the lastAttacker field in the players {@link PlayerSession} to log the death and cause
	 */
	@HawkEvent(dataType = {DataType.PVP_DEATH, DataType.MOB_DEATH, DataType.OTHER_DEATH, DataType.ENTITY_KILL})
	public void onEntityDeath(EntityDeathEvent event) {
		Entity entity = event.getEntity();

		if (entity instanceof Player) { //Player death
			Player victim = (Player) entity;
			EntityDamageEvent damageEvent = victim.getLastDamageCause();
			DamageAttribution recent = consumeRecentDamageAttribution(victim);
			DamageAttribution direct = null;
			if (damageEvent instanceof EntityDamageByEntityEvent) {
				direct = resolveDamageAttribution(((EntityDamageByEntityEvent) damageEvent).getDamager());
			}
			DamageAttribution attribution = direct != null ? direct : recent;

			//Mob or PVP death
			if (attribution != null) {
				if (attribution.playerSource) {
					if (!Config.isLogged(DataType.PVP_DEATH) && !Config.LogDeathDrops) return;
					DataManager.addEntry(new DataEntry(victim, DataType.PVP_DEATH, victim.getLocation(), attribution.name));
				} else {
					if (!Config.isLogged(DataType.MOB_DEATH) && !Config.LogDeathDrops) return;
					DataManager.addEntry(new DataEntry(victim, DataType.MOB_DEATH, victim.getLocation(), attribution.name));
				}
			//Other death
			} else {
				if (!Config.isLogged(DataType.OTHER_DEATH) && !Config.LogDeathDrops) return;
				EntityDamageEvent dEvent = victim.getLastDamageCause();
				String cause = dEvent == null?"Unknown":victim.getLastDamageCause().getCause().name();
				String[] words = cause.split("_");
				for (int i = 0; i < words.length; i++)
					words[i] = words[i].substring(0,1).toUpperCase() + words[i].substring(1).toLowerCase();
				cause = Util.join(Arrays.asList(words), " ");
				DataManager.addEntry(new DataEntry(victim, DataType.OTHER_DEATH, victim.getLocation(), cause));
			}

			//Log item drops
			if (Config.LogDeathDrops) {
				String data = null;
				for (ItemStack stack : event.getDrops()) {
					if (stack.getData() != null)
						data = stack.getAmount() + "x " + stack.getTypeId() + ":" + stack.getData().getData();
				    else
				    	data = stack.getAmount() + "x " + stack.getTypeId();
				    DataManager.addEntry(new DataEntry(victim, DataType.ITEM_DROP, victim.getLocation(), data));
				}
			}
		} else { //Mob Death
			if (!Config.isLogged(DataType.ENTITY_KILL)) return;
			DamageAttribution attribution = null;
			EntityDamageEvent damageEvent = entity.getLastDamageCause();
			if (damageEvent instanceof EntityDamageByEntityEvent) {
				attribution = resolveDamageAttribution(((EntityDamageByEntityEvent) damageEvent).getDamager());
			}
			if (attribution == null) {
				attribution = consumeRecentDamageAttribution(entity);
			}
			//Only interested in player kills
			if (attribution == null || !attribution.playerSource) return;
			Player player = attribution.player;
			if (player != null) {
				DataManager.addEntry(new DataEntry(player, DataType.ENTITY_KILL, entity.getLocation(), Util.getEntityName(entity)));
			}
		}
	}

	@HawkEvent(dataType = DataType.EXPLOSION)
	public void onEntityExplode(EntityExplodeEvent event) {
		String actor = resolveExplosionActor(event.getEntity());
		for (Block b : event.blockList().toArray(new Block[0])) {
			if (b.getType() == Material.TNT && shouldTrackChainActor(actor))
				ExplosionOriginTracker.markPrimedTnt(b, actor);
			DataManager.addEntry(new BlockEntry(actor, DataType.EXPLOSION, b));
		}
	}

	@HawkEvent(dataType = DataType.PAINTING_BREAK)
	public void onPaintingBreak(PaintingBreakEvent event) {
		if (event.getCause() != RemoveCause.ENTITY) return;
		PaintingBreakByEntityEvent e = (PaintingBreakByEntityEvent)event;
		if (e.getRemover() instanceof Player)
			DataManager.addEntry(new DataEntry((Player)e.getRemover(), DataType.PAINTING_BREAK, e.getPainting().getLocation(), ""));
	}

	@HawkEvent(dataType = DataType.PAINTING_PLACE)
	public void onPaintingPlace(PaintingPlaceEvent event) {
		DataManager.addEntry(new DataEntry(event.getPlayer(), DataType.PAINTING_PLACE, event.getPainting().getLocation(), ""));
	}

	private String resolveExplosionActor(Entity entity) {
		if (entity == null)
			return "Explosion";
		if (entity instanceof TNTPrimed) {
			String chainStarter = ExplosionOriginTracker.consumeActor(entity.getLocation());
			if (chainStarter != null)
				return chainStarter;
			String igniter = getTntIgniter(entity);
			if (igniter != null)
				return igniter;
			String owner = FireOriginTracker.resolveFuelOwner(entity.getLocation());
			if (owner != null)
				return owner;
			return "TNT";
		}
		return Util.getEntityName(entity);
	}

	private String getTntIgniter(Entity entity) {
		if (!(entity instanceof TNTPrimed))
			return null;
		try {
			Object handle = entity.getClass().getMethod("getHandle").invoke(entity);
			if (handle == null)
				return null;
			Object source = handle.getClass().getField("source").get(handle);
			String sourceName = null;
			try {
				Object rawName = handle.getClass().getField("sourceName").get(handle);
				if (rawName instanceof String && ((String) rawName).trim().length() > 0)
					sourceName = (String) rawName;
			} catch (Throwable ignored) { }
			if (source == null)
				return normalizeActorName(sourceName);
			Object bukkitSource = source.getClass().getMethod("getBukkitEntity").invoke(source);
			if (bukkitSource instanceof Entity)
				return normalizeActorName(Util.getEntityName((Entity) bukkitSource));
			return normalizeActorName(sourceName);
		} catch (Throwable ignored) {
		}
		return null;
	}

	private String normalizeActorName(String value) {
		if (value == null)
			return null;
		String trimmed = value.trim();
		if (trimmed.length() == 0)
			return null;
		if (trimmed.equalsIgnoreCase("TNT") || trimmed.equalsIgnoreCase("Primed TNT"))
			return null;
		return trimmed;
	}

	private boolean shouldTrackChainActor(String actor) {
		if (actor == null)
			return false;
		if (actor.equalsIgnoreCase("TNT"))
			return false;
		if (actor.equalsIgnoreCase("Explosion"))
			return false;
		return true;
	}

	private DamageAttribution resolveDamageAttribution(Entity damager) {
		if (damager == null)
			return null;
		if (damager instanceof Projectile) {
			LivingEntity shooter = ((Projectile) damager).getShooter();
			if (shooter != null) {
				if (shooter instanceof Player) {
					Player player = (Player) shooter;
					return new DamageAttribution(player.getName(), true, player);
				}
				return new DamageAttribution(Util.getEntityName(shooter), false, null);
			}
		}
		if (damager instanceof Tameable) {
			AnimalTamer owner = ((Tameable) damager).getOwner();
			if (owner instanceof Player) {
				Player player = (Player) owner;
				return new DamageAttribution(player.getName(), true, player);
			}
			if (owner != null)
				return new DamageAttribution(Util.getEntityName(damager), false, null);
		}
		String tntIgniter = getTntIgniter(damager);
		if (tntIgniter != null)
			return new DamageAttribution(tntIgniter, false, null);
		if (damager instanceof Player) {
			Player player = (Player) damager;
			return new DamageAttribution(player.getName(), true, player);
		}
		return new DamageAttribution(Util.getEntityName(damager), false, null);
	}

	private void rememberDamageAttribution(Entity victim, DamageAttribution attribution) {
		long now = System.currentTimeMillis();
		attribution.timestampMs = now;
		this.lastDamageByVictim.put(victim.getEntityId(), attribution);
		if (this.lastDamageByVictim.size() > DAMAGE_ATTRIBUTION_MAX_ENTRIES) {
			cleanupExpiredDamageAttribution(now);
		}
	}

	private DamageAttribution consumeRecentDamageAttribution(Entity victim) {
		DamageAttribution attribution = this.lastDamageByVictim.remove(victim.getEntityId());
		if (attribution == null)
			return null;
		if (System.currentTimeMillis() - attribution.timestampMs > DAMAGE_ATTRIBUTION_MAX_AGE_MS)
			return null;
		return attribution;
	}

	private void cleanupExpiredDamageAttribution(long now) {
		Iterator<Map.Entry<Integer, DamageAttribution>> iterator = this.lastDamageByVictim.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, DamageAttribution> entry = iterator.next();
			DamageAttribution attribution = entry.getValue();
			if (attribution == null || now - attribution.timestampMs > DAMAGE_ATTRIBUTION_MAX_AGE_MS) {
				iterator.remove();
			}
		}
	}

	private static final class DamageAttribution {
		private final String name;
		private final boolean playerSource;
		private final Player player;
		private long timestampMs;

		private DamageAttribution(String name, boolean playerSource, Player player) {
			this.name = name;
			this.playerSource = playerSource;
			this.player = player;
		}
	}

}
